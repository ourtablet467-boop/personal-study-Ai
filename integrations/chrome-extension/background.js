// Sprout NOVA Browser Companion (Manifest V3)
// Privacy guarantee: inspects ONLY active tab hostname and duration.
// Never injects content scripts, never reads page DOM/text, and never embeds Gemini API keys.

const SYNC_ALARM = "nova_sync_alarm";

const DEFAULT_RULES = [
  { domain: "scholar.google.com", category: "STUDY", shieldBlocked: false },
  { domain: "coursera.org", category: "STUDY", shieldBlocked: false },
  { domain: "khanacademy.org", category: "STUDY", shieldBlocked: false },
  { domain: "arxiv.org", category: "STUDY", shieldBlocked: false },
  { domain: "notion.so", category: "PRODUCTIVE", shieldBlocked: false },
  { domain: "docs.google.com", category: "PRODUCTIVE", shieldBlocked: false },
  { domain: "youtube.com", category: "DISTRACTION", shieldBlocked: true },
  { domain: "reddit.com", category: "DISTRACTION", shieldBlocked: true },
  { domain: "tiktok.com", category: "BLOCKED", shieldBlocked: true },
  { domain: "instagram.com", category: "DISTRACTION", shieldBlocked: true },
  { domain: "x.com", category: "DISTRACTION", shieldBlocked: true }
];

let activeDomain = null;
let activeStartedAtMs = Date.now();

function todayDateKey() {
  const now = new Date();
  const y = now.getFullYear();
  const m = String(now.getMonth() + 1).padStart(2, "0");
  const d = String(now.getDate()).padStart(2, "0");
  return `${y}-${m}-${d}`;
}

function extractHostname(urlString) {
  try {
    const url = new URL(urlString);
    if (url.protocol !== "http:" && url.protocol !== "https:") return null;
    return url.hostname.replace(/^www\./i, "").toLowerCase();
  } catch {
    return null;
  }
}

async function getConfig() {
  const data = await chrome.storage.local.get([
    "deviceId",
    "firebaseProjectId",
    "firestoreDatabaseId",
    "userId",
    "idToken",
    "monitoringPaused",
    "focusShieldActive",
    "bypassUntilMs",
    "customRules",
    "dailyBuckets"
  ]);
  if (!data.deviceId) {
    data.deviceId = "browser_" + crypto.randomUUID().replace(/-/g, "").slice(0, 12);
    await chrome.storage.local.set({ deviceId: data.deviceId });
  }
  return data;
}

function classifyDomain(hostname, customRules) {
  const combined = [...(customRules || []), ...DEFAULT_RULES];
  const match = combined.find(
    (r) => hostname === r.domain || hostname.endsWith("." + r.domain)
  );
  return match || { domain: hostname, category: "NEUTRAL", shieldBlocked: false };
}

async function flushCurrentSegment() {
  const now = Date.now();
  if (!activeDomain) {
    activeStartedAtMs = now;
    return;
  }
  const elapsedSec = Math.floor((now - activeStartedAtMs) / 1000);
  activeStartedAtMs = now;
  if (elapsedSec < 5) return;

  const cfg = await getConfig();
  if (cfg.monitoringPaused) return;

  const dateKey = todayDateKey();
  const rule = classifyDomain(activeDomain, cfg.customRules);
  const buckets = cfg.dailyBuckets || {};
  const dayBucket = buckets[dateKey] || {};
  const existing = dayBucket[activeDomain] || {
    domain: activeDomain,
    category: rule.category,
    durationSeconds: 0,
    startedAt: now - elapsedSec * 1000,
    endedAt: now
  };
  existing.durationSeconds += elapsedSec;
  existing.endedAt = now;
  existing.category = rule.category;

  dayBucket[activeDomain] = existing;
  buckets[dateKey] = dayBucket;
  await chrome.storage.local.set({ dailyBuckets: buckets });
}

async function handleActiveUrlChange(tabId, urlString) {
  await flushCurrentSegment();
  const host = extractHostname(urlString);
  activeDomain = host;
  activeStartedAtMs = Date.now();

  if (!host) return;
  const cfg = await getConfig();
  const now = Date.now();
  const bypassed = cfg.bypassUntilMs && now < cfg.bypassUntilMs;
  if (cfg.focusShieldActive && !cfg.monitoringPaused && !bypassed) {
    const rule = classifyDomain(host, cfg.customRules);
    if (rule.shieldBlocked || rule.category === "BLOCKED") {
      const blockedPage =
        chrome.runtime.getURL("blocked.html") +
        "?domain=" +
        encodeURIComponent(host);
      chrome.tabs.update(tabId, { url: blockedPage });
    }
  }
}

