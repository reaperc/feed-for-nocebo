(() => {
  // AMOLED black: turn the page's dark greys into pure black.
  // Google News and Discover use about #202124 for the page and #303134 for boxes on it.
  if (!window.__feedBlack || !document.head) return;
  const PAGE_MAX = 44;   // darker greys are page background -> #000000
  const RAISED_MAX = 56; // slightly lighter greys are boxes -> kept just visible
  const RAISED = 20;     // #141414

  const convert = (r, g, b, a, whole) => {
    const hi = Math.max(r, g, b);
    const lo = Math.min(r, g, b);
    if (a === 0 || hi === 0 || hi > RAISED_MAX || hi - lo > 14) return whole;
    const v = hi <= PAGE_MAX ? 0 : RAISED;
    return a < 1 ? `rgba(${v}, ${v}, ${v}, ${a})` : `rgb(${v}, ${v}, ${v})`;
  };
  const COLOR = /rgba?\(\s*(\d+),\s*(\d+),\s*(\d+)(?:,\s*([\d.]+))?\s*\)/g;
  const blacken = (value) => value.replace(COLOR, (m, r, g, b, a) =>
    convert(+r, +g, +b, a === undefined ? 1 : +a, m));

  const fix = (el) => {
    if (el.nodeType !== 1 || el.id === 'glass-discover-refresh') return;
    const cs = window.getComputedStyle(el);
    const bg = cs.backgroundColor || '';
    const newBg = blacken(bg);
    if (newBg !== bg) el.style.setProperty('background-color', newBg, 'important');
    const img = cs.backgroundImage || '';
    if (img.includes('gradient(')) {
      const newImg = blacken(img);
      if (newImg !== img) el.style.setProperty('background-image', newImg, 'important');
    }
  };
  const fixTree = (root) => {
    fix(root);
    if (root.querySelectorAll) root.querySelectorAll('*').forEach(fix);
  };

  if (!document.getElementById('feed-black-style')) {
    const style = document.createElement('style');
    style.id = 'feed-black-style';
    style.textContent = 'html, body { background: #000000 !important; background-color: #000000 !important; }';
    document.head.appendChild(style);
  }
  if (document.body) fixTree(document.body);

  // Runs before the next paint, so newly loaded stories never show in grey first
  if (!window.__feedBlackObserver) {
    window.__feedBlackObserver = new MutationObserver((records) => {
      records.forEach((rec) => rec.addedNodes.forEach((n) => { if (n.nodeType === 1) fixTree(n); }));
    });
    window.__feedBlackObserver.observe(document.documentElement, { childList: true, subtree: true });
  }
})();
