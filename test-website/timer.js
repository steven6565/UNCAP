function startCountdown(seconds, labelId, btnId, targetUrl, stuckMode) {
  let remaining = seconds;
  const label = document.getElementById(labelId);
  const btn = document.getElementById(btnId);
  const render = () => {
    if (label) label.textContent = "Please wait " + remaining + " seconds";
  };
  render();
  const handle = setInterval(() => {
    if (!stuckMode) {
      remaining -= 1;
    }
    if (remaining <= 0) {
      clearInterval(handle);
      if (label) label.textContent = "Ready to proceed";
      if (btn) {
        btn.disabled = false;
        btn.onclick = () => { window.location.href = targetUrl; };
      }
    } else {
      render();
    }
  }, 1000);
}
