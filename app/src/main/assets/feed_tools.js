// Works on both tabs: a share button on each story, hiding stories by word or site, and picture
// and spacing options. Everything happens on the phone; the page is only read and restyled.
(() => {
  const news = location.hostname === 'news.google.com';
  const opts = () => window.__feedOptions || {};
  const dark = () => !!window.__feedBlack;
  const { googleHost, storiesIn, linkIn, clean } = window.__feedShared;

  // ---- finding stories -------------------------------------------------------------------


  // ---- the headline ----------------------------------------------------------------------

  // How old a story is, alone or at the end of a line with the publisher's name before it
  const SINCE = '(?:\\d+\\s*(?:m|h|d|w|mo|y|mins?|minutes?|hrs?|hours?|days?|weeks?|months?|分|時間|日|週間|か月|ヶ月)\\s*(?:ago|前)?|yesterday|just now|昨日)';
  const ONLY_AGE = new RegExp('^[·•|\\s]*' + SINCE + '?[·•|\\s]*$', 'i'), AGE_AT_END = new RegExp('\\s*[·•]\\s*' + SINCE + '$', 'i');
  const INLINE = /^(B|I|EM|STRONG|MARK|CITE|SMALL|SUB|SUP|U|S|Q|ABBR|CODE|WBR|BR|BDI|FONT)$/;
  // The pieces of text in there, each from the smallest box that holds all of it. Words that are only set in bold
  // belong to the piece around them
  const piecesOf = el => {
    const out = [];
    let run = '';
    const end = () => { const t = clean(run); if (t) out.push(t); run = ''; };
    const go = e => e.childNodes.forEach(n => {
      if (n.nodeType === 3) { run += n.nodeValue; return; }
      if (n.nodeType !== 1 || /^(SVG|STYLE|SCRIPT|BUTTON|IMG)$/i.test(n.nodeName) || n.matches('.feed-tool, [role="button"], [role="tooltip"]')) return;
      if (INLINE.test(n.tagName)) { if (n.tagName === 'BR') run += ' '; go(n); return; }
      end(); go(n); end();
    });
    go(el);
    end();
    return out;
  };
  // "… and MoreDeadline · 8h": the publisher and the age go from the end, when they came glued to it
  const unglue = (text, host) => {
    if (!AGE_AT_END.test(text)) return text;
    const rest = text.replace(AGE_AT_END, ''), flat = t => t.toLowerCase().normalize('NFKC').replace(/[^\p{L}\p{N}]/gu, '');
    const names = (host || '').replace(/^(www|m|amp)\./, '').split('.').slice(0, -1).filter(x => x.length > 2);
    for (let i = 1; i < rest.length; i++) if (names.includes(flat(rest.slice(i))) && /[\p{L}\p{N}]/u.test(rest[i])) return clean(rest.slice(0, i).replace(/\s+[-–|·•]\s*$/, ''));
    return rest;
  };
  // Google gives most headlines a place of their own. Where it doesn't, the link around the whole story is all there
  // is, and the publisher and the age are in it too
  const headline = (el, host) => {
    if (!el) return '';
    const all = piecesOf(el), worth = all.filter(t => !ONLY_AGE.test(t));
    if (all.length < 2) return unglue(all[0] || clean(el.getAttribute('aria-label')), host);
    // One headline that is cut into several boxes has no age in it
    if (el.tagName !== 'A' && !all.some(t => ONLY_AGE.test(t) || AGE_AT_END.test(t))) return clean(el.textContent);
    return unglue(worth.filter(t => !AGE_AT_END.test(t) || t.length > 60).sort((a, b) => b.length - a.length)[0] || worth[0] || '', host);
  };

  const discoverStories = () => {
    const list = window.__feedList;
    if (!list || !list.isConnected) return [];
    return storiesIn(list).map(box => {
      const found = linkIn(box);
      const url = found && found.url, link = found && found.a;
      const head = box.querySelector('[role="heading"], h1, h2, h3, h4');
      const host = url && url.hostname;
      const title = headline(head, host) || headline(link, host);
      return { box, url: url && url.href, host: url && url.hostname, title, named: !!box.__named };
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
    // My feed knows whose story it is, also when the headline has the same name in it
    if (s.box.__s && s.box.__s.s) return s.source = clean(s.box.__s.s);
    s.source = '';
    sourceSpot(s);
    return s.source;
  };
  // The box with that name in it, which also says the name
  const sourceSpot = (s, loose) => {
    for (const el of s.box.querySelectorAll('*')) {
      if (el.closest('.feed-tool, button, [role="button"], [role="tooltip"], [role="heading"], h1, h2, h3, h4, time, svg, style, script')) continue;
      const t = clean(Array.from(el.childNodes).filter(n => n.nodeType === 3).map(n => n.nodeValue).join(' '));
      if (t.length < 2 || t.length > 60 || AGE.test(t) || t === s.title || !loose && s.title.includes(t)) continue;
      if (!loose && !s.source) s.source = t.replace(/\s*[·•].*$/, '');
      return el;
    }
    return null;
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

  const later = window.location.hostname === 'my-feed.invalid' && /^\/later/.test(location.pathname);

  // ---- hiding ----------------------------------------------------------------------------

  const plain = t => clean(t).normalize('NFKC').toLowerCase();
  const noSpaces = /[\u3040-\u30ff\u3400-\u9fff\uac00-\ud7af]/; // Japanese, Chinese, Korean
  let ads = 0;
  let rulesFor = null, rules = [];
  // Google News gives no address, so there a site has to be known by its name: "Fox News" for foxnews.com. The same as in Hidden.kt
  const squash = t => plain(t).replace(/[^\p{L}\p{N}]/gu, '');
  const mainOf = site => { const p = site.split('.'); return p.length === 2 || p.length === 3 && /^(co|com|org|net|ne|or|ac|gov|go)$/.test(p[1]) ? squash(p[0]) : null; };
  const noAddress = s => !s.host || s.host === 'news.google.com';
  // A source that takes a break is left out like a hidden one, until its time is over. The page can stay open that long,
  // so it looks at the clock itself, and wakes up when the first one ends
  const breaksNow = () => {
    const now = Date.now(), all = (opts().breaks || []).filter(b => b.u > now);
    clearTimeout(window.__feedBreakOver);
    if (all.length) window.__feedBreakOver = setTimeout(() => window.__feedToolsRun(), Math.min(2 ** 31 - 1, Math.min(...all.map(b => b.u)) - now + 50));
    return all.map(b => b.e);
  };
  const readRules = () => {
    const all = [...(opts().hidden || []), ...breaksNow()], key = JSON.stringify(all);
    if (key === rulesFor) return;
    rulesFor = key;
    rules = all.map(entry => {
      const text = plain(entry), of = sourceRule(text);
      if (of) return of;
      if (noSpaces.test(text)) return s => s.text.includes(text);
      // Whole words only, so that "cat" doesn't hide "education"
      const word = new RegExp('(^|[^\\p{L}\\p{N}])' + text.replace(/[.*+?^${}()|[\]\\]/g, '\\$&') + '($|[^\\p{L}\\p{N}])', 'u');
      return s => word.test(s.text);
    });
  };
  // An address, or "site:" and a name. Null for a word
  const sourceRule = text => {
    if (text.startsWith('site:')) {
      const name = text.slice(5).trim();
      return s => !!name && !!s.box && plain(sourceOf(s)) === name;
    }
    const site = text.replace(/^https?:\/\//, '').replace(/[/?:].*$/, '').replace(/^(www|m|amp)\.(?=.+\.)/, '');
    if (!/\s/.test(text) && /^[^.]+(\.[^.]+)*\.[a-z]{2,}$/.test(site)) {
      const full = squash(site), main = mainOf(site);
      return s => {
        if (!noAddress(s)) return s.host === site || s.host.endsWith('.' + site);
        if (!s.box) return false;
        const name = squash(sourceOf(s) || '');
        return !!name && (name === full || name === main);
      };
    }
    return null;
  };
  // How the stories of one website open, when it has a choice of its own: 0 a small browser window, 1 the reading view, 2 the full browser
  let waysFor = null, ways = [];
  const wayOf = s => {
    if (waysFor !== opts().ways) {
      waysFor = opts().ways;
      ways = (waysFor || []).map(x => ({ r: sourceRule(plain(x.e)), w: x.w, n: /^site:/i.test(x.e) ? 0 : x.e.length })).filter(x => x.r).sort((a, b) => b.n - a.n);
    }
    const one = ways.find(x => x.r(s));
    return one ? one.w : null;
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

  // ---- for subscribers --------------------------------------------------------------------

  // What sites said about their stories, as numbers, and the sites where nearly everything is for subscribers
  let paidFor = null, paidSet = new Set(), freeSet = new Set();
  const isPaid = s => {
    const now = opts().paid;
    if (!now || !s.url) return false;
    if (paidFor !== now) { paidFor = now; paidSet = new Set(now.n); freeSet = new Set(now.f); }
    const n = numberOf(s);
    if (paidSet.has(n)) return true;
    const host = s.host || '';
    return !freeSet.has(n) && (now.h || []).some(h => host === h || host.endsWith('.' + h));
  };
  // Nothing goes away under the reader: one that turns out to be for subscribers only gets its lock on this page
  const sinceOpen = window.__feedPaidSince = window.__feedPaidSince || new Set();
  const hidesPaid = s => !!opts().paid && opts().paid.hide === true && !later && isPaid(s) && !sinceOpen.has(numberOf(s));
  window.__feedPaid = now => {
    const had = new Set((opts().paid || {}).n || []);
    now.n.forEach(n => { if (!had.has(n)) sinceOpen.add(n); });
    opts().paid = { ...now, hide: !!(opts().paid && opts().paid.hide) };
    window.__feedToolsRun();
  };
  // A small lock in front of the publisher's name, in the same line and as high as its letters, whatever the feed looks like
  const lock = (s, on) => {
    let it = s.box.querySelector('.feed-lock');
    if (it && !on) return it.remove();
    if (it || !on) return;
    const name = s.box.hasAttribute('data-same') ? s.box.querySelector('.soft') : sourceSpot(s) || sourceSpot(s, true);
    if (!name) return;
    it = icon('lock');
    it.setAttribute('class', 'feed-tool feed-lock');
    it.setAttribute('width', '13'); it.setAttribute('height', '13');
    it.removeAttribute('aria-hidden');
    it.setAttribute('role', 'img');
    it.setAttribute('aria-label', opts().paidLabel || 'For subscribers');
    name.insertBefore(it, Array.from(name.childNodes).find(n => n.nodeType === 3 && clean(n.nodeValue)) || name.firstChild);
  };

  // Single stories that the person swiped away, known by their number too
  const gone = window.__feedGone = window.__feedGone || new Set();
  (opts().goneKeys || []).forEach(n => gone.add(n));
  const isGone = s => gone.size > 0 && !!s.url && !later && gone.has(numberOf(s));

  // For My feed, which has to know this before it puts stories together in one card
  window.__feedHides = x => {
    readRules();
    let u;
    try { u = new URL(x.u); } catch (_) { return false; }
    tell(x.s || '', x.p ? '' : u.hostname);
    const s = { box: {}, url: u.href, host: u.hostname, title: x.t, named: !!x.p, source: x.s || '', text: plain(x.t + ' ' + (x.s || '')) };
    return matches(s) || isGone(s) || hidesPaid(s);
  };

  // ---- opened stories --------------------------------------------------------------------

  // Known by a number made from the address, so the phone keeps no list of what was read
  const numberOf = s => {
    if (s.box.__feedNumber === undefined || s.box.__feedNumber.url !== s.url) {
      s.box.__feedNumber = { url: s.url, n: window.__feedShared.styleKey(/youtube\.com\/watch/.test(s.url) ? s.url : window.__feedShared.storyKey(s.url)) };
    }
    return s.box.__feedNumber.n;
  };
  const seen = window.__feedSeen = window.__feedSeen || new Set();
  (opts().seenKeys || []).forEach(n => seen.add(n));
  // Only what was opened before this page came is hidden: nothing disappears under the reader
  const before = window.__feedSeenBefore = window.__feedSeenBefore || new Set(seen);
  const hideSeen = () => opts().seen === 'hide' && !(window.location.hostname === 'my-feed.invalid' && /^\/later/.test(location.pathname)) && before.size > 0;
  const wasSeen = s => !!s.url && before.has(numberOf(s));
  const dim = (s) => {
    const on = !!opts().seen && !!s.url && seen.has(numberOf(s));
    if (on !== s.box.hasAttribute('data-feed-read')) s.box.toggleAttribute('data-feed-read', on);
  };

  window.__feedDimSame = box => box.querySelectorAll('[data-same]').forEach(a => { dim({ box: a, url: a.href }); lock({ box: a }, isPaid({ box: a, url: a.href, host: a.hostname })); });

  const filter = (stories) => {
    readRules();
    const noAds = opts().hideAds !== false;
    ads = 0;
    const noSmall = opts().small === false;
    const noSeen = hideSeen();
    if (!rules.length && !noAds && !noSmall && !noSeen && (later || !gone.size) && !(opts().paid && opts().paid.hide)) {
      if (window.__feedHidAny) stories.forEach(s => setHidden(s.box, false));
      return 0;
    }
    window.__feedHidAny = true;
    let count = 0;
    stories.forEach(s => {
      // Judge a story again only when its text or the list has changed
      const key = rulesFor + noAds + noSmall + noSeen + s.box.textContent.length + (s.box.__also || '').length + (s.url || '') + isGone(s) + hidesPaid(s);
      const known = s.box.__feedJudged;
      if (known && known.key === key && !(noSmall && s.box.__feedSmall === undefined)) {
        if (known.ad) ads++; else if (known.hide) count++;
        setHidden(s.box, known.hide);
        return;
      }
      s.text = plain(s.box.textContent + ' ' + s.title + ' ' + (s.box.__also || ''));
      const ad = noAds && isAd(s);
      if (ad) ads++;
      const hide = ad || isGone(s) || matches(s) || (noSmall && isSmall(s)) || (noSeen && wasSeen(s)) || hidesPaid(s);
      if (hide && !ad) count++;
      s.box.__feedJudged = { key, ad, hide };
      setHidden(s.box, hide);
    });
    if (news && (rules.length || noSeen || gone.size || window.__feedHidAny)) {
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

  // ---- who is in the feed ----------------------------------------------------------------

  // For the list on the settings' page Blocked sources. Each is told once per page, and it never leaves the phone
  const known = window.__feedSources = window.__feedSources || new Set();
  let untold = [], telling = 0;
  const tell = (name, host) => {
    if (later || known.size > 400 || !(window.GlassBridge && window.GlassBridge.sourcesSeen)) return;
    host = (host || '').replace(/^(www|m|amp)\./, '');
    if (/(^|\.)google\.[a-z.]+$/.test(host)) host = '';
    if (/(^|\.)(youtube\.com|youtu\.be)$/.test(host)) host = 'youtube.com';
    const key = name + '\n' + host;
    if ((!name && !host) || known.has(key)) return;
    known.add(key);
    untold.push([name, host]);
    if (!telling) telling = setTimeout(() => { telling = 0; bridge('sourcesSeen', JSON.stringify(untold)); untold = []; }, 800);
  };
  // On My feed, the other sites on a card with several come by way of __feedHides
  const tellAll = stories => stories.forEach(s => {
    if (s.box.__feedTold || !(s.host || s.title)) return;
    const name = sourceOf(s) || '';
    if (!name && !s.host) return;
    s.box.__feedTold = true;
    tell(name, s.named ? '' : s.host);
  });

  // ---- Learn my interests -----------------------------------------------------------------

  // Only while it's on: the headlines of Discover's own stories, each once. What came from My feed isn't told, or a
  // topic would keep itself alive
  const learnt = window.__feedLearnt = window.__feedLearnt || new Set();
  let toLearn = [], learning = 0;
  const teach = stories => {
    if (!opts().learn || news || later || window.location.hostname === 'my-feed.invalid' || learnt.size > 800) return;
    if (!(window.GlassBridge && window.GlassBridge.headlinesSeen)) return;
    stories.forEach(s => {
      if (s.box.__feedLearnt || !s.title || !s.url || s.box.closest('.feed-fill') || s.box.hasAttribute('data-feed-hidden')) return;
      s.box.__feedLearnt = true;
      if (learnt.has(s.title)) return;
      learnt.add(s.title);
      toLearn.push(s.title);
    });
    if (toLearn.length && !learning) learning = setTimeout(() => { learning = 0; bridge('headlinesSeen', JSON.stringify(toLearn)); toLearn = []; }, 1200);
  };
  const teachOpened = s => { if (opts().learn && s.title) bridge('learnFrom', s.title); };

  // ---- buttons on each story --------------------------------------------------------------

  const BOOKMARK = 'M7 4h10v16l-5-4-5 4z';
  const ICONS = {
    save: BOOKMARK,
    lock: 'M6 11h12v9H6zM8.5 11V7.8a3.5 3.5 0 0 1 7 0V11',
    queue: 'M4 7h15M4 12h7M4 17h7M15 12.2v7.6l5.6-3.8z',
    folder: 'M3.5 6.5h6l2 2.5h9v10h-17z',
    dots: 'M12 5.6v.01M12 12v.01M12 18.4v.01',
    full: 'M14 4h6v6M20 4l-8.5 8.5M18 14v6H4V6h6',
    page: 'M6 3.5h12v17H6zM9 8h6M9 12h6M9 16h4',
    pause: 'M12 3.5a8.5 8.5 0 1 0 0 17a8.5 8.5 0 0 0 0-17zM12 7.5V12l3 2',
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

  // ---- read later -------------------------------------------------------------------------

  let savedFor = null, saved = new Set();
  const isSaved = s => {
    if (savedFor !== opts().later) { savedFor = opts().later; saved = new Set(savedFor || []); }
    return !!s.url && saved.has(s.url);
  };
  const pictureOf = s => {
    for (const img of s.box.querySelectorAll('img')) {
      const r = img.getBoundingClientRect(), from = img.currentSrc || img.src || '';
      if ((r.width >= 56 || img.naturalWidth >= 200) && /^https:/.test(from)) return from;
    }
    return '';
  };
  const setSaved = (s, on) => {
    isSaved(s); // brings the set up to date first
    if (on) saved.add(s.url); else saved.delete(s.url);
    opts().later = savedFor = Array.from(saved);
    bridge('saveLater', s.title, s.url, sourceOf(s) || '', s.picture || '', on);
    if (later) { setHidden(s.box, !on); if (window.__later) window.__later.changed(on ? 1 : -1); }
    window.__feedToolsRun();
  };
  const toggleSaved = (s) => {
    const on = !isSaved(s);
    // Kept for an undo, which would otherwise lose the picture of a hidden story
    s.picture = pictureOf(s);
    setSaved(s, on);
    showUndo(on ? opts().savedLabel || 'Saved to Read later' : opts().removedLabel || 'Removed from Read later', () => setSaved(s, !on), true, on && canPlay(s) && !isQueued(s) ? [['Play next', () => { if (!isQueued(s)) toggleQueued(s); }]] : null);
  };
  window.__feedSaved = list => { opts().later = list; window.__feedToolsRun(); };

  // ---- in line for My radio, or for the player at the top of the feed -----------------------

  // Its own pages have room for one button more. On Google's it's only there if the person wants it
  const ownPage = window.location.hostname === 'my-feed.invalid' && !/^\/kept/.test(location.pathname);
  const isTube = s => /^https?:\/\/((www\.|m\.)?youtube\.com|youtu\.be)\//.test(s.url);
  const isVideo = s => /^https?:\/\/((www\.|m\.)?youtube\.com\/(watch\?|shorts\/|live\/)|youtu\.be\/)/.test(s.url);
  const canPlay = s => !!s.url && !!(window.GlassBridge && window.GlassBridge.playNext) && !!opts().queue && (!isTube(s) || opts().queueVideos === true && isVideo(s));
  let queuedFor = null, queued = new Set();
  const isQueued = s => {
    if (queuedFor !== opts().queued) { queuedFor = opts().queued; queued = new Set(queuedFor || []); }
    return !!s.url && queued.has(s.url);
  };
  const setQueued = (s, on) => {
    isQueued(s);
    if (on) queued.add(s.url); else queued.delete(s.url);
    opts().queued = queuedFor = Array.from(queued);
    bridge('playNext', s.title, s.url, sourceOf(s) || '', s.picture || pictureOf(s), on);
    window.__feedToolsRun();
  };
  const toggleQueued = (s) => {
    const on = !isQueued(s);
    setQueued(s, on);
    showUndo(isTube(s) ? (on ? 'Up next in your videos' : 'Taken off your videos') : on ? 'Up next on My radio' : 'Taken off My radio', () => setQueued(s, !on), true, on ? [['See list', () => bridge('upNext')]] : null);
  };
  window.__feedQueued = list => { opts().queued = list; window.__feedToolsRun(); };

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

  // Google's three-dot menu only works on its own stories, and some of them come without one. Those get ours, in the
  // same place
  const discover = !news && !later && !ownPage;
  const needsDots = (s, area) => discover && !!s.url && (s.box.__feedAdded || !!s.box.__feedKey || s.box.__feedLooked > 0) && !s.box.__feedPin && !menuRect(s.box, area);

  const addButtons = (s) => {
    const area = s.box.getBoundingClientRect();
    if (area.height < 40) return null;
    // Rows that aren't stories, such as Google's own line at the end, get no buttons
    if (!s.url && !(s.title && s.box.__feedPin)) return null;
    const wanted = [];
    if (needsDots(s, area)) wanted.push('dots');
    if (opts().share !== false && s.url) wanted.push('share');
    if (opts().hideButton !== false && (s.host || sourceOf(s))) wanted.push('hide');
    if (opts().save && s.url) wanted.push('save');
    if (canPlay(s) && (opts().queue === 'all' || ownPage)) wanted.push('queue');
    if (later && opts().folders && s.url && window.__later && window.__later.pick) wanted.push('folder');
    const have = s.box.__feedButtons = s.box.__feedButtons || {};
    ['dots', 'share', 'hide', 'save', 'queue', 'folder'].forEach(kind => {
      if (!wanted.includes(kind)) { if (have[kind]) { have[kind].remove(); delete have[kind]; } return; }
      if (!have[kind] || !have[kind].isConnected) {
        have[kind] = kind === 'dots'
          ? button(kind, 'More', moreMenu)
          : kind === 'share'
          ? button(kind, opts().shareLabel || 'Share story', x => bridge('share', x.title, x.url))
          : kind === 'save' ? button(kind, opts().saveLabel || 'Save to Read later', toggleSaved)
          : kind === 'queue' ? button(kind, 'Play next on My radio', toggleQueued)
          : kind === 'folder' ? button(kind, 'Move to a folder', x => window.__later.pick(x.url))
          : button(kind, opts().hideLabel || 'Hide this site', hideSite);
        if (window.getComputedStyle(s.box).position === 'static') s.box.style.setProperty('position', 'relative', 'important');
        s.box.appendChild(have[kind]);
      }
      have[kind].__story = s;
      if (kind === 'save') {
        const on = isSaved(s);
        if (have.save.__on !== on) {
          have.save.__on = on;
          have.save.setAttribute('aria-pressed', on);
          have.save.querySelector('path').setAttribute('fill', on ? 'currentColor' : 'none');
        }
      }
      if (kind === 'folder') have.folder.setAttribute('aria-pressed', !!window.__later.folderOf(s.url));
      if (kind === 'queue') {
        have.queue.setAttribute('aria-pressed', isQueued(s));
        const says = isTube(s) ? 'Play this video next' : 'Play next on My radio';
        if (have.queue.getAttribute('aria-label') !== says) have.queue.setAttribute('aria-label', says);
      }
    });
    return { s, wanted, have, area };
  };

  const measure = ({ s, wanted, have }) => {
    const area = s.box.getBoundingClientRect();
    const menu = menuRect(s.box, area);
    const L = window.__feedLearned;
    const usual = L && (L[isSmall(s) ? 'small' : 'big'] || L.big || L.small); // added stories have no menu to line up with
    // One line down the whole feed: every menu has its middle there, Google's and ours, and the buttons stand beside it
    const right = discover ? area.width - (L && L.center || 24) - SIZE / 2 : menu ? menu.left - area.left : area.width - 8;
    const same = s.box.querySelector('.same'), under = same ? same.offsetHeight : 0; // the list in a card of several sites
    // On the app's own pages each story has a line with its site and its age, and the buttons stand exactly in that line
    const line = ownPage && !menu ? s.box.querySelector('.meta') : null, room = line && window.getComputedStyle(line), at = line && line.getBoundingClientRect();
    const y = line && at.height ? (at.top + (parseFloat(room.paddingTop) || 0) + at.bottom - (parseFloat(room.paddingBottom) || 0)) / 2 - SIZE / 2 - area.top - (s.box.clientTop || 0) : menu ? menu.top + menu.height / 2 - SIZE / 2 - area.top : (news ? 0 : area.height - under - SIZE / 2 - (usual ? usual.middle : 26));
    // Each has a place of its own, which stays free when a story can't have that button
    const rows = [opts().share !== false && 'share', opts().hideButton !== false && 'hide', opts().save && 'save', (opts().queue === 'all' || opts().queue && ownPage) && 'queue', 'folder'].filter(Boolean);
    return () => wanted.forEach(kind => place(have[kind], right - SIZE * (rows.indexOf(kind) + 1), y));
  };

  const setGone = (story, on) => {
    // A card with several sites is one story, so it goes as a whole
    const all = story.box.__stack ? story.box.__stack.map(x => numberOf({ box: {}, url: new URL(x.u).href })) : [numberOf(story)];
    all.forEach(n => { if (on) gone.add(n); else gone.delete(n); bridge('hideStory', n, on); });
    window.__feedToolsRun();
  };

  // Not for good, only for some days: takes back the hiding that was just done
  const DAY = 864e5, daysWords = n => n === 1 ? 'a day' : n === 7 ? 'a week' : n + ' days';
  const takeBreak = (s, entries, added, days) => {
    const back = days => {
      opts().breaks = (opts().breaks || []).filter(b => !entries.includes(b.e)).concat(days ? entries.map(e => ({ e, u: Date.now() + days * DAY })) : []);
      bridge('takeBreak', sourceOf(s) || '', (s.host || '').replace(/^(www|m|amp)\./, ''), days);
      window.__feedToolsRun();
    };
    opts().hidden = (opts().hidden || []).filter(x => !added.includes(x));
    added.forEach(e => bridge('setHidden', e, false));
    back(days);
    showUndo(`${sourceOf(s) || entries[0]}: back in ${daysWords(days)}`, () => back(0), true);
  };

  // The publisher as the hidden list has it: its address, and its name for Google News
  const entriesOf = (s) => {
    const name = sourceOf(s), entries = [];
    // YouTube is one address for every channel, so there only the channel's name counts
    // So are Bluesky, Mastodon, and GitHub for everybody there
    if (s.host && !(name && s.named) && !(name && /(^|\.)(youtube\.com|youtu\.be)$/.test(s.host))) entries.push(s.host.replace(/^(www|m|amp)\./, ''));
    if (name) entries.push('site:' + name);
    return entries;
  };
  const hideSite = (s) => {
    const list = opts().hidden = opts().hidden || [];
    const name = sourceOf(s), entries = entriesOf(s);
    const added = entries.filter(e => !list.some(x => plain(x) === plain(e)));
    if (!added.length) return;
    list.push(...added);
    added.forEach(e => bridge('setHidden', e, true));
    window.__feedToolsRun();
    showUndo(name || entries[0], () => {
      opts().hidden = list.filter(x => !added.includes(x));
      added.forEach(e => bridge('setHidden', e, false));
      window.__feedToolsRun();
    }, false, window.GlassBridge && window.GlassBridge.takeBreak ? (opts().breakDays || []).map(n => [n === 7 ? '1 week' : n === 1 ? '1 day' : n + ' days', () => takeBreak(s, entries, added, n), `Hide it only for ${daysWords(n)}`]) : null);
  };

  let undoTimer;
  const showUndo = (name, undo, whole, more) => {
    let bar = document.getElementById('feed-undo');
    if (bar) bar.remove();
    bar = document.createElement('div');
    bar.id = 'feed-undo';
    bar.className = 'feed-tool';
    const text = document.createElement('span');
    text.textContent = whole ? name : (opts().hiddenLabel || 'Hidden: %s').replace('%s', name);
    const back = document.createElement('button');
    back.type = 'button';
    back.textContent = opts().undoLabel || 'Undo';
    back.addEventListener('click', e => { e.stopPropagation(); clearTimeout(undoTimer); bar.remove(); undo(); });
    bar.append(text);
    (more || []).forEach(([word, act, says]) => {
      const other = document.createElement('button');
      other.type = 'button';
      other.textContent = word;
      if (says) other.setAttribute('aria-label', says);
      other.addEventListener('click', e => { e.stopPropagation(); clearTimeout(undoTimer); bar.remove(); act(); });
      bar.append(other);
    });
    bar.append(back);
    document.body.appendChild(bar);
    clearTimeout(undoTimer);
    undoTimer = setTimeout(() => bar.remove(), 8000);
  };

  // ---- our own three-dot menu ---------------------------------------------------------------

  const markOpened = (s) => {
    if (!opts().seen || seen.has(numberOf(s))) return;
    seen.add(numberOf(s));
    bridge('opened', numberOf(s));
    setTimeout(() => dim(s), 500);
  };
  const closeMenu = () => ['feed-dim', 'feed-menu'].forEach(id => { const el = document.getElementById(id); if (el) el.remove(); });
  const moreMenu = (s) => {
    closeMenu();
    const has = name => !!(window.GlassBridge && window.GlassBridge[name]);
    const name = sourceOf(s) || (s.host || '').replace(/^(www|m|amp)\./, ''), entries = entriesOf(s), c = window.__feedShared.colors(dark());
    const open = what => { teachOpened(s); markOpened(s); bridge('counted', isTube(s) ? 'video' : 'story', sourceOf(s) || ''); bridge(what, s.title, s.url, sourceOf(s) || '', pictureOf(s)); };
    const rows = [
      has('openFull') && ['full', 'Open in the full browser', () => open('openFull')],
      has('read') && !isVideo(s) && ['page', 'Open in the reading view', () => open('read')],
      has('saveLater') && ['save', isSaved(s) ? 'Remove from Read later' : 'Save to Read later', () => toggleSaved(s)],
      canPlay(s) && ['queue', isQueued(s) ? 'Take it off the play list' : 'Play next', () => toggleQueued(s)],
      has('share') && ['share', 'Share', () => bridge('share', s.title, s.url)],
      has('hideStory') && ['hide', 'Hide this story', () => { setGone(s, true); showUndo(opts().goneLabel || 'Story hidden', () => setGone(s, false), true); }],
      entries.length && has('takeBreak') && ['pause', `Hide ${name} for a day`, () => takeBreak(s, entries, [], 1)],
      entries.length && has('takeBreak') && ['pause', `Hide ${name} for a week`, () => takeBreak(s, entries, [], 7)],
      entries.length && has('setHidden') && ['hide', `Always hide ${name}`, () => hideSite(s)]
    ].filter(Boolean);
    const dimmed = document.createElement('div'), menu = document.createElement('div'), title = document.createElement('p');
    dimmed.id = 'feed-dim'; menu.id = 'feed-menu';
    dimmed.className = menu.className = 'feed-tool';
    menu.setAttribute('role', 'dialog');
    menu.setAttribute('aria-label', 'More for this story');
    menu.style.setProperty('border-radius', (c.corners < 0 ? 20 : Math.min(c.corners, 24)) + 'px');
    title.textContent = s.title || name;
    menu.append(title);
    rows.forEach(([kind, words, act]) => {
      const row = document.createElement('button'), text = document.createElement('span');
      row.type = 'button';
      text.textContent = words;
      row.append(icon(kind), text);
      row.addEventListener('click', e => { e.stopPropagation(); closeMenu(); act(); });
      menu.append(row);
    });
    dimmed.addEventListener('click', e => { e.stopPropagation(); closeMenu(); });
    menu.addEventListener('keydown', e => { if (e.key === 'Escape') { closeMenu(); if (s.box.__feedButtons && s.box.__feedButtons.dots) s.box.__feedButtons.dots.focus(); } });
    document.body.append(dimmed, menu);
    menu.tabIndex = -1;
    menu.focus({ preventScroll: true });
  };

  // ---- a swipe to the right on a story -----------------------------------------------------

  // The app tells where the finger went down and how far it has gone since. To the left belongs to closing the
  // feed. A short way saves the story, and past the middle of the screen hides it. Letting go before that does nothing.
  const makeSwipe = () => {
    const NONE = 0, SAVE = 1, HIDE = 2;
    let s = null, pane = null, stage = NONE, was = null, clipped = null, far = 0;
    const wide = () => document.documentElement.clientWidth || window.innerWidth;
    const canHide = () => !later && opts().storySwipe === 'both';
    const slides = (el, box) => {
      for (let e = el; e && e !== box; e = e.parentElement) {
        if (e.scrollWidth > e.clientWidth + 8 && /auto|scroll/.test(window.getComputedStyle(e).overflowX)) return true;
      }
      return false;
    };
    const at = (x, y) => (news ? newsStories() : discoverStories()).find(t => {
      if (!t.url || t.box.closest('[data-feed-hidden]')) return false;
      const r = t.box.getBoundingClientRect();
      return r.height > 40 && y >= r.top && y <= r.bottom && x >= r.left && x <= r.right;
    });
    const draw = () => {
      const c = window.__feedShared.colors(dark());
      const on = isSaved(s);
      pane.style.background = stage === HIDE ? c.ink : stage === SAVE ? c.accent : c.card;
      pane.style.color = stage === HIDE ? c.page : stage === SAVE ? c.onAccent : c.soft;
      pane.textContent = '';
      const words = document.createElement('span');
      words.textContent = stage === HIDE ? opts().swipeHide || 'Hide story' : on ? opts().swipeRemove || 'Remove' : opts().swipeSave || 'Save';
      pane.append(icon(stage === HIDE ? 'hide' : 'save'), words);
    };
    const tidy = () => {
      const box = s.box;
      if (was[0]) box.style.setProperty('transform', was[0], was[1]); else box.style.removeProperty('transform');
      if (clipped) { if (clipped[1]) clipped[0].style.setProperty('overflow-x', clipped[1], clipped[2]); else clipped[0].style.removeProperty('overflow-x'); }
      pane.remove();
      s = pane = was = clipped = null;
    };
    const put = d => {
      far = d;
      s.box.style.setProperty('transform', `translateX(${d}px)`, 'important');
      pane.style.width = d + 'px';
    };
    // From where it is now to its end, in step with the screen
    const run = (to, then) => {
      const from = far, ms = 170, begun = performance.now();
      if (opts().animate === false || from === to) { put(to); then(); return; }
      const step = now => {
        if (!s) return;
        const k = Math.min(1, Math.max(0, (now - begun) / ms)), eased = 1 - (1 - k) * (1 - k);
        put(from + (to - from) * eased);
        if (k < 1) requestAnimationFrame(step); else then();
      };
      requestAnimationFrame(step);
    };
    // The stories below move up into the empty place instead of jumping there
    const leave = (story, act) => {
      const high = window.innerHeight * 1.5;
      const below = opts().animate === false ? [] : (news ? newsStories() : discoverStories())
        .map(t => [t.box, t.box.getBoundingClientRect().top]).filter(([b, top]) => b !== story.box && top > 0 && top < high);
      act();
      below.forEach(([b, top]) => {
        const by = top - b.getBoundingClientRect().top;
        if (Math.abs(by) > 1 && b.animate) b.animate([{ transform: `translateY(${by}px)` }, { transform: 'none' }], { duration: 220, easing: 'cubic-bezier(.2,.8,.3,1)' });
      });
    };
    const said = what => bridge('swiped', what);
    return {
      busy: () => !!s,
      start: (px, py) => {
        if (s || !opts().storySwipe) return;
        const k = window.devicePixelRatio || 1, x = px / k, y = py / k;
        const story = at(x, y);
        const under = document.elementFromPoint && document.elementFromPoint(x, y);
        if (!story || slides(under, story.box)) return said(story ? 'a row that slides' : 'no story there');
        s = story;
        stage = NONE;
        far = 0;
        s.picture = pictureOf(s);
        const box = s.box, r = box.getBoundingClientRect();
        was = [box.style.getPropertyValue('transform'), box.style.getPropertyPriority('transform')];
        // The story goes past the edge of the screen, which must not make the page wider
        const holder = box.parentElement;
        clipped = [holder, holder.style.getPropertyValue('overflow-x'), holder.style.getPropertyPriority('overflow-x')];
        holder.style.setProperty('overflow-x', 'clip', 'important');
        pane = document.createElement('div');
        pane.id = 'feed-swipe';
        pane.className = 'feed-tool';
        const top = Math.max(0, r.top), bottom = Math.min(window.innerHeight, r.bottom);
        Object.assign(pane.style, { left: r.left + 'px', top: top + 'px', height: Math.max(0, bottom - top) + 'px', width: '0px' });
        document.body.appendChild(pane);
        draw();
      },
      move: px => {
        if (!s) return;
        const d = Math.min(wide(), Math.max(0, px / (window.devicePixelRatio || 1)));
        put(d);
        const now = canHide() && d > wide() * 0.5 ? HIDE : d > Math.min(96, wide() * 0.22) ? SAVE : NONE;
        if (now !== stage) { stage = now; draw(); bridge('tick'); }
      },
      end: kept => {
        if (!s) return;
        const story = s, what = kept ? stage : NONE;
        if (what === NONE) { said('let go'); return run(0, tidy); }
        if (what === SAVE && !later) {
          said(isSaved(story) ? 'removed' : 'saved');
          return run(0, () => { tidy(); toggleSaved(story); });
        }
        said(what === HIDE ? 'hidden' : 'removed');
        run(wide(), () => {
          leave(story, () => {
            tidy();
            if (what === HIDE) setGone(story, true); else toggleSaved(story);
          });
          if (what === HIDE) showUndo(opts().goneLabel || 'Story hidden', () => setGone(story, false), true);
        });
      }
    };
  };
  if (!(window.__feedSwipe && window.__feedSwipe.busy())) window.__feedSwipe = makeSwipe();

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
    const c = window.__feedShared.colors(dark()), back = c.box === 'filled' || c.shape === 'big' && !!(window.__mine || window.__later) ? c.card : /^(bubbles|glass)$/.test(c.shape) ? 'transparent' : c.page;
    const css = `[data-feed-read]{opacity:.45!important}.feed-lock{display:inline-block!important;width:13px!important;height:13px!important;flex:0 0 auto;margin:0 4px 0 0!important;vertical-align:-2px;color:inherit;position:static!important}` + `.feed-dots,.feed-share,.feed-hide,.feed-save,.feed-queue,.feed-folder{position:absolute!important;z-index:3;width:${SIZE}px;height:${SIZE}px;padding:10px;margin:0;border:0;` +
      `border-radius:50%;background:${back};color:${c.soft};box-sizing:border-box;line-height:0;cursor:pointer}` +
      `.feed-dots path{stroke-width:3.6}.feed-dots:active,.feed-share:active,.feed-hide:active,.feed-save:active,.feed-queue:active,.feed-folder:active,.feed-save[aria-pressed="true"],.feed-queue[aria-pressed="true"],.feed-folder[aria-pressed="true"]{color:${c.accent}}` +
      `#feed-swipe{position:fixed!important;z-index:9998;box-sizing:border-box;overflow:hidden;display:flex;align-items:center;justify-content:center;gap:8px;white-space:nowrap;pointer-events:none;font:600 14px Roboto,system-ui,sans-serif}#feed-swipe svg{flex:0 0 auto}` +
      `#feed-dim{position:fixed!important;inset:0;z-index:9990;background:rgba(0,0,0,.6)}#feed-menu{position:fixed!important;outline:none;z-index:9991;left:12px;right:12px;bottom:calc(16px + var(--feed-low,0px));max-width:480px;max-height:80vh;margin:0 auto;overflow:auto;box-sizing:border-box;padding:10px 0;` +
      `border:1px solid ${c.line || c.soft};background:${c.card};color:${c.ink};font:15px/1.35 Roboto,system-ui,sans-serif}#feed-menu p{margin:0;padding:6px 20px 10px;color:${c.soft};font-size:13px;display:-webkit-box;-webkit-box-orient:vertical;-webkit-line-clamp:2;overflow:hidden}` +
      `#feed-menu button{display:flex;align-items:center;gap:16px;width:100%;min-height:48px;padding:6px 20px;margin:0;border:0;background:none;color:inherit;font:inherit;text-align:left;cursor:pointer}#feed-menu button:active{color:${c.accent}}#feed-menu svg{flex:0 0 auto;color:${c.soft}}#feed-menu span{min-width:0;overflow-wrap:anywhere}` +
      `#feed-undo{position:fixed!important;left:12px;right:12px;bottom:calc(16px + var(--feed-low,0px));z-index:9999;display:flex;align-items:center;justify-content:space-between;` +
      `padding:6px 8px 6px 16px;border-radius:12px;border:1px solid ${c.soft};background:${c.card};color:${c.ink};font:14px Roboto,system-ui,sans-serif}` +
      `#feed-undo span{flex:1;min-width:0;overflow:hidden;text-overflow:ellipsis;display:-webkit-box;-webkit-box-orient:vertical;-webkit-line-clamp:2}#feed-undo button{flex:0 0 auto;min-height:40px;padding:0 11px;border:0;background:none;color:${c.accent};font:inherit;font-weight:600}`;
    if (el.textContent !== css) el.textContent = css;
  };

  // ---- the reading view --------------------------------------------------------------------

  // Only a tap on the story itself. Menus, tabs and Google's own links work as always.
  // Every opened story is remembered; it opens here only if that was chosen, and on Read later
  if (!window.__feedReads) {
    window.__feedReads = true;
    document.addEventListener('click', e => window.__feedRead && window.__feedRead(e), true);
  }
  // Two taps on a story save it, if the person wants that. Only then does one tap wait a moment to see whether another
  // comes, and then it does what it always does. Without that choice nothing here looks at a tap at all
  const PAIR = 250;
  const held = window.__feedHeld = window.__feedHeld || { at: 0, go: 0, box: null, pass: null };
  const doubles = () => opts().doubleTap === true && !later && !!(window.GlassBridge && window.GlassBridge.saveLater);
  const waits = (e, a, s) => {
    if (held.pass === e || !doubles()) return false;
    e.preventDefault();
    e.stopImmediatePropagation();
    clearTimeout(held.go);
    const now = Date.now(), second = held.box === s.box && now - held.at < PAIR + 50;
    held.box = second ? null : s.box;
    held.at = now;
    if (second) { toggleSaved(s); pop(s, e); return true; }
    held.go = setTimeout(() => {
      held.box = null;
      const again = new MouseEvent('click', { bubbles: true, cancelable: true, view: window, clientX: e.clientX, clientY: e.clientY });
      held.pass = again;
      // The feed may have been drawn again in between. The link still leads to the same story
      (e.target.isConnected ? e.target : a).dispatchEvent(again);
      held.pass = null;
    }, PAIR);
    return true;
  };
  // A bookmark shows for a moment where the finger was
  const pop = (s, e) => {
    const old = document.getElementById('feed-pop');
    if (old) old.remove();
    const it = document.createElement('div'), c = window.__feedShared.colors(dark()), still = opts().animate === false;
    it.id = 'feed-pop';
    it.className = 'feed-tool';
    it.setAttribute('aria-hidden', 'true');
    it.style.cssText = `position:fixed;z-index:9997;width:72px;height:72px;box-sizing:border-box;padding:16px;border-radius:50%;pointer-events:none;line-height:0;background:${c.card};color:${c.accent};left:${Math.max(8, Math.min(document.documentElement.clientWidth - 80, e.clientX - 36))}px;top:${Math.max(8, e.clientY - 36)}px`;
    const mark = icon('save');
    mark.setAttribute('width', '40'); mark.setAttribute('height', '40');
    if (isSaved(s)) mark.firstChild.setAttribute('fill', 'currentColor');
    it.append(mark);
    document.body.append(it);
    if (!still && it.animate) it.animate([{ transform: 'scale(.4)', opacity: 0 }, { transform: 'scale(1.12)', opacity: 1, offset: .35 }, { transform: 'scale(1)', opacity: 1, offset: .7 }, { transform: 'scale(1)', opacity: 0 }], { duration: 620, easing: 'ease-out' });
    setTimeout(() => it.remove(), 600);
  };
  window.__feedRead = (e) => {
    const a = e.target.closest && e.target.closest('a[href]');
    if (!a || e.target.closest('.feed-tool, button, [role="button"]') ) return;
    const s = a.hasAttribute('data-same') ? { box: a, url: a.href, host: a.hostname, title: a.__story.t, source: a.__story.s } : (news ? newsStories() : discoverStories()).find(x => x.box.contains(a) && x.url);
    if (!s) return;
    if (a.hasAttribute('data-mark')) { e.preventDefault(); e.stopImmediatePropagation(); bridge('openMark', a.getAttribute('data-mark')); return; }
    if (news ? !a.matches(READ) : !(window.__feedShared.articleUrl(a.getAttribute('href')))) return;
    if (waits(e, a, s)) return;
    bridge('counted', a.hasAttribute('data-sound') ? 'episode' : /^https?:\/\/((www\.|m\.)?youtube\.com|youtu\.be)\//.test(s.url) ? 'video' : 'story', sourceOf(s) || '');
    teachOpened(s);
    markOpened(s);
    if (a.hasAttribute('data-sound')) {
      e.preventDefault();
      e.stopImmediatePropagation();
      bridge('episode', s.url);
      return;
    }
    // A post has no article behind it
    if (a.hasAttribute('data-post')) return;
    const way = wayOf(s);
    if (!(way === null ? later || opts().read : way === 1) || !(window.GlassBridge && window.GlassBridge.read)) return;
    e.preventDefault();
    e.stopImmediatePropagation();
    bridge('read', s.title, news ? new URL(a.getAttribute('href'), location.href).href : s.url, sourceOf(s) || '', pictureOf(s));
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
      dim(s);
      lock(s, isPaid(s));
      if (s.box.__stack) window.__feedDimSame(s.box);
      if (window.__feedLookStory) window.__feedLookStory(s.box, news);
      s.box.__feedDecorated = true;
    });
  };
  const ahead = () => decorate(shown.filter(s => !s.box.__feedDecorated && s.box.isConnected));
  const run = () => {
    if (!document.body || !document.head) return;
    style();
    if (window.__mine && window.__mine.restack) window.__mine.restack();
    const stories = news ? newsStories() : discoverStories();
    const hidden = filter(stories);
    tellAll(stories);
    teach(stories);
    shown = stories.filter(s => !s.box.closest('[data-feed-hidden]'));
    decorate(shown);
    const shared = shown.filter(s => s.box.__feedButtons && s.box.__feedButtons.share).length;
    const counts = `stories=${stories.length} shared=${shared} hidden=${hidden} ads=${ads}`;
    if (stories.length && counts !== last) {
      last = counts;
      console.log('[GlassDiscover] ' + counts);
    }
  };

  // ---- a story by chance -------------------------------------------------------------------

  // Never the same one twice while this page lives, and never one that was opened before
  const picked = window.__feedPicked = window.__feedPicked || new Set();
  const fresh = url => { const n = window.__feedShared.styleKey(/youtube\.com\/watch/.test(url) ? url : window.__feedShared.storyKey(url)); return !picked.has(n) && (later || !seen.has(n)) && !gone.has(n); };
  const onScreen = box => { const r = box.getBoundingClientRect(); return r.bottom > 0 && r.top < window.innerHeight; };
  const land = (s) => {
    picked.add(numberOf(s));
    if (!document.getElementById('feed-pick-style')) {
      const el = document.createElement('style');
      el.id = 'feed-pick-style';
      const c = window.__feedShared.colors(dark());
      el.textContent = `@keyframes feed-pick{0%{transform:scale(.94);opacity:.3}45%{transform:scale(1.02);opacity:1}100%{transform:none}}[data-feed-pick]{outline:2px solid ${c.accent}!important;outline-offset:-2px;border-radius:16px}[data-feed-pick="move"]{animation:feed-pick .5s cubic-bezier(.2,.9,.25,1)}`;
      document.head.appendChild(el);
    }
    document.querySelectorAll('[data-feed-pick]').forEach(e => e.removeAttribute('data-feed-pick'));
    s.box.scrollIntoView({ block: 'center' });
    s.box.setAttribute('data-feed-pick', opts().animate === false ? 'still' : 'move');
    setTimeout(() => s.box.removeAttribute('data-feed-pick'), 2600);
    return true;
  };
  window.__feedSurprise = () => {
    for (let tries = 0; tries < 12; tries++) {
      // My feed knows stories that aren't drawn yet
      if (window.__mine && window.__mine.reach && !window.__mine.reach(fresh)) return false;
      run();
      const left = shown.filter(s => s.url && fresh(s.url));
      const all = left.filter(s => !onScreen(s.box)), some = all.length ? all : left;
      if (some.length) return land(some[Math.floor(Math.random() * some.length)]);
      if (!window.__mine) return false;
    }
    return false;
  };

  // ---- the story beside the one in the reading view ------------------------------------------

  // Only what the reading view can show. A video or an episode in between is passed over
  const readable = s => s.url && s.title && !/^https?:\/\/((www\.|m\.)?youtube\.com|youtu\.be)\//.test(s.url) && !s.box.querySelector('a[data-sound], a[data-post], .pic.whole');
  window.__feedBeside = (from, step, go) => {
    run();
    const key = u => window.__feedShared.storyKey(u) + (/youtube\.com\/watch/.test(u) ? u : ''), k = key(from);
    const all = shown.filter(s => readable(s) || (s.url && key(s.url) === k));
    let at = all.findIndex(s => s.url && key(s.url) === k);
    if (at < 0) at = all.findIndex(s => Array.from(s.box.querySelectorAll('a[data-same]')).some(a => key(a.href) === k));
    if (at < 0) return '';
    const s = all[at + step];
    if (!s) {
      // At the end: the feed goes down there, which brings more
      if (go && step > 0) all[at].box.scrollIntoView({ block: 'start' });
      return '';
    }
    const told = JSON.stringify({ t: s.title, u: s.url, s: sourceOf(s) || '', i: pictureOf(s) });
    if (go) {
      bridge('counted', 'story', sourceOf(s) || '');
      teachOpened(s);
      if (opts().seen && !seen.has(numberOf(s))) { seen.add(numberOf(s)); bridge('opened', numberOf(s)); dim(s); }
      s.box.scrollIntoView({ block: 'center' });
    }
    return told;
  };

  // For a small secret: the stories here, and where they stand. Only copies of them are played with
  window.__feedTargets = () => {
    run();
    const tall = window.innerHeight, bar = (window.__feedBarPx || 0) / (window.devicePixelRatio || 1);
    return shown.filter(s => s.title).slice(0, 40).map(s => {
      const r = s.box.getBoundingClientRect(), top = Math.max(r.top, bar), low = Math.min(r.bottom, tall);
      return { t: s.title, s: sourceOf(s) || '', at: low - top > 70 && r.width > 100 ? [r.left, top, r.width, low - top] : null };
    });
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
      if ((opts().hidden || []).length || (opts().breaks || []).length || opts().hideAds !== false || opts().small === false || opts().seen === 'hide' || opts().paid && opts().paid.hide || gone.size) filter(news ? newsStories() : discoverStories());
      soon();
    });
    window.__feedToolsObserver.observe(document.body, { childList: true, subtree: true });
    document.addEventListener('load', soon, true);
    window.addEventListener('scroll', scrolling, { passive: true, capture: true });
    window.addEventListener('resize', soon, { passive: true });
  }
})();
