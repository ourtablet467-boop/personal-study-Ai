import { DEFAULT_RULES, MAX_SEGMENT_DELTA_SEC, NOVA_DATABASE_ID, NOVA_PROJECT_ID } from "./nova_constants.js";

export function todayDateKey(now = new Date()) {
  const y = now.getFullYear();
  const m = String(now.getMonth() + 1).padStart(2, "0");
  const d = String(now.getDate()).padStart(2, "0");
  return `${y}-${m}-${d}`;
}

export function extractHostname(urlString) {
  try {
    const url = new URL(urlString);
    if (url.protocol !== "http:" && url.protocol !== "https:") return null;
    return url.hostname.replace(/^www\./i, "").toLowerCase();
  } catch {
    return null;
  }
}

export function classifyDomain(hostname, customRules = []) {
  const host = String(hostname || "").toLowerCase();
  if (!host) return { domain: "", category: "NEUTRAL", shieldBlocked: false };
  const normalizedCustom = (Array.isArray(customRules) ? customRules : []).map((r) => ({
    domain: String(r.domain || r.packageOrDomain || "").replace(/^www\./i, "").toLowerCase(),
    category: r.category || "NEUTRAL",
    shieldBlocked: Boolean(r.shieldBlocked)
  }));
  const combined = [...normalizedCustom, ...DEFAULT_RULES];
  const match = combined.find(
    (r) => r.domain && (host === r.domain || host.endsWith("." + r.domain))
  );
  return match || { domain: host, category: "NEUTRAL", shieldBlocked: false };
}

export function capSegmentElapsedSeconds(startedAtMs, nowMs, maxDeltaSec = MAX_SEGMENT_DELTA_SEC) {
  if (!Number.isFinite(startedAtMs) || !Number.isFinite(nowMs)) return 0;
  if (startedAtMs < 0 || nowMs <= startedAtMs) return 0;
  const effectiveMax = Number.isFinite(maxDeltaSec) && maxDeltaSec > 0 ? maxDeltaSec : MAX_SEGMENT_DELTA_SEC;
  const raw = Math.floor((nowMs - startedAtMs) / 1000);
  if (raw < 5) return 0;
  return Math.min(effectiveMax, raw);
}

/**
 * Focus Shield Policy Separation:
 * Website blocking is enforced ONLY when the user's explicit focusShieldActive preference is true,
 * monitoring is not paused, and no 2-minute emergency bypass is active.
 * remoteLeaseActive NEVER auto-enables website blocking when focusShieldActive is false.
 */
export function shouldEnforceFocusShield({
  focusShieldActive = false,
  monitoringPaused = false,
  bypassUntilMs = 0,
  nowMs = Date.now()
} = {}) {
  if (!focusShieldActive) return false;
  if (monitoringPaused) return false;
  if (Number.isFinite(bypassUntilMs) && bypassUntilMs > 0 && nowMs < bypassUntilMs) {
    return false;
  }
  return true;
}

export function buildFocusShieldUiState({
  focusShieldActive = false,
  remoteLeaseActive = false,
  monitoringPaused = false,
  bypassUntilMs = 0,
  nowMs = Date.now()
} = {}) {
  const bypassActive = Boolean(
    Number.isFinite(bypassUntilMs) && bypassUntilMs > 0 && nowMs < bypassUntilMs
  );
  const enforcing = shouldEnforceFocusShield({
    focusShieldActive,
    monitoringPaused,
    bypassUntilMs,
    nowMs
  });

  if (monitoringPaused) {
    return {
      enforcing: false,
      bypassActive,
      badgeText: "Paused",
      badgeClass: "badge-amber"
    };
  }
  if (focusShieldActive && bypassActive) {
    return {
      enforcing: false,
      bypassActive: true,
      badgeText: "2m Bypass",
      badgeClass: "badge-amber"
    };
  }
  if (enforcing) {
    return {
      enforcing: true,
      bypassActive: false,
      badgeText: remoteLeaseActive ? "Shield Armed • Cloud Lease" : "Shield Armed",
      badgeClass: "badge-emerald"
    };
  }
  if (remoteLeaseActive) {
    return {
      enforcing: false,
      bypassActive: false,
      badgeText: "Standby (Cloud Lease, Shield Off)",
      badgeClass: "badge-indigo"
    };
  }
  return {
    enforcing: false,
    bypassActive: false,
    badgeText: "Standby",
    badgeClass: "badge-indigo"
  };
}

