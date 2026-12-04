function todayKey() {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
}

async function render() {
  const cfg = await chrome.storage.local.get([
    "monitoringPaused",
    "focusShieldActive",
    "dailyBuckets",
    "userId"
  ]);
  const bucket = (cfg.dailyBuckets && cfg.dailyBuckets[todayKey()]) || {};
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
  document.getElementById("togglePause").textContent = cfg.monitoringPaused ? "Resume Tracking" : "Pause Tracking";
  document.getElementById("toggleShield").textContent = cfg.focusShieldActive ? "Disarm Focus Shield" : "Arm Focus Shield";
  document.getElementById("statusLine").textContent = cfg.userId
    ? `Shield: ${cfg.focusShieldActive ? "ARMED" : "Standby"} • ${cfg.monitoringPaused ? "Paused" : "Active"}`
    : "Not connected yet — open Settings to link Firebase UID & ID token.";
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
  chrome.runtime.sendMessage({ type: "SYNC_NOW" }, (res) => {
    document.getElementById("statusLine").textContent = res
      ? `Sync: ${res.synced} domains (${res.reason})`
      : "Sync finished";
  });
});

document.getElementById("openOptions").addEventListener("click", () => {
  chrome.runtime.openOptionsPage();
});

render();
