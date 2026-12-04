async function load() {
  const cfg = await chrome.storage.local.get([
    "firebaseProjectId",
    "firestoreDatabaseId",
    "userId",
    "idToken",
    "customRules"
  ]);
  document.getElementById("firebaseProjectId").value = cfg.firebaseProjectId || "";
  document.getElementById("firestoreDatabaseId").value = cfg.firestoreDatabaseId || "";
  document.getElementById("userId").value = cfg.userId || "";
  document.getElementById("idToken").value = cfg.idToken || "";
  document.getElementById("customRules").value = JSON.stringify(cfg.customRules || [], null, 2);
}

document.getElementById("saveBtn").addEventListener("click", async () => {
  let rules = [];
  try {
    rules = JSON.parse(document.getElementById("customRules").value || "[]");
  } catch {
    document.getElementById("savedMsg").textContent = "Invalid JSON in Custom Rules.";
    return;
  }
  await chrome.storage.local.set({
    firebaseProjectId: document.getElementById("firebaseProjectId").value.trim(),
    firestoreDatabaseId: document.getElementById("firestoreDatabaseId").value.trim(),
    userId: document.getElementById("userId").value.trim(),
    idToken: document.getElementById("idToken").value.trim(),
    customRules: Array.isArray(rules) ? rules : []
  });
  document.getElementById("savedMsg").textContent = "Saved locally.";
});

load();
