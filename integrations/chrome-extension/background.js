import {
  buildDeviceRegistrationDoc,
  buildDnrDynamicRules,
  buildFirestoreActivityEventDoc,
  classifyDomain,
  extractHostname,
  firestoreDocBaseUrl,
  flushActiveSegmentState,
  getUserDayBucket,
  shouldEnforceFocusShield,
  syncWindowsNativeBridge,
  todayDateKey,
  validateTokenRefreshIdentity
} from "./core_logic.js";
import {
  BYPASS_DURATION_MS,
  EXTENSION_APP_VERSION,
  IDLE_THRESHOLD_SECONDS,
  NATIVE_BRIDGE_HOST,
  NOVA_DATABASE_ID,
  NOVA_PROJECT_ID
} from "./nova_constants.js";

const SYNC_ALARM = "nova_sync_alarm";
const HEARTBEAT_ALARM = "nova_segment_flush_alarm";
const BYPASS_END_ALARM = "nova_bypass_relock_alarm";
const AUTH_SESSION_KEYS = [
  "userId",
  "userEmail",
  "userDisplayName",
  "idToken",
  "refreshToken",
  "tokenExpiresAtMs",
  "remoteLeaseActive"
];

async function getConfig() {
  const data = await chrome.storage.local.get([
    "deviceId",
    "deviceName",
    "firebaseApiKey",
    "oauthClientId",
    "userId",
    "userEmail",
    "userDisplayName",
    "idToken",
    "refreshToken",
    "tokenExpiresAtMs",
    "monitoringPaused",
    "focusShieldActive",
    "remoteLeaseActive",
    "bypassUntilMs",
    "customRules",
    "dailyBucketsByUser",
    "activeTracking",
    "lastSyncAtMs",
    "lastNativeBridgeStatus"
  ]);
  if (!data.deviceId) {
    data.deviceId = "browser_" + crypto.randomUUID().replace(/-/g, "").slice(0, 14);
    await chrome.storage.local.set({ deviceId: data.deviceId });
  }
  if (!data.deviceName) {
    data.deviceName = "NOVA Chrome Browser";
    await chrome.storage.local.set({ deviceName: data.deviceName });
  }
  return data;
}

async function clearAuthSession() {
  await chrome.storage.local.remove(AUTH_SESSION_KEYS);
  await chrome.storage.local.set({ activeTracking: null });
}

async function ensureValidIdToken() {
  const cfg = await getConfig();
  if (!cfg.userId) {
    return null;
  }
  if (!cfg.refreshToken || !cfg.firebaseApiKey) {
    return cfg.idToken ? cfg : null;
  }
  const now = Date.now();
  if (cfg.idToken && cfg.tokenExpiresAtMs && now < cfg.tokenExpiresAtMs - 60_000) {
    return cfg;
  }
  try {
    const resp = await fetch(
      `https://securetoken.googleapis.com/v1/token?key=${encodeURIComponent(cfg.firebaseApiKey)}`,
      {
        method: "POST",
        headers: { "Content-Type": "application/x-www-form-urlencoded" },
        body: new URLSearchParams({
          grant_type: "refresh_token",
          refresh_token: cfg.refreshToken
        }).toString()
      }
    );
    if (!resp.ok) return null;
    const json = await resp.json();
    const validation = validateTokenRefreshIdentity(cfg.userId, json);
    if (!validation.ok) {
      await clearAuthSession();
      return null;
    }
    const expiresInSec = Number(json.expires_in || 3600);
    const updated = {
      idToken: json.id_token,
      refreshToken: json.refresh_token || cfg.refreshToken,
      tokenExpiresAtMs: Date.now() + expiresInSec * 1000,
      userId: cfg.userId
    };
    await chrome.storage.local.set(updated);
    return { ...cfg, ...updated };
  } catch {
    return null;
  }
}

