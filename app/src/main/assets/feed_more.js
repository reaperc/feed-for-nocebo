// Adds more Discover stories below the ones already there, without moving the reader.
(() => {
  if (window.__feedMore) return;
  const S = window.__feedShared;
  const opts = () => window.__feedOptions || {};
  const list = () => window.__feedList;
  const TRIES = 3;     // Google repeats stories, so one new page may bring nothing new
  const ENOUGH = 3;
  let fresh = [], tapped = 0;
  let busy = false, byHand = false, tries = 0, gained = 0, endedAt = 0, text = 'Load More Stories', nothing = false;

  const animate = () => opts().animate !== false;

  // Everything moves by transform and opacity only, so no motion can shift the page
  const style = document.createElement('style');
  style.id = 'feed-motion-style';
  style.textContent = `
    @keyframes feed-turn { to { transform: rotate(360deg) } }
    @keyframes feed-breathe { 50% { opacity: .55 } }
    @keyframes feed-word { from { opacity: 0; transform: translateY(6px) } }
    @keyframes feed-rise { from { opacity: 0; transform: translateY(36px) } }
    .feed-motion #glass-discover-refresh { transition: transform .32s cubic-bezier(.34,1.8,.5,1) }
    .feed-motion #glass-discover-refresh:active { transform: scale(.94); transition: transform .09s ease-out }
    .feed-motion #glass-discover-refresh.feed-loading svg { animation: feed-turn .8s linear infinite }
    .feed-motion #glass-discover-refresh.feed-loading span.feed-steady { animation: feed-breathe 1.4s ease-in-out infinite }
    .feed-motion #glass-discover-refresh span { display: inline-block }
    .feed-motion #glass-discover-refresh span.feed-new { animation: feed-word .22s ease-out }
    .feed-motion .feed-rise { animation: feed-rise .42s cubic-bezier(.2,.9,.25,1.12) both }
    .feed-motion #feed-undo { animation: feed-rise .26s ease-out }
  `;
  document.head.appendChild(style);

  const label = (t) => {
    if (t) text = t;
    document.documentElement.classList.toggle('feed-motion', animate());
    const pill = document.getElementById('glass-discover-refresh');
    const el = pill && pill.querySelector('span');
    if (!el) return;
    pill.classList.toggle('feed-loading', busy);
    if (el.textContent === text) return;
    el.textContent = text;
    el.className = 'feed-new';
    setTimeout(() => { if (el.textContent === text) el.className = busy ? 'feed-steady' : ''; }, 240);
  };

  // Is a finger on the screen, and has the reader scrolled since opening the feed?
  let touching = false, moved = false, lastMove = 0;
  document.addEventListener('touchstart', () => { touching = true; }, { passive: true, capture: true });
  ['touchend', 'touchcancel'].forEach(t => document.addEventListener(t, e => { touching = e.touches ? e.touches.length > 0 : false; }, { passive: true, capture: true }));

  // After a tap on the button: bring the first new story up, but only as far as needed
  const reveal = (nodes) => {
    const first = nodes.find(n => n.isConnected && n.getBoundingClientRect().height > 40);
    const box = first && S.scrollerOf(first);
    // Not when the reader has moved on since the tap
    if (!first || touching || Date.now() - lastMove < 120 || Math.abs(box.scrollTop - tapped) > 60) return;
    const r = first.getBoundingClientRect();
    const lift = first.classList.contains('feed-rise') ? 36 : 0; // where it will come to rest
    const by = -lift + Math.min(r.top - window.innerHeight * 0.3, r.bottom - window.innerHeight + 24);
    if (by > 8 && r.top < window.innerHeight * 1.5) box.scrollBy({ top: by, behavior: animate() ? 'smooth' : 'auto' });
  };
  const rising = (n, i) => {
    const wait = Math.min(i, 5) * 55;
    n.style.animationDelay = wait + 'ms';
    n.classList.add('feed-rise');
    setTimeout(() => { n.classList.remove('feed-rise'); n.style.removeProperty('animation-delay'); }, 500 + wait);
  };
  // Stories on the screen rise at once, one after the other. Those further down wait until they
  // are scrolled into view, because nobody would see it before that.
  const seen = window.IntersectionObserver && new IntersectionObserver(entries => {
    entries.filter(e => e.isIntersecting).forEach((e, i) => {
      seen.unobserve(e.target);
      if (e.boundingClientRect.top > window.innerHeight * 0.6) rising(e.target, i);
    });
  });
  const rise = (nodes) => {
    if (!animate()) return;
    const at = nodes.map(n => n.getBoundingClientRect().top);
    let i = 0;
    nodes.forEach((n, k) => {
      if (at[k] < window.innerHeight) rising(n, i++);
      else if (seen) seen.observe(n);
    });
  };
  const stories = () => list() && list().isConnected ? S.storiesIn(list()) : [];

  // Google's own button at the end, if this page has one
  const OWN = /^(more stories|see more stories|show more|see more|load more|more|もっと見る|さらに表示|もっと表示)$/i;
  const ownButton = () => {
    const last = stories().pop();
    if (!last) return null;
    return Array.from(document.querySelectorAll('button, [role="button"], a')).find(el =>
      !el.closest('.feed-tool') && el.id !== 'glass-discover-refresh' && OWN.test(S.clean(el.textContent)) &&
      !stories().some(s => s.contains(el)) && !!(last.compareDocumentPosition(el) & 4) && el.getBoundingClientRect().height > 0) || null;
  };

  const ask = () => {
    tries++;
    const known = Array.from(document.querySelectorAll('style')).map(s => S.styleKey(s.textContent || ''));
    window.GlassBridge.loadMore(JSON.stringify(known));
  };

  const show = () => {
    if (!byHand || !fresh.length) return;
    const nodes = fresh;
    byHand = false; // once for each tap
    requestAnimationFrame(() => reveal(nodes));
  };

  const finish = (failed) => {
    const tap = byHand;
    busy = false;
    show();
    endedAt = Date.now();
    nothing = !failed && gained === 0;
    if (gained > 0) label('Load More Stories');
    else if (nothing) label('No new stories right now');
    else label(tap ? 'Could not load more. Tap to try again' : 'Load More Stories');
    console.log(`[FeedMore] tries=${tries} new=${gained} result=${failed ? 'failed' : gained ? 'ok' : 'nothing new'}`);
  };

  const start = (auto) => {
    if (!auto && stories().length) tapped = S.scrollerOf(stories()[0]).scrollTop;
    if (busy) { if (!auto) byHand = true; return; }
    if (!window.GlassBridge || !window.GlassBridge.loadMore || !stories().length) return;
    busy = true; byHand = !auto; tries = 0; gained = 0; fresh = [];
    label('Loading more stories…');
    const own = ownButton();
    if (!own) { ask(); return; }
    const before = stories().length;
    own.click();
    setTimeout(() => {
      const more = stories().length - before;
      if (more > 0) { gained = more; fresh = stories().slice(before); finish(false); } else ask();
    }, 3000);
  };

  const toNode = (html) => {
    const holder = document.createElement('template');
    try { holder.innerHTML = html; } catch (_) {
      // The page only accepts text through a named rule
      window.__feedHtml = window.__feedHtml || window.trustedTypes.createPolicy('nocebo-feed', { createHTML: x => x });
      holder.innerHTML = window.__feedHtml.createHTML(html);
    }
    return document.importNode(holder.content, true).firstElementChild;
  };

  const add = (batch) => {
    const here = stories();
    const last = here[here.length - 1];
    if (!last) return 0;
    const keys = new Set(here.map(s => S.linkIn(s)).filter(Boolean).map(l => S.storyKey(l.url.href)));
    const unseen = batch.stories.filter(s => {
      const k = S.storyKey(s.url);
      return !keys.has(k) && keys.add(k);
    });
    if (!unseen.length) return 0;
    const styles = (batch.styles || []).join('\n');
    let boxed = false;
    if (styles) {
      // The new page came with other styles. Keep them to the new stories only.
      const el = document.createElement('style');
      el.className = 'feed-more-style';
      const mark = 'b' + document.querySelectorAll('.feed-more-style').length;
      el.textContent = `[data-feed-added="${mark}"]{\n${styles}\n}`;
      document.head.appendChild(el);
      boxed = mark;
    }
    const parts = document.createDocumentFragment();
    unseen.forEach(s => {
      let node = toNode(s.html);
      if (!node) return;
      const L = window.__feedLearned;
      // Google's three-dot menu can't work on a copy, so it goes
      if (L && L.menu) node.querySelectorAll(L.menu).forEach(m => m.remove());
      node.querySelectorAll('[aria-haspopup]').forEach(m => { if (!S.clean(m.textContent) || m.textContent.length < 3) m.remove(); });
      const box = document.createElement('div');
      if (boxed) { box.appendChild(node); node = box; }
      node.setAttribute('data-feed-added', boxed || '');
      node.__feedAdded = true;
      node.addEventListener('click', e => {
        if (e.defaultPrevented || e.target.closest('a[href], button')) return;
        location.href = s.url; // the app opens it in the browser, like any other story
      });
      parts.appendChild(node);
      gained++;
    });
    const nodes = Array.from(parts.childNodes);
    fresh = fresh.concat(nodes);
    const pill = document.getElementById('glass-discover-refresh');
    // Right after the last story, in the same box as it
    if (last.parentElement === list() && pill) list().insertBefore(parts, pill);
    else last.after(parts);
    rise(nodes);
    return nodes.length;
  };

  // The app's answer: a batch, or null when the hidden page brought nothing usable
  const receive = (batch) => {
    if (!busy) return;
    if (!batch) { finish(gained === 0); return; }
    add(batch);
    show();
    if (gained < ENOUGH && tries < TRIES) ask(); else finish(false);
  };

  // Load ahead of the reader, about two screens before the end
  const check = () => {
    if (busy || opts().more === false || window.__feedGrows || !moved) return;
    const wait = nothing ? 300000 : 1500;
    if (Date.now() - endedAt < wait && endedAt) return;
    const pill = document.getElementById('glass-discover-refresh');
    if (pill && pill.getBoundingClientRect().top < window.innerHeight * 3) start(true);
  };
  document.addEventListener('scroll', () => {
    moved = true;
    lastMove = Date.now();
    if (!check.timer) check.timer = setTimeout(() => { check.timer = 0; check(); }, 200);
  }, { passive: true, capture: true });

  window.__feedMore = { start, receive, label, check };
  label();
})();
