// Discover | Google News lies over the page and slides away while scrolling. This keeps room for it at
// the very top of the page, once, so that nothing in the page moves when the bar comes or goes.
// Google's own bars that stick to the top stay right below it.
(() => {
  const S = window.__feedShared, app = window.GlassBridge;
  if (!window.__feedBarPx || !S || !app || !app.setBarRoom) return;
  if (window.__feedBar) { window.__feedBar.size(); return; }

  // H is all the room at the top. S of it lies below the status bar, where glass goes on, and stays when the
  // tabs go. B is the same at the bottom, for the phone's own buttons
  let H = 0, S0 = 0, B = 0;
  const measure = () => {
    const px = n => Math.round((n || 0) / (window.devicePixelRatio || 1));
    H = px(window.__feedBarPx); S0 = px(window.__feedTopPx); B = px(window.__feedLowPx);
    document.documentElement.style.setProperty('--feed-low', B + 'px');
  };
  measure();
  let drawnFor = [H, S0, B, window.__feedEdge || ''].join();
  const animate = () => (window.__feedOptions || {}).animate !== false;
  const news = /(^|\.)news\.google\./.test(location.hostname);
  const followers = new Map(); // Google's own bars, with the top that Google gave them
  const lowered = [];
  let shown = true, told = null, box = null;

  // What passes below the bar can be blurred. The bar itself, a view of the app's, only adds a thin color
  let frost = null;
  const edge = () => window.__feedEdge || '';
  const blurs = () => /^(frost|clear)$/.test(edge()) || edge() !== 'shade' && (window.__feedLook || {}).shape === 'glass';
  const make = () => {
    frost = document.createElement('div');
    frost.id = 'feed-frost';
    frost.className = 'feed-tool';
    frost.style.cssText = `position:fixed;left:0;right:0;top:0;z-index:9000;pointer-events:none;-webkit-backdrop-filter:blur(18px) saturate(1.5);backdrop-filter:blur(18px) saturate(1.5)`;
  };
  const frosted = () => {
    if (!blurs()) { if (frost) frost.remove(); frost = null; return; }
    if (!frost) make();
    // Next to the page's body and not in it, where Google's scripts look after everything
    if (!frost.isConnected) document.documentElement.appendChild(frost);
    // With a clear status bar only the tabs are frosted, and they float: the numbers are those of Edge in the app
    const clear = edge() === 'clear', c = (window.__feedLook || {}).corners, high = clear ? Math.max(0, H - S0 - 6) : H;
    frost.style.top = clear ? S0 + 'px' : '0';
    frost.style.left = frost.style.right = clear ? '8px' : '0';
    frost.style.borderRadius = clear ? (c >= 0 ? Math.min(c, 22) : 22) + 'px' : '0';
    frost.style.opacity = clear && !shown ? '0' : '1';
    frost.style.height = high + 'px';
    frost.style.transition = animate() ? 'transform .18s ease-out,opacity .14s ease-out' : 'none';
    frost.style.display = told === false ? 'none' : '';
    frost.style.transform = shown ? 'none' : `translateY(-${clear ? high : H - S0}px)`;
  };

  const style = document.createElement('style');
  style.id = 'feed-bar-style';
  const room = () => {
    const low = B ? `;padding-bottom:${B}px!important` : '';
    style.textContent = told === false ? '' : box
      ? `[data-feed-box]{padding-top:${H}px!important${low}}`
      : `html{padding-top:${H}px!important${low}}`;
  };

  const list = () => window.__feedList && window.__feedList.isConnected ? window.__feedList : null;
  const first = () => {
    if (!news) return list() && S.storiesIn(list())[0] || null;
    return Array.from(document.querySelectorAll('article')).slice(0, 5).find(a => a.getBoundingClientRect().height > 0) || null;
  };
  const scrolled = () => box ? box.scrollTop : (document.scrollingElement || document.documentElement).scrollTop;

  const put = (el, own) => {
    if (animate()) el.style.setProperty('transition', 'top .18s ease-out');
    el.style.setProperty('top', `${own + (shown ? H : S0)}px`, 'important');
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
    lower.forEach(([el, own]) => { el.__feedLowered = true; lowered.push([el, own]); el.style.setProperty('margin-top', `${own + H}px`, 'important'); });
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
    frosted();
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

  // The screen turned, or its edges were only known after the page
  const size = () => {
    const was = H, all = () => [H, S0, B, edge()].join(), before = drawnFor;
    measure();
    drawnFor = all();
    if (H !== was) lowered.forEach(([el, own]) => el.style.setProperty('margin-top', `${own + H}px`, 'important'));
    followers.forEach((own, el) => put(el, own));
    if (told !== false) room();
    frosted();
    run();
    if (told !== null && before !== drawnFor) app.setBarRoom(told);
  };
  window.__feedBar = { run, size, covers: () => (told === false ? 0 : shown ? H : S0), isShown: () => shown, shown: (now) => { shown = now; frosted(); followers.forEach((own, el) => put(el, own)); } };
  run();
})();