async function applyDeclarativeShieldRules() {
  const cfg = await getConfig();
  // Shield enforcement uses explicit focusShieldActive preference ONLY; remoteLeaseActive never forces blocking ON.
  const rules = buildDnrDynamicRules({
    customRules: cfg.customRules,
    focusShieldActive: Boolean(cfg.focusShieldActive),
    monitoringPaused: Boolean(cfg.monitoringPaused),
    bypassUntilMs: cfg.bypassUntilMs || 0,
    nowMs: Date.now(),
    blockedBaseUrl: chrome.runtime.getURL("blocked.html")
  });
  const existing = await chrome.declarativeNetRequest.getDynamicRules();
  const removeRuleIds = existing.map((r) => r.id);
  await chrome.declarativeNetRequest.updateDynamicRules({
    removeRuleIds,
    addRules: rules
  });
}

async function flushCurrentSegment() {
  const cfg = await getConfig();
  const active = cfg.activeTracking;
  if (!active || !active.domain) return;

  const now = Date.now();
  const dateKey = todayDateKey();
  const { nextActiveTracking, nextBucketsByUser, flushedSeconds } = flushActiveSegmentState({
    activeTracking: active,
    dailyBucketsByUser: cfg.dailyBucketsByUser || {},
    currentUserId: cfg.userId || "",
    monitoringPaused: Boolean(cfg.monitoringPaused),
    customRules: cfg.customRules,
    nowMs: now,
    dateKey
  });

  const payload = { activeTracking: nextActiveTracking };
  if (flushedSeconds > 0) {
    payload.dailyBucketsByUser = nextBucketsByUser;
  }
  await chrome.storage.local.set(payload);
}

async function updateTrackingFromTab(tab) {
  await flushCurrentSegment();
  const cfg = await getConfig();
  const host = tab && tab.url ? extractHostname(tab.url) : null;
  const winFocused = tab ? await isWindowFocused(tab.windowId) : false;

  await chrome.storage.local.set({
    activeTracking:
      host && cfg.userId
        ? { userId: cfg.userId, domain: host, startedAtMs: Date.now(), windowFocused: winFocused }
        : null
  });

  if (!host) return;
  const shouldBlock = shouldEnforceFocusShield({
    focusShieldActive: Boolean(cfg.focusShieldActive),
    monitoringPaused: Boolean(cfg.monitoringPaused),
    bypassUntilMs: cfg.bypassUntilMs || 0,
    nowMs: Date.now()
  });
  if (shouldBlock && tab?.id != null) {
    const rule = classifyDomain(host, cfg.customRules);
    if (rule.shieldBlocked || rule.category === "BLOCKED") {
      const blockedPage =
        chrome.runtime.getURL("blocked.html") + "?domain=" + encodeURIComponent(host);
      chrome.tabs.update(tab.id, { url: blockedPage }).catch(() => undefined);
    }
  }
}

async function isWindowFocused(windowId) {
  if (windowId === chrome.windows.WINDOW_ID_NONE) return false;
  try {
    const win = await chrome.windows.get(windowId);
    return Boolean(win && win.focused);
  } catch {
    return true;
  }
}

async function patchFirestoreDoc(path, body, idToken) {
  const url = `${firestoreDocBaseUrl(NOVA_PROJECT_ID, NOVA_DATABASE_ID)}/${path}`;
  const resp = await fetch(url, {
    method: "PATCH",
    headers: {
      Authorization: `Bearer ${idToken}`,
      "Content-Type": "application/json"
    },
    body: JSON.stringify(body)
  });
  return resp.ok;
}

