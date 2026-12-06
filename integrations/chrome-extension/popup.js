import { buildFocusShieldUiState, getUserDayBucket, todayDateKey } from "./core_logic.js";

async function render() {
  const cfg = await chrome.storage.local.get([
    "monitoringPaused",
    "focusShieldActive",
    "remoteLeaseActive",
    "bypassUntilMs",
    "dailyBucketsByUser",
    "userId",
    "userEmail",
    "lastSyncAtMs",
    "lastNativeBridgeStatus"
  ]);

  const bucket = getUserDayBucket(cfg.dailyBucketsByUser, cfg.userId, todayDateKey());
  let studySec = 0;
  let distractSec = 0;
  for (const item of Object.values(bucket)) {
    if (item.category === "STUDY" || item.category === "PRODUCTIVE") {
      studySec += item.durationSeconds || 0;
    } else if (item.category === "DISTRACTION" || item.category === "BLOCKED") {
      distractSec += item.durationSeconds || 0;
    }
  }

  document.getElementById("studyMin").textContent = `${Math.floor(studySec / 60)}m`;
  document.getElementById("distractMin").textContent = `${Math.floor(distractSec / 60)}m`;

  const shieldBadge = document.getElementById("shieldBadge");
  const uiState = buildFocusShieldUiState({
    focusShieldActive: Boolean(cfg.focusShieldActive),
    remoteLeaseActive: Boolean(cfg.remoteLeaseActive),
    monitoringPaused: Boolean(cfg.monitoringPaused),
    bypassUntilMs: cfg.bypassUntilMs || 0,
    nowMs: Date.now()
  });
  shieldBadge.textContent = uiState.badgeText;
  shieldBadge.className = `badge ${uiState.badgeClass}`;

  document.getElementById("togglePause").textContent = cfg.monitoringPaused
    ? "Resume Domain Tracking"
    : "Pause Domain Tracking";
  document.getElementById("toggleShield").textContent = cfg.focusShieldActive
    ? "Disarm Local Shield"
    : "Arm Local Focus Shield";

  document.getElementById("accountLine").textContent = cfg.userId
    ? `Signed in: ${cfg.userEmail || cfg.userId}`
    : "Not signed in — open Settings to sign in with Google";

  const bridge = cfg.lastNativeBridgeStatus;
  document.getElementById("bridgeStatus").textContent = bridge?.connected
    ? `Windows Bridge: Connected (${bridge.acked || 0} relayed)`
    : "Windows Bridge: Part 4.2 desktop host not installed / standby";

  document.getElementById("syncStatus").textContent = cfg.lastSyncAtMs
    ? `Last sync: ${new Date(cfg.lastSyncAtMs).toLocaleTimeString()}`
    : "Last sync: awaiting first sync";
}

document.getElementById("toggleShield").addEventListener("click", async () => {
  const { focusShieldActive } = await chrome.storage.local.get(["focusShieldActive"]);
  await chrome.storage.local.set({ focusShieldActive: !focusShieldActive });
  render();
});

document.getElementById("togglePause").addEventListener("click", async () => {
  const { monitoringPaused } = await chrome.storage.local.get(["monitoringPaused"]);
  await chrome.storage.local.set({ monitoringPaused: !monitoringPaused });
  render();
});

document.getElementById("syncNow").addEventListener("click", () => {
  document.getElementById("syncStatus").textContent = "Syncing with Firestore & Windows Bridge...";
  chrome.runtime.sendMessage({ type: "SYNC_NOW" }, (res) => {
    document.getElementById("syncStatus").textContent = res
      ? `Synced ${res.synced} domains, ${res.windowsUploaded || 0} Win events (${res.reason})`
      : "Sync completed";
    render();
  });
});

document.getElementById("openOptions").addEventListener("click", () => {
  chrome.runtime.openOptionsPage();
});

render();