export function buildDnrDynamicRules({
  customRules = [],
  focusShieldActive = false,
  monitoringPaused = false,
  bypassUntilMs = 0,
  nowMs = Date.now(),
  blockedBaseUrl = "chrome-extension://ext/blocked.html"
}) {
  if (!shouldEnforceFocusShield({ focusShieldActive, monitoringPaused, bypassUntilMs, nowMs })) {
    return [];
  }
  const merged = new Map();
  for (const r of DEFAULT_RULES) {
    merged.set(r.domain, r);
  }
  for (const r of Array.isArray(customRules) ? customRules : []) {
    const dom = String(r.domain || r.packageOrDomain || "").replace(/^www\./i, "").toLowerCase();
    if (dom) {
      merged.set(dom, {
        domain: dom,
        category: r.category || "NEUTRAL",
        shieldBlocked: Boolean(r.shieldBlocked)
      });
    }
  }

  const rules = [];
  let nextId = 1;
  for (const entry of merged.values()) {
    if (!entry.shieldBlocked && entry.category !== "BLOCKED") continue;
    rules.push({
      id: nextId++,
      priority: 1,
      action: {
        type: "redirect",
        redirect: {
          url: `${blockedBaseUrl}?domain=${encodeURIComponent(entry.domain)}`
        }
      },
      condition: {
        urlFilter: `||${entry.domain}^`,
        resourceTypes: ["main_frame"]
      }
    });
  }
  return rules;
}

export function getUserDayBucket(dailyBucketsByUser, userId, dateKey) {
  if (!userId || !dailyBucketsByUser || typeof dailyBucketsByUser !== "object") {
    return {};
  }
  const userBuckets = dailyBucketsByUser[userId];
  if (!userBuckets || typeof userBuckets !== "object") {
    return {};
  }
  const day = userBuckets[dateKey];
  return day && typeof day === "object" ? day : {};
}

export function recordSegmentIntoUserBuckets({
  dailyBucketsByUser = {},
  userId,
  domain,
  category,
  elapsedSec,
  dateKey,
  nowMs
}) {
  if (!userId || !domain || !Number.isFinite(elapsedSec) || elapsedSec <= 0) {
    return dailyBucketsByUser || {};
  }
  const safeBuckets = dailyBucketsByUser && typeof dailyBucketsByUser === "object" ? { ...dailyBucketsByUser } : {};
  const userBuckets = safeBuckets[userId] && typeof safeBuckets[userId] === "object" ? { ...safeBuckets[userId] } : {};
  const dayBucket = userBuckets[dateKey] && typeof userBuckets[dateKey] === "object" ? { ...userBuckets[dateKey] } : {};

  const prev = dayBucket[domain];
  const segmentStart = Math.max(0, Math.floor(nowMs - elapsedSec * 1000));
  dayBucket[domain] = prev
    ? {
        ...prev,
        durationSeconds: (prev.durationSeconds || 0) + elapsedSec,
        startedAt: prev.startedAt > 0 ? Math.min(prev.startedAt, segmentStart) : segmentStart,
        endedAt: Math.max(prev.endedAt || 0, nowMs),
        category
      }
    : {
        domain,
        category,
        durationSeconds: elapsedSec,
        startedAt: segmentStart,
        endedAt: nowMs
      };

  userBuckets[dateKey] = dayBucket;
  safeBuckets[userId] = userBuckets;
  return safeBuckets;
}