async function syncBucketsToFirestore() {
  await flushCurrentSegment();
  const cfg = await getConfig();
  if (!cfg.firebaseProjectId || !cfg.firestoreDatabaseId || !cfg.userId || !cfg.idToken) {
    return { synced: 0, reason: "missing_config" };
  }
  const dateKey = todayDateKey();
  const dayBucket = (cfg.dailyBuckets && cfg.dailyBuckets[dateKey]) || {};
  const entries = Object.values(dayBucket).filter((e) => e.durationSeconds >= 10);
  if (entries.length === 0) return { synced: 0, reason: "empty" };

  const base = `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(
    cfg.firebaseProjectId
  )}/databases/${encodeURIComponent(cfg.firestoreDatabaseId)}/documents`;
  const nowIso = new Date().toISOString();

  let synced = 0;
  for (const item of entries) {
    const safeDomain = item.domain.replace(/[^a-zA-Z0-9_.-]/g, "_").slice(0, 64);
    const docId = `${cfg.deviceId}_${dateKey}_${safeDomain}`.slice(0, 120);
    const url = `${base}/users/${encodeURIComponent(cfg.userId)}/activityEvents/${encodeURIComponent(docId)}`;

    const body = {
      fields: {
        userId: { stringValue: cfg.userId },
        deviceId: { stringValue: cfg.deviceId },
        platform: { stringValue: "BROWSER" },
        applicationIdentifier: { stringValue: "chrome" },
        domain: { stringValue: item.domain },
        activityCategory: { stringValue: item.category },
        dateKey: { stringValue: dateKey },
        startedAt: { integerValue: String(Math.floor(item.startedAt)) },
        endedAt: { integerValue: String(Math.floor(item.endedAt)) },
        durationSeconds: { integerValue: String(Math.floor(item.durationSeconds)) },
        eventSource: { stringValue: "BROWSER_EXTENSION" },
        sessionId: { stringValue: "" },
        syncTimestamp: { timestampValue: nowIso },
        createdAt: { timestampValue: nowIso },
        updatedAt: { timestampValue: nowIso }
      }
    };

    try {
      const resp = await fetch(url, {
        method: "PATCH",
        headers: {
          Authorization: `Bearer ${cfg.idToken}`,
          "Content-Type": "application/json"
        },
        body: JSON.stringify(body)
      });
      if (resp.ok) synced++;
    } catch {
      // Retain local bucket for next alarm retry
    }
  }
  return { synced, reason: "ok" };
}

chrome.runtime.onInstalled.addListener(() => {
  chrome.alarms.create(SYNC_ALARM, { periodInMinutes: 5 });
});

chrome.alarms.onAlarm.addListener((alarm) => {
  if (alarm.name === SYNC_ALARM) {
    syncBucketsToFirestore();
  }
});

chrome.tabs.onActivated.addListener(async ({ tabId }) => {
  try {
    const tab = await chrome.tabs.get(tabId);
    if (tab && tab.url) await handleActiveUrlChange(tabId, tab.url);
  } catch {
    // Ignore closed tabs
  }
});

chrome.tabs.onUpdated.addListener(async (tabId, changeInfo, tab) => {
  if (changeInfo.url && tab.active) {
    await handleActiveUrlChange(tabId, changeInfo.url);
  }
});

chrome.idle.onStateChanged.addListener(async (state) => {
  if (state !== "active") {
    await flushCurrentSegment();
    activeDomain = null;
  }
});

chrome.runtime.onMessage.addListener((msg, _sender, sendResponse) => {
  if (msg && msg.type === "SYNC_NOW") {
    syncBucketsToFirestore().then(sendResponse);
    return true;
  }
  if (msg && msg.type === "BYPASS_2MIN") {
    chrome.storage.local.set({ bypassUntilMs: Date.now() + 120_000 }).then(() => {
      sendResponse({ ok: true });
    });
    return true;
  }
  return false;
});
