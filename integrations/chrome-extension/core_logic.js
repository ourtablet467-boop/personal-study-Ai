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
  if (!startedAtMs || nowMs <= startedAtMs) return 0;
  const raw = Math.floor((nowMs - startedAtMs) / 1000);
  if (raw < 5) return 0;
  return Math.min(maxDeltaSec, raw);
}

export function buildDnrDynamicRules({
  customRules = [],
  focusShieldActive = false,
  monitoringPaused = false,
  bypassUntilMs = 0,
  nowMs = Date.now(),
  blockedBaseUrl = "chrome-extension://ext/blocked.html"
}) {
  if (!focusShieldActive || monitoringPaused || (bypassUntilMs && nowMs < bypassUntilMs)) {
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
 * Sends ACK_EVENTS ONLY for events whose Firestore upload succeeded.
 */
export async function syncWindowsNativeBridge({
  sendNative,
  uploadEvent,
  uploadWindowsDevice,
  policyPayload
}) {
  const ping = await sendNative({
    type: "PING",
    requestId: `ping_${Date.now()}`
  });
  if (!ping || !ping.ok) {
    return { connected: false, uploaded: 0, acked: 0, ping };
  }

  const batch = await sendNative({
    type: "FETCH_PENDING",
    requestId: `fetch_${Date.now()}`,
    limit: 50
  });
  if (!batch || !batch.ok) {
    return { connected: true, uploaded: 0, acked: 0, ping };
  }

  if (batch.device && typeof uploadWindowsDevice === "function") {
    await uploadWindowsDevice(batch.device);
  }

  const events = Array.isArray(batch.events) ? batch.events : [];
  const ackIds = [];
  for (const ev of events) {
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
    windowsDeviceId: ping.deviceId,
    queueDepth: ping.queueDepth,
    uploaded: ackIds.length,
    acked: ackedCount
  };
}