async function pullCloudPolicies(cfg) {
  if (!cfg?.userId || !cfg?.idToken) return;
  const base = firestoreDocBaseUrl(NOVA_PROJECT_ID, NOVA_DATABASE_ID);
  const headers = { Authorization: `Bearer ${cfg.idToken}` };

  // 1. Check focusLeases/active for UI awareness only (never overrides user's local focusShieldActive)
  try {
    const leaseResp = await fetch(
      `${base}/users/${encodeURIComponent(cfg.userId)}/focusLeases/active`,
      { headers }
    );
    if (leaseResp.ok) {
      const doc = await leaseResp.json();
      const f = doc.fields || {};
      const status = f.status?.stringValue || "";
      const expiresAt = Number(f.leaseExpiresAt?.integerValue || 0);
      const isRemoteActive = status === "ACTIVE" && expiresAt > Date.now();
      await chrome.storage.local.set({ remoteLeaseActive: isRemoteActive });
    } else if (leaseResp.status === 404) {
      await chrome.storage.local.set({ remoteLeaseActive: false });
    }
  } catch {
    // ignore transient network errors
  }

  // 2. Pull shared appRules
  try {
    const rulesResp = await fetch(
      `${base}/users/${encodeURIComponent(cfg.userId)}/appRules?pageSize=100`,
      { headers }
    );
    if (rulesResp.ok) {
      const data = await rulesResp.json();
      const docs = Array.isArray(data.documents) ? data.documents : [];
      const syncedRules = docs
        .map((d) => {
          const f = d.fields || {};
          return {
            domain: f.packageOrDomain?.stringValue || "",
            platform: f.platform?.stringValue || "BROWSER",
            category: f.category?.stringValue || "NEUTRAL",
            shieldBlocked: Boolean(f.shieldBlocked?.booleanValue)
          };
        })
        .filter((r) => r.domain);
      await chrome.storage.local.set({ cloudAppRules: syncedRules });
    }
  } catch {
    // ignore
  }
}

function sendNativeMessagePromise(payload) {
  return new Promise((resolve) => {
    try {
      chrome.runtime.sendNativeMessage(NATIVE_BRIDGE_HOST, payload, (response) => {
        if (chrome.runtime.lastError) {
          resolve({ ok: false, error: chrome.runtime.lastError.message });
          return;
        }
        resolve(response || { ok: false, error: "empty_response" });
      });
    } catch (err) {
      resolve({ ok: false, error: String(err) });
    }
  });
}

