// Only the dedicated account session has a native message delegate.
if (window === window.top && location.origin === "https://accounts.firefox.com") {
  const channel = browser.runtime.connectNative("horizonAccounts");
  const receive = event => {
    if (typeof event.detail !== "string") return;
    let envelope;
    try { envelope = JSON.parse(event.detail); } catch { return; }
    if (envelope?.id === "account_updates" && envelope.message) {
      channel.postMessage(envelope.message);
    }
  };
  window.addEventListener("WebChannelMessageToChrome", receive);
  channel.onDisconnect.addListener(() => window.removeEventListener("WebChannelMessageToChrome", receive));
  channel.onMessage.addListener(message => {
    const detail = JSON.stringify({id: "account_updates", message});
    window.dispatchEvent(new CustomEvent("WebChannelMessageToContent", {detail}));
  });
}