export function flushActiveSegmentState({
  activeTracking,
  dailyBucketsByUser = {},
  currentUserId = "",
  monitoringPaused = false,
  customRules = [],
  nowMs = Date.now(),
  dateKey = todayDateKey(new Date(nowMs))
}) {
  if (!activeTracking || !activeTracking.domain) {
    return { nextActiveTracking: null, nextBucketsByUser: dailyBucketsByUser || {}, flushedSeconds: 0 };
  }
  const segmentOwnerId = activeTracking.userId || currentUserId || "";
  const elapsedSec = capSegmentElapsedSeconds(activeTracking.startedAtMs, nowMs);
  const nextActiveTracking = { ...activeTracking, startedAtMs: nowMs };

  // Never attribute unauthenticated/cross-account segments to another account
  if (
    elapsedSec <= 0 ||
    monitoringPaused ||
    !activeTracking.windowFocused ||
    !segmentOwnerId ||
    (currentUserId && segmentOwnerId !== currentUserId)
  ) {
    return {
      nextActiveTracking,
      nextBucketsByUser: dailyBucketsByUser || {},
      flushedSeconds: 0
    };
  }

  const rule = classifyDomain(activeTracking.domain, customRules);
  const nextBucketsByUser = recordSegmentIntoUserBuckets({
    dailyBucketsByUser,
    userId: segmentOwnerId,
    domain: activeTracking.domain,
    category: rule.category,
    elapsedSec,
    dateKey,
    nowMs
  });
  return {
    nextActiveTracking,
    nextBucketsByUser,
    flushedSeconds: elapsedSec
  };
}

export function validateTokenRefreshIdentity(expectedUserId, refreshJson) {
  if (!expectedUserId || !refreshJson || !refreshJson.id_token) {
    return { ok: false, reason: "missing_token_or_user" };
  }
  if (refreshJson.user_id && refreshJson.user_id !== expectedUserId) {
    return { ok: false, reason: "user_id_mismatch" };
  }
  return { ok: true, userId: expectedUserId };
}

export function firestoreDocBaseUrl(projectId = NOVA_PROJECT_ID, databaseId = NOVA_DATABASE_ID) {
  return `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(
    projectId
  )}/databases/${encodeURIComponent(databaseId)}/documents`;
}

export function buildFirestoreActivityEventDoc({
  userId,
  deviceId,
  platform,
  applicationIdentifier,
  domain,
  activityCategory,
  dateKey,
  startedAt,
  endedAt,
  durationSeconds,
  eventSource,
  sessionId = "",
  nowIso = new Date().toISOString()
}) {
  return {
    fields: {
      userId: { stringValue: userId },
      deviceId: { stringValue: deviceId },
      platform: { stringValue: platform },
      applicationIdentifier: { stringValue: String(applicationIdentifier || "").slice(0, 160) },
      domain: { stringValue: String(domain || "").slice(0, 160) },
      activityCategory: { stringValue: activityCategory },
      dateKey: { stringValue: dateKey },
      startedAt: { integerValue: String(Math.max(0, Math.floor(startedAt))) },
      endedAt: { integerValue: String(Math.max(Math.floor(startedAt), Math.floor(endedAt))) },
      durationSeconds: {
        integerValue: String(Math.min(86400, Math.max(1, Math.floor(durationSeconds))))
      },
      eventSource: { stringValue: eventSource },
      sessionId: { stringValue: String(sessionId || "").slice(0, 128) },
      syncTimestamp: { timestampValue: nowIso },
      createdAt: { timestampValue: nowIso },
      updatedAt: { timestampValue: nowIso }
    }
  };
}

