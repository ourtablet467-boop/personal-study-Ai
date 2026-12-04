const params = new URLSearchParams(window.location.search);
const domain = params.get("domain") || "this site";
document.getElementById("msg").textContent =
  `${domain} is blocked while NOVA Focus Shield is armed. Stay locked in on your study goal!`;

document.getElementById("backBtn").addEventListener("click", () => {
  window.close();
});

document.getElementById("bypassBtn").addEventListener("click", () => {
  chrome.runtime.sendMessage({ type: "BYPASS_2MIN" }, () => {
    window.location.href = `https://${domain}`;
  });
});
