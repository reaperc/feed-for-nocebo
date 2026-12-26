// Discover | Google News lies over the page and slides away while scrolling. This keeps room for it at
// the very top of the page, once, so that nothing in the page moves when the bar comes or goes.
// Google's own bars that stick to the top stay right below it.
(() => {
  const S = window.__feedShared, app = window.GlassBridge;
  if (!window.__feedBarPx || !S || !app || !app.setBarRoom) return;
  if (window.__feedBar) { window.__feedBar.run(); return; }

  const H = Math.round(window.__feedBarPx / (window.devicePixelRatio || 1));
  const animate = () => (window.__feedOptions || {}).animate !== false;
  const news = /(^|\.)news\.google\./.test(location.hostname);
  const followers = new Map(); // Google's own bars, with the top that Google gave them
  let shown = true, told = null, box = null;

  const style = document.createElement('style');
  style.id = 'feed-bar-style';
  const room = () => {
    style.textContent = told === false ? '' : box
      ? `[data-feed-box]{padding-top:${H}px!important}`
      : `html{padding-top:${H}px!important}`;
  };

  const list = () => window.__feedList && window.__feedList.isConnected ? window.__feedList : null;
  const first = () => {
    if (!news) return list() && S.storiesIn(list())[0] || null;
    return Array.from(document.querySelectorAll('article')).slice(0, 5).find(a => a.getBoundingClientRect().height > 0) || null;
  };
  const scrolled = () => box ? box.scrollTop : (document.scrollingElement || document.documentElement).scrollTop;

  const put = (el, own) => {
    if (animate()) el.style.setProperty('transition', 'top .18s ease-out');
    el.style.setProperty('top', `${own + (shown ? H : 0)}px`, 'important');
  };

  // Everything outside the stories that Google places by itself at the top of the screen
  const scan = () => {
    const stories = list(), stick = [], lower = [], at = scrolled();
    let left = 1500;
    const walk = (el, placed) => {
      for (const c of el.children) {
        if (--left < 0) return;
        if (c === stories || c.id === 'feed-undo' || /^(ARTICLE|SCRIPT|STYLE|SVG)$/i.test(c.tagName) || followers.has(c)) continue;
        const cs = getComputedStyle(c);
        if (cs.display === 'none') continue;
        const top = parseFloat(cs.top);
        if ((cs.position === 'fixed' || cs.position === 'sticky' || cs.position === '-webkit-sticky') && top >= 0 && top < H) {
          if (c.getBoundingClientRect().height > 0) stick.push([c, top]);
          continue;
        }
        // Measured from the page's edge, so the room doesn't reach it
        if (cs.position === 'absolute' && !placed && !c.__feedLowered && top >= 0 && top < H) {
          const r = c.getBoundingClientRect();
          if (r.height > 0 && r.top + at < H - 1) lower.push([c, parseFloat(cs.marginTop) || 0]);
        }
        walk(c, placed || cs.position !== 'static' || (cs.transform && cs.transform !== 'none'));
      }
    };
    walk(document.body, getComputedStyle(document.body).position !== 'static');
    lower.forEach(([el, own]) => { el.__feedLowered = true; el.style.setProperty('margin-top', `${own + H}px`, 'important'); });
    stick.forEach(([el, own]) => { followers.set(el, own); put(el, own); });
    followers.forEach((own, el) => { if (!el.isConnected) followers.delete(el); });
  };

  const run = () => {
    if (told === false) return;
    const story = first();
    if (story && !box) {
      const by = S.scrollerOf(story);
      if (by !== (document.scrollingElement || document.documentElement) && by !== document.body) {
        box = by;
        box.setAttribute('data-feed-box', '');
      }
    }
    if (style.parentNode !== document.head) document.head.appendChild(style);
    room();
    scan();
    // Would the bar cover the first story, or does the box not start at the top? Then it stays put.
    const good = !story || (story.getBoundingClientRect().top + scrolled() >= H - 1 &&
      (!box || box.getBoundingClientRect().top <= 2));
    if (good === told) return;
    told = good;
    if (!good) {
      room();
      followers.forEach((own, el) => el.style.setProperty('top', `${own}px`, 'important'));
      followers.clear();
    }
    app.setBarRoom(good);
  };

  const typing = () => {
    const a = document.activeElement;
    return !!a && (a.tagName === 'TEXTAREA' || a.isContentEditable === true ||
      (a.tagName === 'INPUT' && !/^(button|submit|reset|checkbox|radio|range|file|image|hidden)$/i.test(a.type)));
  };
  let typed = false;
  const typingNow = () => setTimeout(() => {
    if (typing() === typed) return;
    typed = !typed;
    app.setTyping(typed);
  }, 60);
  document.addEventListener('focusin', typingNow, true);
  document.addEventListener('focusout', typingNow, true);

  document.addEventListener('scroll', e => {
    if (box && e.target === box) app.boxScrolledTo(Math.round(box.scrollTop * (window.devicePixelRatio || 1)));
  }, { passive: true, capture: true });

  let timer = 0;
  new MutationObserver(() => {
    if (!timer) timer = setTimeout(() => { timer = 0; run(); typingNow(); }, 300);
  }).observe(document.body, { childList: true, subtree: true });

  window.__feedBar = { run, isShown: () => shown, shown: (now) => { shown = now; followers.forEach((own, el) => put(el, own)); } };
  run();
})();