export function buildDeviceRegistrationDoc({
  userId,
  deviceId,
  platform,
  deviceName,
  monitoringEnabled,
  shieldEnabled,
  monitoringPaused = false,
  permissionStatus = "GRANTED",
  appVersion = "1.1.0",
  lastSeenAt = Date.now(),
  nowIso = new Date().toISOString()
}) {
  return {
    fields: {
      userId: { stringValue: userId },
      deviceId: { stringValue: deviceId },
      platform: { stringValue: platform },
      deviceName: { stringValue: String(deviceName || "Device").slice(0, 80) },
      monitoringEnabled: { booleanValue: Boolean(monitoringEnabled) },
      shieldEnabled: { booleanValue: Boolean(shieldEnabled) },
      monitoringPaused: { booleanValue: Boolean(monitoringPaused) },
      permissionStatus: { stringValue: permissionStatus },
      appVersion: { stringValue: String(appVersion).slice(0, 32) },
      deviceSchemaVersion: { integerValue: "2" },
      lastSeenAt: { integerValue: String(Math.max(0, Math.floor(lastSeenAt))) },
      revokedAt: { integerValue: "0" },
      lastSyncAt: { timestampValue: nowIso },
      createdAt: { timestampValue: nowIso },
      updatedAt: { timestampValue: nowIso }
    }
  };
}

/**
 * Pure coordinator for Windows Companion Native Messaging sync.
 * Enforces strict account scoping (SET_ACTIVE_USER + event.userId check) and sends
 * ACK_EVENTS ONLY for events whose Firestore upload succeeded.
 */
export async function syncWindowsNativeBridge({
  sendNative,
  currentUserId = "",
  uploadEvent,
  uploadWindowsDevice,
  policyPayload
}) {
  if (currentUserId) {
    await sendNative({
      type: "SET_ACTIVE_USER",
      requestId: `uid_${Date.now()}`,
      userId: currentUserId
    });
  }

  const ping = await sendNative({
    type: "PING",
    requestId: `ping_${Date.now()}`
  });
  if (!ping || !ping.ok) {
    return { connected: false, uploaded: 0, acked: 0, ping };
  }

  const identityRes = await sendNative({
    type: "GET_DEVICE_IDENTITY",
    requestId: `ident_${Date.now()}`
  }).catch(() => null);

  const unifiedDeviceId =
    (identityRes && identityRes.ok && identityRes.deviceId) ||
    ping.deviceId ||
    "";

  const batch = await sendNative({
    type: "FETCH_PENDING",
    requestId: `fetch_${Date.now()}`,
    userId: currentUserId || undefined,
    limit: 50
  });
  if (!batch || !batch.ok) {
    return { connected: true, unifiedDeviceId, uploaded: 0, acked: 0, ping, identity: identityRes };
  }

  if (batch.device && typeof uploadWindowsDevice === "function") {
    await uploadWindowsDevice({
      ...batch.device,
      deviceId: unifiedDeviceId || batch.device.deviceId
    });
  }

  const events = Array.isArray(batch.events) ? batch.events : [];
  const ackIds = [];
  for (const ev of events) {
    if (currentUserId && ev?.userId && ev.userId !== currentUserId) {
      continue;
    }
    const ok = await uploadEvent(ev);
    if (ok && ev.eventId) {
      ackIds.push(ev.eventId);
    }
  }

  let ackedCount = 0;
  if (ackIds.length > 0) {
    const ackRes = await sendNative({
      type: "ACK_EVENTS",
      requestId: `ack_${Date.now()}`,
      userId: currentUserId || undefined,
      eventIds: ackIds
    });
    if (ackRes && ackRes.ok) {
      ackedCount = ackIds.length;
    }
  }

  if (policyPayload) {
    await sendNative({
      type: "PUSH_POLICY",
      requestId: `policy_${Date.now()}`,
      ...policyPayload
    });
  }

  return {
    connected: true,
    agentVersion: ping.agentVersion,
    windowsDeviceId: unifiedDeviceId,
    unifiedDeviceId,
    bridgePort: identityRes?.bridgePort || 47831,
    lanPort: identityRes?.lanPort || 47832,
    queueDepth: ping.queueDepth,
    uploaded: ackIds.length,
    acked: ackedCount
  };
}
