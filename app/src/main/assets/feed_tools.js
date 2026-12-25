// Works on both tabs: a share button on each story, hiding stories by word or site, and picture
// and spacing options. Everything happens on the phone; the page is only read and restyled.
(() => {
  const news = location.hostname === 'news.google.com';
  const opts = () => window.__feedOptions || {};
  const dark = () => !!window.__feedBlack;
  const { googleHost, storiesIn, linkIn, clean } = window.__feedShared;

  // ---- finding stories -------------------------------------------------------------------


  const discoverStories = () => {
    const list = window.__feedList;
    if (!list || !list.isConnected) return [];
    return storiesIn(list).map(box => {
      const found = linkIn(box);
      const url = found && found.url, link = found && found.a;
      const head = box.querySelector('[role="heading"], h1, h2, h3, h4');
      const title = clean(head && head.textContent) || clean(link && (link.getAttribute('aria-label') || link.textContent));
      return { box, url: url && url.href, host: url && url.hostname, title };
    });
  };

  const READ = 'a[href*="/read/"], a[href*="/articles/"]';
  const newsStories = () => {
    const seen = new Set(), out = [];
    document.querySelectorAll(READ).forEach(a => {
      const title = clean(a.textContent);
      if (!title) return; // the picture's copy of the same link
      let box = a.closest('article');
      for (let el = a.parentElement, i = 0; !box && el && i < 6; el = el.parentElement, i++) {
        if (el.querySelector('button')) box = el;
      }
      if (!box || seen.has(box)) return;
      seen.add(box);
      out.push({ box, url: new URL(a.getAttribute('href'), location.href).href, host: null, title });
    });
    return out;
  };

  // The publisher's name: the first short line that is neither the headline nor the age
  const AGE = /^(·\s*)?(\d+\s*(m|h|d|w|mo|y|mins?|minutes?|hrs?|hours?|days?|weeks?|months?|分|時間|日|週間|か月|ヶ月)\s*(ago|前)?|yesterday|just now|昨日|[·•])$/i;
  const sourceOf = (s) => {
    if (s.source !== undefined) return s.source;
    s.source = '';
    for (const el of s.box.querySelectorAll('*')) {
      if (el.closest('.feed-tool, button, [role="button"], [role="tooltip"], [role="heading"], h1, h2, h3, h4, time, svg, style, script')) continue;
      const t = clean(Array.from(el.childNodes).filter(n => n.nodeType === 3).map(n => n.nodeValue).join(' '));
      if (t.length < 2 || t.length > 60 || AGE.test(t) || t === s.title || s.title.includes(t)) continue;
      s.source = t.replace(/\s*[·•].*$/, '');
      break;
    }
    return s.source;
  };

  // A Discover story with only a thumbnail. Remembered, because a hidden story has no size.
  const isSmall = (s) => {
    if (news) return false;
    if (s.box.__feedSmall === undefined) {
      const screen = document.documentElement.clientWidth;
      const sizes = Array.from(s.box.querySelectorAll('img')).map(i => i.getBoundingClientRect()).filter(r => r.width >= 56 && r.height >= 56);
      if (!screen || !sizes.length) return false;
      s.box.__feedSmall = sizes.every(r => r.width < screen * 0.45);
    }
    return s.box.__feedSmall;
  };

  // ---- hiding ----------------------------------------------------------------------------

  const plain = t => clean(t).normalize('NFKC').toLowerCase();
  const noSpaces = /[\u3040-\u30ff\u3400-\u9fff\uac00-\ud7af]/; // Japanese, Chinese, Korean
  let ads = 0;
  let rulesFor = null, rules = [];
  const readRules = () => {
    const key = JSON.stringify(opts().hidden || []);
    if (key === rulesFor) return;
    rulesFor = key;
    rules = (opts().hidden || []).map(entry => {
      const text = plain(entry);
      if (text.startsWith('site:')) {
        const name = text.slice(5).trim();
        return s => !!name && !!s.box && plain(sourceOf(s)) === name;
      }
      const site = text.replace(/^https?:\/\//, '').replace(/^www\./, '').replace(/\/.*$/, '');
      if (!/\s/.test(text) && /^[^.]+(\.[^.]+)*\.[a-z]{2,}$/.test(site)) {
        return s => !!s.host && (s.host === site || s.host.endsWith('.' + site));
      }
      if (noSpaces.test(text)) return s => s.text.includes(text);
      // Whole words only, so that "cat" doesn't hide "education"
      const word = new RegExp('(^|[^\\p{L}\\p{N}])' + text.replace(/[.*+?^${}()|[\]\\]/g, '\\$&') + '($|[^\\p{L}\\p{N}])', 'u');
      return s => word.test(s.text);
    });
  };
  const setHidden = (el, hide) => {
    if (hide === el.hasAttribute('data-feed-hidden')) return;
    if (hide) {
      el.setAttribute('data-feed-hidden', '');
      el.style.setProperty('display', 'none', 'important');
    } else {
      el.removeAttribute('data-feed-hidden');
      el.style.removeProperty('display');
    }
  };
  // ---- ads -------------------------------------------------------------------------------

  // Google's own label, alone or followed by the advertiser: "Sponsored", "Ad · Shop", "広告"
  const AD_LABEL = /^(ad|ads|sponsored|advertisement|promoted|広告|スポンサー|スポンサー広告|スポンサード|プロモーション)(\s*[·•・|:：].{0,60})?$/;
  const AD_LINK = /(^|\.)(googleadservices\.com|doubleclick\.net|googlesyndication\.com|adservice\.google\.[a-z.]{2,6})$/;
  const isAd = (s) => {
    const box = s.box;
    for (const el of box.querySelectorAll('a[href], iframe[src]')) {
      try {
        const u = new URL(el.getAttribute('href') || el.getAttribute('src'), location.href);
        if (AD_LINK.test(u.hostname) || (googleHost(u.hostname) && /^\/(aclk|pagead\/)/.test(u.pathname))) return true;
      } catch (_) {}
    }
    for (const el of box.querySelectorAll('*')) {
      if (el.closest('.feed-tool') || el.closest('[role="heading"], h1, h2, h3, h4')) continue; // never judge by a headline
      const own = plain(Array.from(el.childNodes).filter(n => n.nodeType === 3).map(n => n.nodeValue).join(' '));
      if (own && own !== plain(s.title) && AD_LABEL.test(own)) return true;
      const label = el.getAttribute('aria-label');
      if (label && label.length < 30 && AD_LABEL.test(plain(label))) return true;
    }
    return false;
  };

  const matches = s => rules.some(r => r(s));

  const filter = (stories) => {
    readRules();
    const noAds = opts().hideAds !== false;
    ads = 0;
    const noSmall = opts().small === false;
    if (!rules.length && !noAds && !noSmall) {
      if (window.__feedHidAny) stories.forEach(s => setHidden(s.box, false));
      return 0;
    }
    window.__feedHidAny = true;
    let count = 0;
    stories.forEach(s => {
      // Judge a story again only when its text or the list has changed
      const key = rulesFor + noAds + noSmall + s.box.textContent.length + (s.url || '');
      const known = s.box.__feedJudged;
      if (known && known.key === key && !(noSmall && s.box.__feedSmall === undefined)) {
        if (known.ad) ads++; else if (known.hide) count++;
        setHidden(s.box, known.hide);
        return;
      }
      s.text = plain(s.box.textContent + ' ' + s.title);
      const ad = noAds && isAd(s);
      if (ad) ads++;
      const hide = ad || matches(s) || (noSmall && isSmall(s));
      if (hide && !ad) count++;
      s.box.__feedJudged = { key, ad, hide };
      setHidden(s.box, hide);
    });
    if (news && (rules.length || window.__feedHidAny)) {
      // A group of stories: hide it when its heading matches, or when nothing in it is left
      const groups = new Set();
      document.querySelectorAll('a[href*="/stories/"]').forEach(a => {
        let el = a.parentElement;
        while (el && el !== document.body && !el.querySelector(READ)) el = el.parentElement;
        if (!el || el === document.body || el.matches('main')) return;
        const heading = clean(a.textContent);
        el.__feedGroupHit = !!heading && matches({ text: plain(heading), host: null }) || (groups.has(el) && el.__feedGroupHit);
        groups.add(el);
      });
      groups.forEach(el => {
        const inside = stories.filter(s => el.contains(s.box));
        setHidden(el, !!el.__feedGroupHit || (inside.length > 0 && inside.every(s => s.box.hasAttribute('data-feed-hidden'))));
      });
    }
    return count;
  };

  // ---- buttons on each story --------------------------------------------------------------

  const ICONS = {
    share: 'M12 15V4M8 7.5 12 3.5l4 4M7 11H5.5v9h13v-9H17',
    hide: 'M4 4l16 16M9.5 6.2A9.6 9.6 0 0 1 12 5.9c4.6 0 7.9 3.4 9.2 6.1a13 13 0 0 1-2.6 3.5M6.2 7.8A13.6 13.6 0 0 0 2.8 12c1.3 2.7 4.6 6.1 9.2 6.1 1.4 0 2.7-.3 3.8-.8M10 10a2.9 2.9 0 0 0 4 4'
  };
  // Built piece by piece, since some Google pages refuse ready-made HTML
  const icon = (kind) => {
    const NS = 'http://www.w3.org/2000/svg';
    const svg = document.createElementNS(NS, 'svg');
    Object.entries({ viewBox: '0 0 24 24', width: '20', height: '20', 'aria-hidden': 'true' }).forEach(([k, v]) => svg.setAttribute(k, v));
    const path = document.createElementNS(NS, 'path');
    Object.entries({ fill: 'none', stroke: 'currentColor', 'stroke-width': '2', 'stroke-linecap': 'round', 'stroke-linejoin': 'round', d: ICONS[kind] }).forEach(([k, v]) => path.setAttribute(k, v));
    svg.appendChild(path);
    return svg;
  };
  const SIZE = 40;
  const bridge = (name, ...args) => { if (window.GlassBridge && window.GlassBridge[name]) window.GlassBridge[name](...args); };

  // The story's own three-dot menu: small, near the right edge
  const menuRect = (box, area) => {
    if (box.__feedPin && box.__feedPin.el.isConnected) return box.__feedPin.el.getBoundingClientRect();
    const small = Array.from(box.querySelectorAll('button, [role="button"], [aria-haspopup]'))
      .filter(el => !el.closest('.feed-tool')).map(el => el.getBoundingClientRect())
      .filter(r => r.width >= 8 && r.width <= 60 && r.height >= 8 && r.height <= 60 && r.right > area.right - 90);
    return small[small.length - 1] || null;
  };

  const button = (kind, label, press) => {
    const btn = document.createElement('button');
    btn.type = 'button';
    btn.className = 'feed-tool feed-' + kind;
    btn.setAttribute('aria-label', label);
    btn.appendChild(icon(kind));
    // Keep the press away from the story underneath, which would open
    const stop = e => e.stopPropagation();
    ['touchstart', 'touchend', 'pointerdown', 'pointerup', 'mousedown', 'mouseup', 'keydown'].forEach(t => btn.addEventListener(t, stop, { passive: true }));
    btn.addEventListener('click', e => { e.preventDefault(); e.stopPropagation(); press(btn.__story); });
    return btn;
  };

  const place = (btn, x, y) => {
    x = Math.round(x); y = Math.round(y);
    if (btn.__x === x && btn.__y === y) return;
    btn.__x = x; btn.__y = y;
    btn.style.left = x + 'px';
    btn.style.top = y + 'px';
  };

  const addButtons = (s) => {
    const area = s.box.getBoundingClientRect();
    if (area.height < 40) return null;
    // Rows that aren't stories, such as Google's own line at the end, get no buttons
    if (!s.url && !(s.title && s.box.__feedPin)) return null;
    const wanted = [];
    if (opts().share !== false && s.url) wanted.push('share');
    if (opts().hideButton !== false && (s.host || sourceOf(s))) wanted.push('hide');
    const have = s.box.__feedButtons = s.box.__feedButtons || {};
    Object.keys(ICONS).forEach(kind => {
      if (!wanted.includes(kind)) { if (have[kind]) { have[kind].remove(); delete have[kind]; } return; }
      if (!have[kind] || !have[kind].isConnected) {
        have[kind] = kind === 'share'
          ? button(kind, opts().shareLabel || 'Share story', x => bridge('share', x.title, x.url))
          : button(kind, opts().hideLabel || 'Hide this site', hideSite);
        if (window.getComputedStyle(s.box).position === 'static') s.box.style.setProperty('position', 'relative', 'important');
        s.box.appendChild(have[kind]);
      }
      have[kind].__story = s;
    });
    return { s, wanted, have, area };
  };

  const measure = ({ s, wanted, have }) => {
    const area = s.box.getBoundingClientRect();
    const menu = menuRect(s.box, area);
    const right = (menu ? menu.left : area.right - 8) - area.left;
    const L = window.__feedLearned;
    const usual = L && (L[isSmall(s) ? 'small' : 'big'] || L.big || L.small); // added stories have no menu to line up with
    const y = menu ? menu.top + menu.height / 2 - SIZE / 2 - area.top : (news ? 0 : area.height - SIZE / 2 - (usual ? usual.middle : 26));
    return () => wanted.forEach((kind, i) => place(have[kind], right - SIZE * (i + 1), y));
  };

  // Adds the publisher to the hidden list: its address, and its name for Google News
  const hideSite = (s) => {
    const list = opts().hidden = opts().hidden || [];
    const name = sourceOf(s);
    const entries = [];
    if (s.host) entries.push(s.host.replace(/^(www|m|amp)\./, ''));
    if (name) entries.push('site:' + name);
    const added = entries.filter(e => !list.some(x => plain(x) === plain(e)));
    if (!added.length) return;
    list.push(...added);
    added.forEach(e => bridge('setHidden', e, true));
    window.__feedToolsRun();
    showUndo(name || entries[0], () => {
      opts().hidden = list.filter(x => !added.includes(x));
      added.forEach(e => bridge('setHidden', e, false));
      window.__feedToolsRun();
    });
  };

  let undoTimer;
  const showUndo = (name, undo) => {
    let bar = document.getElementById('feed-undo');
    if (bar) bar.remove();
    bar = document.createElement('div');
    bar.id = 'feed-undo';
    bar.className = 'feed-tool';
    const text = document.createElement('span');
    text.textContent = (opts().hiddenLabel || 'Hidden: %s').replace('%s', name);
    const back = document.createElement('button');
    back.type = 'button';
    back.textContent = opts().undoLabel || 'Undo';
    back.addEventListener('click', e => { e.stopPropagation(); clearTimeout(undoTimer); bar.remove(); undo(); });
    bar.append(text, back);
    document.body.appendChild(bar);
    clearTimeout(undoTimer);
    undoTimer = setTimeout(() => bar.remove(), 8000);
  };

  // ---- pictures and spacing --------------------------------------------------------------

  const hidePictures = (s) => {
    if (!news && !s.box.__feedKey) return; // the page script measures the story first
    isSmall(s);
    s.box.querySelectorAll('img').forEach(img => {
      const r = img.getBoundingClientRect();
      if (r.width < 56 || r.height < 56) return; // the source's small logo stays
      let el = img;
      while (el.parentElement && el.parentElement !== s.box && Math.abs(el.parentElement.getBoundingClientRect().height - r.height) < 6 &&
        !clean(el.parentElement.textContent)) el = el.parentElement;
      el.style.setProperty('display', 'none', 'important');
    });
  };

  // ---- running ---------------------------------------------------------------------------

  const style = () => {
    let el = document.getElementById('feed-tools-style');
    if (!el) {
      el = document.createElement('style');
      el.id = 'feed-tools-style';
      document.head.appendChild(el);
    }
    const back = dark() ? '#000' : '#fff', ink = dark() ? '#bdc1c6' : '#5f6368';
    const css = `.feed-share,.feed-hide{position:absolute!important;z-index:3;width:${SIZE}px;height:${SIZE}px;padding:10px;margin:0;border:0;` +
      `border-radius:50%;background:${back};color:${ink};box-sizing:border-box;line-height:0;cursor:pointer}` +
      '.feed-share:active,.feed-hide:active{color:#8ab4f8}' +
      `#feed-undo{position:fixed!important;left:12px;right:12px;bottom:16px;z-index:9999;display:flex;align-items:center;justify-content:space-between;` +
      `padding:6px 8px 6px 16px;border-radius:12px;border:1px solid #5f6368;background:${dark() ? '#141414' : '#fff'};color:${dark() ? '#e8eaed' : '#202124'};font:14px Roboto,system-ui,sans-serif}` +
      `#feed-undo button{min-height:40px;padding:0 14px;border:0;background:none;color:${dark() ? '#8ab4f8' : '#1a73e8'};font:inherit;font-weight:600}`;
    if (el.textContent !== css) el.textContent = css;
  };

  let last = '';
  let shown = [];

  // Only stories near the screen; the others get theirs on the way. Reading all positions first
  // and writing after keeps scrolling smooth in a long feed.
  const decorate = (stories) => {
    const reach = window.innerHeight * 3;
    const near = stories.filter(s => {
      const r = s.box.getBoundingClientRect();
      return r.bottom > -reach && r.top < window.innerHeight + reach;
    });
    near.map(addButtons).filter(Boolean).map(measure).forEach(write => write());
    near.forEach(s => {
      if (opts().pictures === false) hidePictures(s);
      if (!news && opts().wide) s.box.style.setProperty('margin-bottom', '20px', 'important');
      s.box.__feedDecorated = true;
    });
  };
  const ahead = () => decorate(shown.filter(s => !s.box.__feedDecorated && s.box.isConnected));
  const run = () => {
    if (!document.body || !document.head) return;
    style();
    const stories = news ? newsStories() : discoverStories();
    const hidden = filter(stories);
    shown = stories.filter(s => !s.box.closest('[data-feed-hidden]'));
    decorate(shown);
    const shared = shown.filter(s => s.box.__feedButtons && s.box.__feedButtons.share).length;
    const counts = `stories=${stories.length} shared=${shared} hidden=${hidden} ads=${ads}`;
    if (stories.length && counts !== last) {
      last = counts;
      console.log('[GlassDiscover] ' + counts);
    }
  };

  window.__feedToolsRun = run;
  window.__feedToolsAhead = ahead;
  run();
  if (!window.__feedToolsObserver) {
    let timer;
    const soon = () => { clearTimeout(timer); timer = setTimeout(() => window.__feedToolsRun(), 120); };
    // While scrolling, keep adding buttons ahead of the reader instead of waiting for a stop
    let waiting = 0;
    const scrolling = () => {
      if (!waiting) waiting = setTimeout(() => { waiting = 0; window.__feedToolsAhead(); }, 180);
    };
    window.__feedToolsObserver = new MutationObserver(() => {
      // Unwanted stories go before they are ever drawn; the rest can wait a moment
      if ((opts().hidden || []).length || opts().hideAds !== false || opts().small === false) filter(news ? newsStories() : discoverStories());
      soon();
    });
    window.__feedToolsObserver.observe(document.body, { childList: true, subtree: true });
    document.addEventListener('load', soon, true);
    window.addEventListener('scroll', scrolling, { passive: true, capture: true });
    window.addEventListener('resize', soon, { passive: true });
  }
})();
