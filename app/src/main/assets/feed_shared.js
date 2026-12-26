// Used by the scripts for both tabs.
(() => {
  if (window.__feedShared) return;
  const googleHost = h => /(^|\.)(google\.[a-z.]{2,6}|gstatic\.com|googleusercontent\.com|googleapis\.com)$/.test(h);

  // The article's own address, taken out of Google's forwarding links
  const articleUrl = (href) => {
    try {
      let u = new URL(href, location.href);
      if (googleHost(u.hostname) && u.pathname === '/url') u = new URL(u.searchParams.get('q') || u.searchParams.get('url'));
      const amp = googleHost(u.hostname) && u.pathname.match(/^\/amp\/(s\/)?(.+)$/);
      if (amp) u = new URL((amp[1] ? 'https://' : 'http://') + amp[2] + u.search);
      return /^https?:$/.test(u.protocol) && !googleHost(u.hostname) ? u : null;
    } catch (_) { return null; }
  };

  // Google can add stories one by one or as a whole batch in one box. Look inside such boxes, so
  // that a batch is never handled, or hidden, as if it were a single story.
  const linkOf = (el) => {
    const a = el.matches('a[href]') ? el : el.querySelector('a[href]');
    if (!a) return null;
    const u = articleUrl(a.getAttribute('href'));
    return u ? u.href : a.getAttribute('href');
  };
  const split = (el, depth) => {
    if (depth > 5) return [el];
    const kids = Array.from(el.children).filter(k => k.id !== 'glass-discover-refresh' && !k.matches('.feed-tool, script, style'));
    const holders = kids.filter(k => linkOf(k) && k.textContent.trim().length > 15);
    if (new Set(holders.map(linkOf)).size >= 2) return kids.flatMap(k => split(k, depth + 1));
    if (holders.length === 1) {
      const inner = split(holders[0], depth + 1);
      if (inner.length > 1) return inner;
    }
    return [el];
  };
  // Remembered per child until something in it changes
  const storiesIn = (list) => Array.from(list.children).flatMap(child => {
    if (child.id === 'glass-discover-refresh' || child.matches('.feed-tool, script, style')) return [];
    const size = child.querySelectorAll('a[href]').length;
    if (!child.__feedSplit || child.__feedSplit.size !== size || child.__feedSplit.found.some(f => !f.isConnected)) {
      child.__feedSplit = { size, found: split(child, 0) };
    }
    return child.__feedSplit.found;
  });
  // Where the stories are: marked by Google, or else the box around the first big pictures
  const findList = () => {
    const cards = Array.from(document.querySelectorAll('[data-tweed-card]'));
    const firstTweed = cards.find(c => window.getComputedStyle(c).display !== 'none') || null;
    if (firstTweed && firstTweed.parentElement) {
      return { firstCard: firstTweed, feedList: firstTweed.parentElement, totalCards: cards.length };
    }

    const feedImgs = Array.from(document.querySelectorAll('img')).filter(img => {
      const r = img.getBoundingClientRect();
      return r.width > 150 && r.height > 80;
    });
    // The logo of the day is a big picture too. So a list is only a box with several tall parts that each
    // lead to an article, and the first picture inside such a box counts
    for (const [several, tall] of [[3, 60], [2, 150]]) {
      for (const img of feedImgs) {
        for (let node = img; node.parentElement && node.parentElement !== document.documentElement; node = node.parentElement) {
          const parts = Array.from(node.parentElement.children).filter(c => c.getBoundingClientRect().height > tall && linkIn(c));
          if (parts.length >= several && parts.includes(node)) return { firstCard: parts[0], feedList: node.parentElement, totalCards: cards.length };
        }
      }
    }
    // Stories without a link that this script can read: go by the last big picture, which is never the logo
    let node = feedImgs[feedImgs.length - 1];
    while (feedImgs.length > 1 && node.parentElement && node.parentElement !== document.body) {
      const big = Array.from(node.parentElement.children).filter(c => c.getBoundingClientRect().height > 150);
      if (big.length >= 3) return { firstCard: big.find(c => c.querySelector('img')) || big[0], feedList: node.parentElement, totalCards: cards.length };
      node = node.parentElement;
    }
    return { firstCard: null, feedList: null, totalCards: cards.length };
  };

  // The same story under two addresses still counts once
  const storyKey = url => { try { const u = new URL(url); return u.hostname.replace(/^(www|m|amp)\./, '') + u.pathname.replace(/\/+$/, ''); } catch (_) { return url; } };
  const styleKey = text => { let h = 0; for (let i = 0; i < text.length; i++) h = (h * 31 + text.charCodeAt(i)) | 0; return h; };
  const clean = t => (t || '').replace(/\s+/g, ' ').trim();
  const linkIn = (box) => {
    for (const a of box.querySelectorAll('a[href]')) {
      const url = articleUrl(a.getAttribute('href'));
      if (url) return { a, url };
    }
    return null;
  };
  // The colors of the chosen look, or Google's own when none was given
  const colors = (dark) => Object.assign(dark
    ? { page: '#000', card: '#141414', line: '#2c2d30', ink: '#e8eaed', soft: '#9aa0a6', accent: '#8ab4f8', onAccent: '#000' }
    : { page: '#fff', card: '#f1f3f4', line: '#dadce0', ink: '#202124', soft: '#5f6368', accent: '#1a73e8', onAccent: '#fff' }, { box: '', corners: -1, font: '', tone: '' }, window.__feedLook);
  window.__feedShared = { colors, googleHost, articleUrl, storiesIn, findList, storyKey, styleKey, linkIn, clean };

  // Tell the app when a box inside the page is scrolled down, so that pulling down there scrolls
  // up and doesn't refresh the feed
  // The box that scrolls the stories: the page itself, or a box inside it
  const scrollerOf = (el) => {
    for (let e = el && el.parentElement; e && e !== document.body && e !== document.documentElement; e = e.parentElement) {
      if (e.scrollHeight > e.clientHeight + 4 && e.clientHeight > window.innerHeight * 0.5 && /auto|scroll/.test(getComputedStyle(e).overflowY)) return e;
    }
    return document.scrollingElement || document.documentElement;
  };
  window.__feedShared.scrollerOf = scrollerOf;

  let told = '';
  document.addEventListener('scroll', e => {
    const el = e.target;
    if (!el || el === document || !el.clientHeight || el.clientHeight < window.innerHeight * 0.5) return;
    const above = el.scrollTop > 0, below = el.scrollTop + el.clientHeight < el.scrollHeight - 2;
    if (told === `${above}${below}`) return;
    told = `${above}${below}`;
    if (window.GlassBridge && window.GlassBridge.setScrolledInside) window.GlassBridge.setScrolledInside(above, below);
  }, { passive: true, capture: true });
})();
