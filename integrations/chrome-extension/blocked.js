const params = new URLSearchParams(window.location.search);
const domain = (params.get("domain") || "this site").replace(/[^a-zA-Z0-9.-]/g, "");
document.getElementById("msg").textContent =
  `${domain} is shielded during your active NOVA Focus session. Keep momentum on your syllabus!`;

document.getElementById("backBtn").addEventListener("click", () => {
  window.close();
});

document.getElementById("bypassBtn").addEventListener("click", () => {
  chrome.runtime.sendMessage({ type: "BYPASS_2MIN" }, () => {
    if (domain && domain !== "thissite") {
      window.location.href = `https://${domain}`;
    } else {
      window.history.back();
    }
  });
});