async function syncAllToFirestore() {
  await flushCurrentSegment();
  const cfg = await ensureValidIdToken();
  if (!cfg || !cfg.userId || !cfg.idToken) {
    return { synced: 0, windowsUploaded: 0, reason: "signed_out" };
  }

  await pullCloudPolicies(cfg);
  await applyDeclarativeShieldRules();

  const refreshedCfg = await getConfig();
  if (!refreshedCfg.userId || refreshedCfg.userId !== cfg.userId) {
    return { synced: 0, windowsUploaded: 0, reason: "account_changed" };
  }

  const shieldEnforcing = shouldEnforceFocusShield({
    focusShieldActive: Boolean(refreshedCfg.focusShieldActive),
    monitoringPaused: Boolean(refreshedCfg.monitoringPaused),
    bypassUntilMs: refreshedCfg.bypassUntilMs || 0,
    nowMs: Date.now()
  });

  // Attempt to resolve unified physical Windows deviceId via Native Messaging when running on HP EliteBook G6
  let effectiveDeviceId = refreshedCfg.deviceId;
  let effectiveDeviceName = refreshedCfg.deviceName || "NOVA Chrome Browser";
  try {
    const identResp = await sendNativeMessagePromise({
      type: "GET_DEVICE_IDENTITY",
      requestId: `ident_${Date.now()}`
    });
    if (identResp && identResp.ok && identResp.deviceId) {
      effectiveDeviceId = identResp.deviceId;
      effectiveDeviceName = identResp.deviceName || "HP EliteBook G6";
      if (refreshedCfg.unifiedWindowsDeviceId !== effectiveDeviceId) {
        await chrome.storage.local.set({ unifiedWindowsDeviceId: effectiveDeviceId });
      }
    }
  } catch {
    // Companion offline — standalone browser identity continues honestly
  }

  // Upsert DeviceRegistration (unified HP EliteBook G6 ID when Companion is attached, else standalone browser ID)
  const nowIso = new Date().toISOString();
  await patchFirestoreDoc(
    `users/${encodeURIComponent(refreshedCfg.userId)}/devices/${encodeURIComponent(effectiveDeviceId)}`,
    buildDeviceRegistrationDoc({
      userId: refreshedCfg.userId,
      deviceId: effectiveDeviceId,
      platform: effectiveDeviceId === refreshedCfg.deviceId ? "BROWSER" : "WINDOWS",
      deviceName: effectiveDeviceName,
      monitoringEnabled: !refreshedCfg.monitoringPaused,
      shieldEnabled: shieldEnforcing,
      monitoringPaused: Boolean(refreshedCfg.monitoringPaused),
      permissionStatus: "GRANTED",
      appVersion: EXTENSION_APP_VERSION,
      nowIso
    }),
    cfg.idToken
  ).catch(() => false);

  // Sync Chrome Extension domain buckets ONLY for the active signed-in userId
  const dateKey = todayDateKey();
  const dayBucket = getUserDayBucket(refreshedCfg.dailyBucketsByUser, refreshedCfg.userId, dateKey);
  const entries = Object.values(dayBucket).filter((e) => e.durationSeconds >= 10);

  let synced = 0;
  for (const item of entries) {
    const safeDomain = item.domain.replace(/[^a-zA-Z0-9_.-]/g, "_").slice(0, 64);
    const docId = `${effectiveDeviceId}_${dateKey}_${safeDomain}`.slice(0, 120);
    const body = buildFirestoreActivityEventDoc({
      userId: refreshedCfg.userId,
      deviceId: effectiveDeviceId,
      platform: "BROWSER",
      applicationIdentifier: "chrome",
      domain: item.domain,
      activityCategory: item.category,
      dateKey,
      startedAt: item.startedAt,
      endedAt: item.endedAt,
      durationSeconds: item.durationSeconds,
      eventSource: "BROWSER_EXTENSION",
      nowIso
    });
    const ok = await patchFirestoreDoc(
      `users/${encodeURIComponent(refreshedCfg.userId)}/activityEvents/${encodeURIComponent(docId)}`,
      body,
      cfg.idToken
    ).catch(() => false);
    if (ok) synced++;
  }

  // Relay Windows Companion native bridge queue (if installed in Part 4.2)
  const winRulesMap = {};
  for (const r of [...(refreshedCfg.cloudAppRules || []), ...(refreshedCfg.customRules || [])]) {
    if (r.platform === "WINDOWS" && (r.shieldBlocked || r.category === "BLOCKED")) {
      winRulesMap[String(r.domain).toLowerCase()] = "BLOCKED";
    }
  }
  const bridgeResult = await syncWindowsNativeBridge({
    sendNative: sendNativeMessagePromise,
    currentUserId: refreshedCfg.userId,
    uploadWindowsDevice: async (winDev) => {
      if (!winDev?.deviceId) return false;
      return patchFirestoreDoc(
        `users/${encodeURIComponent(refreshedCfg.userId)}/devices/${encodeURIComponent(
          winDev.deviceId
        )}`,
        buildDeviceRegistrationDoc({
          userId: refreshedCfg.userId,
          deviceId: winDev.deviceId,
          platform: "WINDOWS",
          deviceName: winDev.deviceName || "Windows Companion",
          monitoringEnabled: !winDev.monitoringPaused,
          shieldEnabled: shieldEnforcing,
          monitoringPaused: Boolean(winDev.monitoringPaused),
          permissionStatus: winDev.permissionStatus || "GRANTED",
          appVersion: winDev.appVersion || "1.0.0",
          lastSeenAt: winDev.lastSeenAt || Date.now(),
          nowIso
        }),
        cfg.idToken
      ).catch(() => false);
    },
    uploadEvent: async (ev) => {
      const safeApp = String(ev.applicationIdentifier || "app")
        .replace(/[^a-zA-Z0-9_.-]/g, "_")
        .slice(0, 48);
      const safeId = String(ev.eventId || `${ev.deviceId}_${ev.dateKey}_${safeApp}`)
        .replace(/[^a-zA-Z0-9_.-]/g, "_")
        .slice(0, 120);
      const payload = buildFirestoreActivityEventDoc({
        userId: refreshedCfg.userId,
        deviceId: ev.deviceId,
        platform: "WINDOWS",
        applicationIdentifier: ev.applicationIdentifier,
        domain: "",
        activityCategory: ev.activityCategory,
        dateKey: ev.dateKey,
        startedAt: ev.startedAt,
        endedAt: ev.endedAt,
        durationSeconds: ev.durationSeconds,
        eventSource: "WINDOWS_AGENT",
        sessionId: ev.sessionId || "",
        nowIso
      });
      return patchFirestoreDoc(
        `users/${encodeURIComponent(refreshedCfg.userId)}/activityEvents/${encodeURIComponent(safeId)}`,
        payload,
        cfg.idToken
      ).catch(() => false);
    },
    policyPayload: {
      focusShieldActive: shieldEnforcing,
      monitoringPaused: Boolean(refreshedCfg.monitoringPaused),
      rules: winRulesMap
    }
  });

  await chrome.storage.local.set({
    lastSyncAtMs: Date.now(),
    lastNativeBridgeStatus: bridgeResult
  });

  return {
    synced,
    windowsUploaded: bridgeResult.acked || 0,
    bridgeConnected: bridgeResult.connected,
    reason: "ok"
  };
}

