async function render() {
  const cfg = await chrome.storage.local.get([
    "userId",
    "userEmail",
    "deviceName",
    "firebaseApiKey",
    "oauthClientId",
    "customRules",
    "lastNativeBridgeStatus"
  ]);

  document.getElementById("redirectUriBox").textContent = chrome.identity.getRedirectURL();
  document.getElementById("deviceNameInput").value = cfg.deviceName || "NOVA Chrome Browser";
  document.getElementById("apiKeyInput").value = cfg.firebaseApiKey || "";
  document.getElementById("oauthClientInput").value = cfg.oauthClientId || "";

  document.getElementById("authStateLine").textContent = cfg.userId
    ? `Connected as ${cfg.userEmail || cfg.userId} (UID synced automatically).`
    : "Not connected yet. Expand Setup below if signing in for the first time.";

  const rules = Array.isArray(cfg.customRules) ? cfg.customRules : [];
  const rulesList = document.getElementById("rulesList");
  rulesList.innerHTML = "";
  if (rules.length === 0) {
    const empty = document.createElement("p");
    empty.textContent = "No custom rules added yet.";
    rulesList.appendChild(empty);
  } else {
    rules.forEach((r, idx) => {
      const row = document.createElement("div");
      row.className = "rule-item";
      const span = document.createElement("span");
      span.textContent = `${r.domain} • ${r.category} • ${r.shieldBlocked ? "Shielded" : "Logged only"}`;
      const btn = document.createElement("button");
      btn.className = "btn-danger rule-del";
      btn.textContent = "Remove";
      btn.addEventListener("click", async () => {
        const next = rules.filter((_, i) => i !== idx);
        await chrome.storage.local.set({ customRules: next });
        render();
      });
      row.appendChild(span);
      row.appendChild(btn);
      rulesList.appendChild(row);
    });
  }

  const extIdEl = document.getElementById("extIdBox");
  if (extIdEl && chrome?.runtime?.id) {
    extIdEl.textContent = chrome.runtime.id;
  }

  const bridge = cfg.lastNativeBridgeStatus;
  if (bridge?.connected) {
    document.getElementById("bridgeDetail").textContent =
      `Connected to Windows agent v${bridge.agentVersion || "1.2.0"} (device: ${bridge.windowsDeviceId || "win"}, queue remaining: ${bridge.queueDepth ?? 0}, last relay acked: ${bridge.acked ?? 0}).`;
  }
}

document.getElementById("saveSetupBtn").addEventListener("click", async () => {
  await chrome.storage.local.set({
    deviceName: document.getElementById("deviceNameInput").value.trim() || "NOVA Chrome Browser",
    firebaseApiKey: document.getElementById("apiKeyInput").value.trim(),
    oauthClientId: document.getElementById("oauthClientInput").value.trim()
  });
  document.getElementById("statusMsg").textContent = "Saved client configuration.";
});

document.getElementById("signInBtn").addEventListener("click", async () => {
  await chrome.storage.local.set({
    deviceName: document.getElementById("deviceNameInput").value.trim() || "NOVA Chrome Browser",
    firebaseApiKey: document.getElementById("apiKeyInput").value.trim(),
    oauthClientId: document.getElementById("oauthClientInput").value.trim()
  });
  document.getElementById("statusMsg").textContent = "Launching Google Sign-In...";
  chrome.runtime.sendMessage({ type: "GOOGLE_SIGN_IN" }, (res) => {
    document.getElementById("statusMsg").textContent = res?.ok
      ? `Signed in cleanly as ${res.email || res.userId}.`
      : `Sign-In failed: ${res?.error || "Unknown error"}`;
    render();
  });
});

document.getElementById("signOutBtn").addEventListener("click", () => {
  chrome.runtime.sendMessage({ type: "SIGN_OUT" }, () => {
    document.getElementById("statusMsg").textContent = "Signed out from Chrome Extension.";
    render();
  });
});

document.getElementById("addRuleBtn").addEventListener("click", async () => {
  const domain = document
    .getElementById("newDomain")
    .value.trim()
    .replace(/^https?:\/\//i, "")
    .replace(/^www\./i, "")
    .split("/")[0]
    .toLowerCase();
  if (!domain) return;
  const category = document.getElementById("newCategory").value;
  const shieldBlocked = document.getElementById("newBlocked").checked;
  const cfg = await chrome.storage.local.get(["customRules"]);
  const next = [...(Array.isArray(cfg.customRules) ? cfg.customRules : [])].filter(
    (r) => r.domain !== domain
  );
  next.push({ domain, category, shieldBlocked });
  await chrome.storage.local.set({ customRules: next });
  document.getElementById("newDomain").value = "";
  render();
});

document.getElementById("testBridgeBtn").addEventListener("click", () => {
  document.getElementById("statusMsg").textContent = "Querying com.nova.local_bridge...";
  chrome.runtime.sendMessage({ type: "SYNC_NOW" }, (res) => {
    document.getElementById("statusMsg").textContent = res?.bridgeConnected
      ? `Windows Bridge connected! Relayed ${res.windowsUploaded || 0} events.`
      : "Windows native host did not respond (verify registry manifest & Chrome extension ID).";
    render();
  });
});

render();
