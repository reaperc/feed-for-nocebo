// Reads whether Google's "Show Discover on home page" switch is on, and scrolls to it once.
// It never changes anything: the switch is the person's to press.
(() => {
  if (window.__feedSettingsWatch) return;
  window.__feedSettingsWatch = true;
  let last = null;
  let scrolled = false;
  const check = () => {
    const switches = Array.from(document.querySelectorAll('[role="switch"]'));
    const discover = switches.find(s => /discover/i.test(s.textContent + ' ' + (s.getAttribute('aria-label') || '')));
    let state = null;
    if (discover) {
      const box = discover.querySelector('input[type="checkbox"]');
      const aria = discover.getAttribute('aria-checked');
      state = (aria ? aria === 'true' : !!(box && box.checked)) ? 'on' : 'off';
      if (!scrolled) {
        scrolled = true;
        discover.scrollIntoView({ block: 'center' });
      }
    } else if (switches.length > 0) {
      state = 'not offered';
    }
    if (state && state !== last) {
      last = state;
      console.log('[FeedSettings] discover=' + state);
    }
  };
  check();
  let timer;
  new MutationObserver(() => { clearTimeout(timer); timer = setTimeout(check, 150); })
    .observe(document.documentElement, { childList: true, subtree: true, attributes: true, attributeFilter: ['aria-checked', 'checked'] });
  document.addEventListener('change', () => setTimeout(check, 50), true);
})();