async function signInWithGoogleOAuth() {
  const cfg = await getConfig();
  if (!cfg.oauthClientId || !cfg.firebaseApiKey) {
    throw new Error(
      "Configure your Google OAuth Client ID and Firebase Web API Key once in Extension Settings before signing in."
    );
  }
  const redirectUri = chrome.identity.getRedirectURL();
  const nonce = crypto.randomUUID();
  const authUrl =
    "https://accounts.google.com/o/oauth2/v2/auth?" +
    new URLSearchParams({
      client_id: cfg.oauthClientId,
      response_type: "id_token",
      redirect_uri: redirectUri,
      scope: "openid email profile",
      nonce,
      prompt: "select_account"
    }).toString();

  const responseUrl = await chrome.identity.launchWebAuthFlow({
    url: authUrl,
    interactive: true
  });
  const hash = new URL(responseUrl).hash.replace(/^#/, "");
  const params = new URLSearchParams(hash);
  const googleIdToken = params.get("id_token");
  if (!googleIdToken) {
    throw new Error("Google OAuth did not return an ID token.");
  }

  const firebaseResp = await fetch(
    `https://identitytoolkit.googleapis.com/v1/accounts:signInWithIdp?key=${encodeURIComponent(
      cfg.firebaseApiKey
    )}`,
    {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        postBody: `id_token=${encodeURIComponent(googleIdToken)}&providerId=google.com`,
        requestUri: redirectUri,
        returnIdpCredential: true,
        returnSecureToken: true
      })
    }
  );
  if (!firebaseResp.ok) {
    const errText = await firebaseResp.text();
    throw new Error(`Firebase signInWithIdp failed: ${errText}`);
  }
  const fb = await firebaseResp.json();
  const expiresAtMs = Date.now() + Number(fb.expiresIn || 3600) * 1000;
  await flushCurrentSegment();
  await chrome.storage.local.set({
    userId: fb.localId,
    userEmail: fb.email || "",
    userDisplayName: fb.displayName || "Learner",
    idToken: fb.idToken,
    refreshToken: fb.refreshToken,
    tokenExpiresAtMs: expiresAtMs,
    activeTracking: null
  });
  await sendNativeMessagePromise({
    type: "SET_ACTIVE_USER",
    requestId: `signin_${Date.now()}`,
    userId: fb.localId
  }).catch(() => undefined);
  await syncAllToFirestore();
  return { ok: true, userId: fb.localId, email: fb.email };
}

