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
    const kids = Array.from(el.children).filter(k => k.id !== 'glass-discover-refresh' && !k.matches('.feed-tool, .same, script, style'));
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
  // Google puts a tiny stand-in where a picture will come, and sometimes the picture's address beside it
  const hasPicture = i => { const at = i.currentSrc || i.src; return /^https:/.test(at) || /^data:/.test(at) && at.length > 300 || i.complete && i.naturalWidth > 1; };
  const laterAddress = i => (Array.from(i.attributes).find(a => /^data-(.*[-_])?src$/.test(a.name) && /^https:/.test(a.value)) || {}).value || '';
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
    : { page: '#fff', card: '#f1f3f4', line: '#dadce0', ink: '#202124', soft: '#5f6368', accent: '#1a73e8', onAccent: '#fff' }, { box: '', corners: -1, font: '', tone: '', shape: '', extra: [] }, window.__feedLook);

  // ---- the shape of the feed on the app's own pages. black_theme.js does the same on Google's ----------
  const see = (hex, a) => `rgba(${[1, 3, 5].map(i => parseInt(hex.slice(i, i + 2), 16)).join(',')},${a})`;
  // The app only ever puts a picture's address in here, and it can't end the text it stands in
  const cssUrl = from => { try { const u = new URL(from); return u.protocol === 'https:' ? `url("${u.href.replace(/["\\\n]/g, encodeURIComponent)}")` : ''; } catch (_) { return ''; } };
  const shapeCss = (c) => {
    const usual = { cards: 16, outlined: 16, bubbles: 28, glass: 22, big: 20 }[c.shape];
    const r = (c.corners < 0 ? usual : c.corners) + 'px', own = `border:0;border-radius:${r};margin:0 8px 10px;overflow:hidden`;
    const poster = `.card.poster{border:0;border-radius:${r};margin:0 8px 10px;padding:0;overflow:hidden;background:#111;color:#fff}
      .card.poster .pic{aspect-ratio:10/9;border-radius:0;margin:0;background:#222}
      .card.poster h3{position:absolute;left:0;right:0;bottom:0;padding:52px 16px 50px;color:#fff;font-size:21px;line-height:1.28;font-weight:600;background:linear-gradient(rgba(0,0,0,0),rgba(0,0,0,.72) 52px);display:block}
      .card.poster h3 span{display:-webkit-box;-webkit-box-orient:vertical;-webkit-line-clamp:4;overflow:hidden}
      .card.poster .meta{position:absolute;left:0;right:0;bottom:0;padding-bottom:12px;color:#ddd}
      .card.poster .feed-tool{color:#fff!important;background:none!important}`;
    switch (c.shape) {
      case 'cards': return `.card{background:${c.card};${own}}`;
      case 'outlined': return `.card{${own};border:1px solid ${c.line}}`;
      case 'bubbles': return `.card{background:${c.extra[0]};${own}}.card:nth-child(3n+2){background:${c.extra[1]}}.card:nth-child(3n){background:${c.extra[2]}}
        .card:not(.little) .pic{margin:8px 8px 0;border-radius:${c.corners < 0 ? 20 : c.corners}px}.card.little .pic{border-radius:${c.corners < 0 ? 20 : c.corners}px}.card h3{font-weight:600}
        .box,#mine-day{border-radius:${r}}`;
      case 'glass': {
        const pane = see('#ffffff', c.pane), edge = `inset 0 0 0 1px ${see(c.dark ? '#ffffff' : '#000000', c.dark ? 0.12 : 0.08)},inset 0 1px 0 ${see('#ffffff', c.dark ? 0.16 : 0.7)}`;
        const light = (at, i, part) => `radial-gradient(circle 78vw at ${at},${see(c.extra[i], +(c.glow * part).toFixed(3))},${see(c.extra[i], 0)} 100%)`;
        return `html body{background:transparent}html::before{content:'';position:fixed;z-index:-1;inset:0;pointer-events:none;background:${light('12% 34%', 0, 1)},${light('96% 60%', 1, 1)},${light('28% 96%', 2, 0.8)},${light('78% -4%', 2, 0.9)}}
          .card{${own};background:${pane};box-shadow:${edge};isolation:isolate}
          .card::before{content:'';position:absolute;z-index:-1;inset:-24px;clip-path:inset(24px round ${r});pointer-events:none;background:var(--pic,none) center/cover no-repeat;opacity:${c.shine};filter:blur(22px) ${c.dark ? 'saturate(1.7) brightness(.7)' : 'saturate(1.5) contrast(.6) brightness(1.25)'}}
          .card:not(.little) .pic{border-radius:0}.box,#mine-day{background:${pane};box-shadow:${edge};border-radius:${r}}`;
      }
      case 'big': return `.card{background:${c.card};${own}}${poster}`;
      case 'tight': return `.card{padding:0 0 10px;margin:0}.card h3{padding:9px 12px 0 16px;font-size:16px;line-height:1.3}.card.little .pic,.card a>img{flex:0 0 76px;width:76px;height:76px;margin:10px 16px 0 0}.card .meta{padding-top:4px;padding-bottom:4px}.card .cap{display:none}`;
      default: return '';
    }
  };
  // Between what is new and what was there before. The same on every tab and in every style
  const caughtLine = (c, words, under) => {
    const box = document.createElement('div'), row = document.createElement('div'), text = document.createElement('span'), NS = 'http://www.w3.org/2000/svg', svg = document.createElementNS(NS, 'svg'), path = document.createElementNS(NS, 'path');
    box.className = 'feed-tool feed-caught';
    box.setAttribute('role', 'separator');
    box.setAttribute('aria-label', words + '. ' + under);
    box.style.cssText = `margin:6px 16px 16px;padding:0;text-align:center;color:${c.soft};font:13px/1.4 ${c.font || 'Roboto,system-ui,sans-serif'}`;
    row.style.cssText = 'display:flex;align-items:center;gap:10px;min-height:32px';
    const rule = () => { const r = document.createElement('i'); r.style.cssText = `flex:1;height:1px;background:${c.line}`; return r; };
    Object.entries({ viewBox: '0 0 24 24', width: '18', height: '18', 'aria-hidden': 'true' }).forEach(([k, v]) => svg.setAttribute(k, v));
    Object.entries({ fill: 'none', stroke: c.accent, 'stroke-width': '2.4', 'stroke-linecap': 'round', 'stroke-linejoin': 'round', d: 'M5 12.5l4.5 4.5L19 7.5' }).forEach(([k, v]) => path.setAttribute(k, v));
    svg.style.cssText = 'flex:0 0 auto;margin-right:-4px';
    svg.append(path);
    text.textContent = words;
    text.style.cssText = `color:${c.ink};font-weight:600;font-size:14px`;
    row.append(rule(), svg, text, rule());
    const more = document.createElement('div');
    more.textContent = under;
    box.append(row, more);
    return box;
  };
  window.__feedShared = { hasPicture, laterAddress, colors, shapeCss, cssUrl, googleHost, articleUrl, storiesIn, findList, storyKey, styleKey, linkIn, clean, caughtLine };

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

  // Return to top, for the button that the app draws. A long way is cut short, so that it never takes long
  let lastBox = null;
  window.__feedGoTop = smooth => {
    [document.scrollingElement || document.documentElement, lastBox].forEach(box => {
      if (!box || !box.isConnected || box.scrollTop <= 0) return;
      const near = window.innerHeight * 2;
      if (!smooth || !box.scrollTo) { box.scrollTop = 0; return; }
      if (box.scrollTop > near) box.scrollTop = near;
      box.scrollTo({ top: 0, behavior: 'smooth' });
    });
  };

  let told = '';
  document.addEventListener('scroll', e => {
    const el = e.target;
    if (!el || el === document || !el.clientHeight || el.clientHeight < window.innerHeight * 0.5) return;
    if (el.querySelector('article') || window.__feedList && el.contains(window.__feedList)) {
      lastBox = el;
      // feed_bar.js tells the app itself, where it runs
      if (!window.__feedBar && window.GlassBridge && window.GlassBridge.boxScrolledTo) window.GlassBridge.boxScrolledTo(Math.round(el.scrollTop * (window.devicePixelRatio || 1)));
    }
    const above = el.scrollTop > 0, below = el.scrollTop + el.clientHeight < el.scrollHeight - 2;
    if (told === `${above}${below}`) return;
    told = `${above}${below}`;
    if (window.GlassBridge && window.GlassBridge.setScrolledInside) window.GlassBridge.setScrolledInside(above, below);
  }, { passive: true, capture: true });
})();