async function handleSignOut() {
  await flushCurrentSegment();
  await clearAuthSession();
  await sendNativeMessagePromise({
    type: "SET_ACTIVE_USER",
    requestId: `signout_${Date.now()}`,
    userId: ""
  }).catch(() => undefined);
  await applyDeclarativeShieldRules();
  return { ok: true };
}

chrome.runtime.onInstalled.addListener(async () => {
  chrome.alarms.create(SYNC_ALARM, { periodInMinutes: 3 });
  chrome.alarms.create(HEARTBEAT_ALARM, { periodInMinutes: 1 });
  chrome.idle.setDetectionInterval(IDLE_THRESHOLD_SECONDS);
  await applyDeclarativeShieldRules();
});

chrome.runtime.onStartup.addListener(async () => {
  chrome.idle.setDetectionInterval(IDLE_THRESHOLD_SECONDS);
  await applyDeclarativeShieldRules();
});

chrome.alarms.onAlarm.addListener(async (alarm) => {
  if (alarm.name === SYNC_ALARM) {
    await syncAllToFirestore();
  } else if (alarm.name === HEARTBEAT_ALARM) {
    await flushCurrentSegment();
  } else if (alarm.name === BYPASS_END_ALARM) {
    await chrome.storage.local.set({ bypassUntilMs: 0 });
    await applyDeclarativeShieldRules();
  }
});

chrome.tabs.onActivated.addListener(async ({ tabId }) => {
  try {
    const tab = await chrome.tabs.get(tabId);
    await updateTrackingFromTab(tab);
  } catch {
    // closed tab
  }
});

chrome.tabs.onUpdated.addListener(async (_tabId, changeInfo, tab) => {
  if (changeInfo.url && tab.active) {
    await updateTrackingFromTab(tab);
  }
});

chrome.windows.onFocusChanged.addListener(async (windowId) => {
  await flushCurrentSegment();
  if (windowId === chrome.windows.WINDOW_ID_NONE) {
    const cfg = await getConfig();
    if (cfg.activeTracking) {
      await chrome.storage.local.set({
        activeTracking: { ...cfg.activeTracking, startedAtMs: Date.now(), windowFocused: false }
      });
    }
    return;
  }
  try {
    const [activeTab] = await chrome.tabs.query({ active: true, windowId });
    if (activeTab) await updateTrackingFromTab(activeTab);
  } catch {
    // ignore
  }
});

chrome.idle.onStateChanged.addListener(async (state) => {
  if (state !== "active") {
    await flushCurrentSegment();
    await chrome.storage.local.set({ activeTracking: null });
  } else {
    try {
      const [tab] = await chrome.tabs.query({ active: true, lastFocusedWindow: true });
      if (tab) await updateTrackingFromTab(tab);
    } catch {
      // ignore
    }
  }
});

chrome.storage.onChanged.addListener((changes, area) => {
  if (
    area === "local" &&
    (changes.focusShieldActive ||
      changes.remoteLeaseActive ||
      changes.monitoringPaused ||
      changes.customRules ||
      changes.bypassUntilMs)
  ) {
    applyDeclarativeShieldRules().catch(() => undefined);
  }
});

chrome.runtime.onMessage.addListener((msg, _sender, sendResponse) => {
  if (!msg) return false;
  if (msg.type === "SYNC_NOW") {
    syncAllToFirestore().then(sendResponse);
    return true;
  }
  if (msg.type === "BYPASS_2MIN") {
    const until = Date.now() + BYPASS_DURATION_MS;
    chrome.storage.local.set({ bypassUntilMs: until }).then(async () => {
      chrome.alarms.create(BYPASS_END_ALARM, { when: until });
      await applyDeclarativeShieldRules();
      sendResponse({ ok: true });
    });
    return true;
  }
  if (msg.type === "GOOGLE_SIGN_IN") {
    signInWithGoogleOAuth()
      .then((res) => sendResponse(res))
      .catch((err) => sendResponse({ ok: false, error: err.message }));
    return true;
  }
  if (msg.type === "SIGN_OUT") {
    handleSignOut().then(sendResponse);
    return true;
  }
  return false;
});
