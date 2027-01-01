// Adds more Discover stories below the ones already there, without moving the reader.
(() => {
  if (window.__feedMore) { window.__feedMore.restyle(); return; }
  const S = window.__feedShared;
  const opts = () => window.__feedOptions || {};
  const list = () => window.__feedList;
  const SHORT = 20000; // a wait for the next turn, not a sign that Google has nothing
  const ENOUGH = 3;
  const REST = [120000, 300000, 600000]; // after Google had nothing new, or gave no answer
  // Screens of stories to keep below the reader: the least, the most, and more for each screen a
  // second that the reader has scrolled lately
  const AHEAD = { auto: [5, 14, 2], less: [3, 6, 1], most: [10, 20, 3], metered: [3, 8, 1] };
  let fresh = [], tapped = 0;
  let busy = false, byHand = false, tries = 0, gained = 0, text = 'Load more stories', nothing = false, dry = 0, restUntil = 0, turnAt = 0;
  let asked = false, began = 0, spent = 0, total = 0, kept = 0, filled = 0, caught = 0, stuck = false, speed = 0, speedAt = 0;

  const animate = () => opts().animate !== false;

  let C = S.colors(!!window.__feedBlack);

  // How much room the buttons at the end of a story's last line take
  const tools = 12 + 40 * (1 + [opts().share !== false, opts().hideButton !== false, opts().save, opts().queue === 'all'].filter(Boolean).length);

  // Everything moves by transform and opacity only, so no motion can shift the page
  const style = document.createElement('style');
  style.id = 'feed-motion-style';
  const restyle = () => { C = S.colors(!!window.__feedBlack); const tall = { big: 90, tight: 30 }[C.shape] || 52; style.textContent = `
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
    .feed-wait { padding: 0 0 22px; pointer-events: none }
    .feed-wait i { display: block; background: ${C.card}; border-radius: 6px; margin: 12px 16px 0; height: 16px }
    .feed-wait i:first-child { margin: 0; height: ${tall}vw; border-radius: ${C.corners < 0 ? 0 : C.corners}px }
    .feed-wait i:nth-child(3) { width: 60% } .feed-wait i:last-child { width: 32%; height: 11px }
    .feed-motion .feed-wait { animation: feed-breathe 1.6s ease-in-out infinite }
    .feed-fill { position: relative; padding: 0 0 12px; font-family: ${C.font || 'Roboto, system-ui, sans-serif'}; color: ${C.ink} }
    .feed-fill a { display: block; color: inherit; text-decoration: none }
    .feed-fill .feed-fill-pic { height: ${tall}vw; background: ${C.card}; overflow: hidden }
    .feed-fill .feed-fill-pic img { display: block; width: 100%; height: 100%; object-fit: cover }
    .feed-fill h3 { margin: 0; padding: 12px 16px 0; font-size: 18px; line-height: 1.35; font-weight: 500 }
    .feed-fill .feed-fill-by { display: flex; gap: 6px; align-items: center; height: 34px; padding: 6px calc(${tools}px + var(--feed-line, 0px)) 0 16px; font-size: 13px; color: ${C.soft}; white-space: nowrap; overflow: hidden }
    .feed-from { color: ${C.accent}; font-weight: 600 }
    #feed-kept-note { display: flex; align-items: center; gap: 12px; margin: 12px 16px 16px; padding: 12px 8px 12px 16px; border-radius: 14px; background: ${C.card}; color: ${C.ink}; font: 14px/1.4 ${C.font || 'Roboto, system-ui, sans-serif'} }
    #feed-kept-note span { flex: 1 }
    #feed-kept-note button, #feed-news button { min-height: 44px; padding: 0 14px; border: 0; background: none; color: ${C.accent}; font: inherit; font-weight: 600 }
    #feed-news { position: fixed; left: 12px; right: 12px; bottom: 16px; z-index: 9999; display: flex; align-items: center; justify-content: space-between; min-height: 44px; padding: 2px 8px 2px 16px; border-radius: 12px; border: 1px solid ${C.soft}; background: ${C.card}; color: ${C.ink}; font: 14px/1.4 Roboto, system-ui, sans-serif }
    .feed-motion #feed-news { animation: feed-rise .26s ease-out }
  `;
  };
  restyle();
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
      // Not when the reader rushes by: a story that is still fading in then looks like an empty place
      if (quickness() < 0.7 && e.boundingClientRect.top > window.innerHeight * 0.6) rising(e.target, i);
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

  // The page's own styles, and those that came with added stories, by their numbers
  const texts = {}, scopes = {};
  const own = () => Array.from(document.querySelectorAll('style')).map(s => S.styleKey(s.textContent || ''));
  const ask = (more) => {
    tries++;
    window.GlassBridge.loadMore(JSON.stringify({ styles: own().concat(Object.keys(texts).map(Number)), first: !asked, ...more }));
    asked = true;
  };

  const show = () => {
    if (!byHand || !fresh.length) return;
    const nodes = fresh;
    byHand = false; // once for each tap
    requestAnimationFrame(() => reveal(nodes));
  };

  const finish = (failed, wait) => {
    const tap = byHand;
    busy = false;
    spent += Date.now() - began;
    total += gained;
    show();
    nothing = !failed && !wait && gained === 0;
    // Not this app's turn yet is no answer from Google, so nothing changes but the time of the next one
    const turn = wait && wait <= SHORT && !failed;
    turnAt = turn ? Date.now() + wait : 0;
    if (!turn) {
      dry = gained > 0 ? 0 : dry + 1;
      restUntil = gained > 0 ? 0 : Date.now() + (wait || REST[Math.min(dry, REST.length) - 1]);
    }
    if (gained > 0 || (turn && !tap)) label('Load more stories');
    else if (turn) label('More coming soon');
    else if (nothing || (wait && !failed)) label('No new stories right now');
    else label(tap ? 'Couldn’t load more. Tap to try again' : 'Load more stories');
    console.log(`[FeedMore] tries=${tries} new=${gained} result=${failed ? 'failed' : turn ? 'its turn comes' : wait ? 'resting' : gained ? 'ok' : 'nothing new'} reserve=${Math.max(0, left()).toFixed(1)} rate=${(total / Math.max(1, spent / 1000)).toFixed(1)} speed=${speed.toFixed(1)} kept=${kept} filled=${filled} mixed=${mixed} caught=${caught} blank=${blanks.size}`);
    later(gained > 0 ? 60 : Math.max(60, restUntil - Date.now(), turnAt - Date.now()));
    places();
    if (restUntil) fillUp();
    if (wants) { const w = wants; wants = null; refresh(w.byHand); }
  };

  const start = (auto) => {
    if (!auto && stories().length) tapped = S.scrollerOf(stories()[0]).scrollTop;
    if (busy) { if (!auto) byHand = true; return; }
    if (!window.GlassBridge || !window.GlassBridge.loadMore || !stories().length) return;
    busy = true; byHand = !auto; began = Date.now(); tries = 0; gained = 0; fresh = [];
    label('Loading more stories…');
    const own = ownButton();
    if (!own) { ask({ byHand }); return; }
    const before = stories().length;
    own.click();
    setTimeout(() => {
      const more = stories().length - before;
      if (more > 0) { gained = more; fresh = stories().slice(before); finish(false); } else ask({ byHand });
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

  // Right after the last story, in the same box as it
  const putLast = (parts) => {
    const here = stories(), last = here[here.length - 1], end = endMark();
    if (last.parentElement === list() && end && end.parentElement === list()) list().insertBefore(parts, end);
    else last.after(parts);
  };

  // Styles that this page doesn't have go with the stories that need them, and reach only those.
  // Stories with the same styles share them.
  const scopeFor = (ids, mine) => {
    const need = (ids || []).filter(id => !mine.has(id) && texts[id]);
    if (!need.length) return '';
    const key = need.join();
    if (!scopes[key]) {
      scopes[key] = 'b' + Object.keys(scopes).length;
      const el = document.createElement('style');
      el.className = 'feed-more-style';
      // On our own page there is nothing else that they could change
      el.textContent = kept0 ? need.filter(id => !scopes['t' + id] && (scopes['t' + id] = 1)).map(id => texts[id]).join('\n') : `[data-feed-added="${scopes[key]}"]{\n${need.map(id => texts[id]).join('\n')}\n}`;
      document.head.appendChild(el);
    }
    return scopes[key];
  };

  // The stories of a batch that aren't on the page yet, ready to be put in
  const make = (batch) => {
    const keys = new Set(stories().map(s => S.linkIn(s)).filter(Boolean).map(l => S.storyKey(l.url.href)));
    const unseen = batch.stories.filter(s => {
      const k = S.storyKey(s.url);
      return !keys.has(k) && keys.add(k);
    });
    Object.assign(texts, batch.styles || {});
    const parts = document.createDocumentFragment(), mine = new Set(own());
    unseen.forEach(s => {
      let node = toNode(s.html);
      if (!node) return;
      const L = window.__feedLearned;
      // Google's three-dot menu can't work on a copy, so it goes
      if (L && L.menu) node.querySelectorAll(L.menu).forEach(m => m.remove());
      node.querySelectorAll('[aria-haspopup]').forEach(m => { if (!S.clean(m.textContent) || m.textContent.length < 3) m.remove(); });
      const scope = scopeFor(s.s, mine);
      if (scope) { const box = document.createElement('div'); box.appendChild(node); node = box; }
      node.setAttribute('data-feed-added', scope);
      node.__feedAdded = true;
      node.addEventListener('click', e => {
        if (e.defaultPrevented || e.target.closest('a[href], button')) return;
        location.href = s.url; // the app opens it in the browser, like any other story
      });
      parts.appendChild(node);
      gained++;
    });
    return parts;
  };

  const add = (batch) => {
    if (!stories().length) return 0;
    const parts = make(batch), nodes = Array.from(parts.childNodes);
    if (!nodes.length) return 0;
    fresh = fresh.concat(nodes);
    putLast(parts);
    mixIn();
    rise(nodes);
    return nodes.length;
  };

  // ---- new stories on top, without loading the page again ------------------------------------

  // The stories that are here stay, whatever comes back. So a refresh can never leave an empty feed.
  let refreshing = false, wants = null, kept0 = false;
  const say = (words, again) => {
    const old = document.getElementById('feed-news');
    if (old) old.remove();
    clearTimeout(say.timer);
    if (!words) return;
    const bar = document.createElement('div'), text = document.createElement('span');
    bar.id = 'feed-news';
    bar.className = 'feed-tool';
    bar.setAttribute('role', 'status');
    text.textContent = words;
    bar.appendChild(text);
    if (again) bar.appendChild(againButton());
    document.body.appendChild(bar);
    say.timer = setTimeout(() => bar.remove(), again ? 9000 : 3500);
  };
  const againButton = () => {
    const b = document.createElement('button');
    b.type = 'button';
    b.textContent = 'Try again';
    b.addEventListener('click', e => { e.stopPropagation(); say(''); window.GlassBridge.tryAgain(); });
    return b;
  };
  const refresh = (byHand) => {
    if (!stories().length || !window.GlassBridge || !window.GlassBridge.loadMore) return false;
    if (busy) { wants = { byHand: byHand || !!(wants && wants.byHand) }; return true; }
    busy = refreshing = true; byHand0 = byHand; began = Date.now(); tries = 0; gained = 0; fresh = [];
    ask({ refresh: true, byHand: !!byHand });
    return true;
  };
  let byHand0 = false;
  const refreshed = (batch) => {
    refreshing = false; busy = false;
    let n = 0;
    if (batch && batch.stories) {
      const first = stories()[0], parts = make(batch), nodes = Array.from(parts.childNodes);
      n = nodes.length;
      if (first && n) {
        const box = S.scrollerOf(first), at = box.scrollTop;
        first.before(parts);
        // Where the stories from before go on
        document.querySelectorAll('.feed-caught').forEach(e => e.remove());
        if (opts().caught !== false) nodes[nodes.length - 1].after(S.caughtLine(C, 'You’re all caught up', 'The stories below were here before.'));
        // Someone who has read on stays at their place; at the top, the new ones show
        if (at > window.innerHeight * 0.5) box.scrollTop = at + nodes.reduce((h, x) => h + x.getBoundingClientRect().height, 0);
        else rise(nodes);
        // A feed that is refreshed all day doesn't grow without end
        if (at < 4) stories().slice(150).forEach(s => { if (s.__feedAdded) s.remove(); });
      }
      dry = 0; restUntil = 0;
      const note = document.getElementById('feed-kept-note');
      if (note) note.remove();
      if (n) say(n === 1 ? '1 new story' : n + ' new stories');
      else if (byHand0) say('You’re up to date');
    } else {
      const wait = batch && batch.wait || 0;
      if (wait > SHORT) restUntil = Date.now() + wait;
      const justNow = wait > 0 && wait <= 90000 && !batch.why;
      if (byHand0) say(justNow ? 'Just checked. Try again in a minute' : batch && batch.why === 'no answer' ? 'Couldn’t reach Google. Your stories are still here' : 'No new stories right now', !justNow);
    }
    total += n;
    if (batch && batch.stories) { pool = null; poolAsked = 0; } // My feed may have more by now, too
    if (window.GlassBridge.refreshed) window.GlassBridge.refreshed(n);
    label('Load more stories');
    places();
    later(400);
  };

  // Our own page, for when Google sent none: the stories kept on the phone, in boxes named like Google's
  const keptPage = (data) => {
    if (kept0 || !document.body) return;
    kept0 = true;
    asked = true; // the app knows what this page has
    const name = (el, names) => Object.entries(names || {}).forEach(([k, v]) => el.setAttribute(k, v));
    name(document.documentElement, data.frame.html);
    name(document.body, data.frame.body);
    const note = document.createElement('div'), words = document.createElement('span');
    note.id = 'feed-kept-note';
    note.className = 'feed-tool';
    words.textContent = data.note;
    const b = againButton();
    note.append(words, b);
    if (data.signIn && window.GlassBridge.signIn) {
      const go = document.createElement('button');
      go.type = 'button';
      go.textContent = 'Sign in';
      go.addEventListener('click', e => { e.stopPropagation(); window.GlassBridge.signIn(); });
      b.replaceWith(go);
    }
    document.body.appendChild(note);
    let box = document.body;
    const around = data.frame.around && data.frame.around.length ? data.frame.around : [{ t: 'div', a: {} }];
    around.forEach(a => {
      const el = document.createElement(/^(div|main|section|span|article|ul|ol|c-wiz|g-section)$/.test(a.t) ? a.t : 'div');
      name(el, a.a);
      box.appendChild(el);
      box = el;
    });
    Object.entries(data.frame.font || {}).forEach(([k, v]) => box.style.setProperty(k, v));
    const plain = document.createElement('style');
    plain.textContent = 'html, body { display: block !important; position: static !important; height: auto !important; min-height: 100vh; opacity: 1 !important; visibility: visible !important }';
    window.__feedList = box;
    box.appendChild(make(data));
    document.head.appendChild(plain);
    gained = 0;
    if (data.wait) restUntil = Date.now() + data.wait;
  };

  // The app's answer: a batch, a time to wait, or null when the hidden page brought nothing usable
  const receive = (batch) => {
    if (!busy) return;
    if (refreshing) { refreshed(batch); return; }
    if (!batch || (batch.why && gained === 0)) { finish(gained === 0, batch && batch.wait); return; }
    if (batch.wait) { finish(false, gained ? 0 : batch.wait); return; }
    const n = add(batch);
    if (batch.kept) { kept += n; tries--; }
    show();
    // What was kept costs Google nothing, so ask on. After an answer from Google, one is enough for now.
    if (batch.kept && gained < ENOUGH) ask(); else finish(false);
  };

  // ---- staying ahead of the reader ---------------------------------------------------------

  const waits = () => Array.from(document.querySelectorAll('.feed-wait'));
  // Where the stories end: at the first empty place, or at the button
  const endMark = () => document.querySelector('.feed-wait') || document.getElementById('glass-discover-refresh');
  const left = () => {
    const end = endMark();
    return end ? (end.getBoundingClientRect().top - window.innerHeight) / window.innerHeight : 99;
  };
  const byItself = () => opts().more !== false && !window.__feedGrows;
  const quickness = () => Date.now() - lastMove < 300 ? speed : 0;
  const plan = () => AHEAD[opts().ahead && opts().ahead !== 'auto' ? opts().ahead : opts().metered ? 'metered' : 'auto'] || AHEAD.auto;
  const wanted = () => {
    const [least, most, more] = plan();
    const recent = speed * Math.pow(0.5, (Date.now() - speedAt) / 20000);
    return Math.min(most, least + recent * more);
  };

  // Empty places in the shape of stories, so that a reader who is faster than everything still
  // has something to scroll into. New stories go in front of them, and nothing above moves.
  const places = () => {
    const pill = document.getElementById('glass-discover-refresh'), have = waits();
    const want = byItself() && pill && pill.parentElement === list() && stories().length > 1 && Date.now() >= restUntil;
    if (want) {
      for (let n = have.length; n < 6; n++) {
        const w = document.createElement('div');
        w.className = 'feed-tool feed-wait';
        w.setAttribute('aria-hidden', 'true');
        for (let i = 0; i < 4; i++) w.appendChild(document.createElement('i'));
        list().insertBefore(w, pill);
      }
    } else if (have.length) {
      const over = left();
      const clear = () => { if (Date.now() < restUntil || !byItself()) waits().forEach(w => w.remove()); };
      // Lead a reader who is looking at the empty places back to the last story first
      if (over > -0.05) clear();
      else if (!touching) {
        S.scrollerOf(have[0]).scrollBy({ top: over * window.innerHeight, behavior: animate() ? 'smooth' : 'auto' });
        setTimeout(clear, animate() ? 450 : 0);
      } else setTimeout(places, 300);
    }
  };

  // While Google has nothing new: stories from the person's own My feed, marked as such
  let filling = false;
  const used = new Set();
  const fillUp = () => {
    if (filling || !byItself() || opts().fill === false || (Date.now() >= restUntil && Date.now() >= turnAt) || left() > (Date.now() < restUntil ? 3 : 1) || !window.GlassBridge || !window.GlassBridge.fillStories) return;
    filling = true;
    window.GlassBridge.fillStories();
  };
  const ageOf = (at) => { const m = Math.max(1, Math.floor((Date.now() - at) / 60000)); return m < 60 ? m + 'm ago' : m < 1440 ? Math.floor(m / 60) + 'h ago' : Math.floor(m / 1440) + 'd ago'; };
  // One YouTube video differs from another only after the question mark
  const keyOf = u => /youtube\.com\/watch/.test(u) ? u : S.storyKey(u);
  const isNew = s => /^https?:/.test(s.u) && !used.has(keyOf(s.u));
  const mineBox = (s) => {
    used.add(keyOf(s.u));
    const el = (tag, cls, words) => { const e = document.createElement(tag); if (cls) e.className = cls; if (words) e.textContent = words; return e; };
    const box = el('div', 'feed-fill'), a = el('a'), by = el('div', 'feed-fill-by');
    a.href = s.u;
    if (s.i && opts().pictures !== false) {
      const pic = el('div', 'feed-fill-pic'), img = el('img');
      img.alt = ''; img.referrerPolicy = 'no-referrer';
      img.addEventListener('error', () => { if (box.getBoundingClientRect().top > window.innerHeight) pic.remove(); else img.remove(); });
      img.src = s.i;
      pic.appendChild(img);
      a.appendChild(pic);
    }
    a.appendChild(el('h3', '', s.t));
    by.append(el('span', '', s.s), el('span', '', s.dated === false ? '' : ageOf(s.d)), el('span', 'feed-tool feed-from', 'From My feed'));
    box.append(a, by);
    box.setAttribute('data-feed-added', '');
    box.__feedAdded = true;
    box.__feedMine = true;
    return box;
  };
  const fill = (found) => {
    filling = false;
    if (!Array.isArray(found) || !stories().length) return;
    stories().map(s => S.linkIn(s)).filter(Boolean).forEach(l => used.add(S.storyKey(l.url.href)));
    const parts = document.createDocumentFragment();
    found.filter(isNew).slice(0, 8).forEach(s => { parts.appendChild(mineBox(s)); filled++; });
    if (parts.childNodes.length) putLast(parts);
  };

  // ---- one mixed feed: stories from My feed between Discover's --------------------------------

  // They only ever go in below what is on the screen, so nothing moves under the reader's eyes
  let pool = null, poolAsked = 0, mixedAt = '', mixed = 0;
  const mixIn = () => {
    const every = +opts().mix || 0;
    if (!every || !stories().length || !window.GlassBridge || !window.GlassBridge.mixStories) return;
    if (!pool) {
      if (Date.now() - poolAsked > 20000) { poolAsked = Date.now(); window.GlassBridge.mixStories(); }
      return;
    }
    const all = stories(), key = all.length + ' ' + pool.length;
    if (!pool.length || key === mixedAt) return;
    all.map(s => S.linkIn(s)).filter(Boolean).forEach(l => used.add(keyOf(l.url.href)));
    const low = window.innerHeight * 1.1;
    let since = 0;
    for (let i = 0; i < all.length; i++) {
      if (all[i].__feedMine) { since = 0; continue; }
      // One that came in earlier is counted from both sides
      if (++since < every || all.slice(i + 1, i + every).some(x => x.__feedMine)) continue;
      const r = all[i].getBoundingClientRect();
      // Not between two that stand beside each other, and not after the last one, where the next batch goes on
      const next = all[i + 1], n = next && next.getBoundingClientRect();
      if (!next || r.bottom < low || r.height < 40 || n.top < r.bottom - 8) continue;
      let s;
      while ((s = pool.shift()) && !(isNew(s) && unread(s)));
      if (!s) break;
      const box = mineBox(s);
      all[i].after(box);
      mixed++;
      since = 0;
    }
    mixedAt = stories().length + ' ' + pool.length;
  };
  const unread = s => !(window.__feedSeen && window.__feedSeen.has(S.styleKey(keyOf(s.u)))) && !(window.__feedHides && window.__feedHides(s));
  const mix = (found) => { pool = Array.isArray(found) ? found : []; mixedAt = ''; mixIn(); };

  // Tell the app which stories were on the screen. It keeps the others for the next time the
  // feed opens, so that those are there at once.
  const told = new Set();
  const tellSeen = () => {
    if (!window.GlassBridge || !window.GlassBridge.seenStories) return;
    const now = stories().filter(s => !s.__feedTold && s.getBoundingClientRect().top < window.innerHeight).map(s => { s.__feedTold = true; const l = S.linkIn(s); return l && S.storyKey(l.url.href); }).filter(k => k && !told.has(k));
    if (now.length) { now.forEach(k => told.add(k)); window.GlassBridge.seenStories(JSON.stringify(now)); }
  };

  // ---- pictures that didn't come ------------------------------------------------------------

  // Near the screen, a picture that failed is asked for again, and one that Google forgot gets the address that stands
  // beside it. Three times at most, and only after it has had its time
  const PATIENCE = [1500, 5000, 20000], blanks = new Set();
  const mend = () => {
    if (opts().pictures === false || document.visibilityState === 'hidden') return;
    const now = Date.now(), h = window.innerHeight;
    let again = false;
    stories().forEach(s => {
      const r = s.getBoundingClientRect();
      if (r.height < 40 || r.bottom < -h / 2 || r.top > h * 1.5) return;
      s.querySelectorAll('img').forEach(i => {
        const at = i.currentSrc || i.src, failed = /^https:/.test(at) && i.complete && !i.naturalWidth;
        const to = failed ? i.src : S.laterAddress(i);
        if (i.closest('.feed-tool') || !failed && (S.hasPicture(i) || !at && !to)) { i.__feedBlank = null; blanks.delete(i); return; }
        const b = i.__feedBlank = i.__feedBlank || { since: now, tries: 0 };
        if (b.tries >= PATIENCE.length) return;
        if (now - b.since >= PATIENCE[b.tries]) {
          if (i.getBoundingClientRect().width > 50) blanks.add(i);
          if (!/^https:/.test(to)) { b.tries = PATIENCE.length; return; }
          if (navigator.onLine !== false) { b.tries++; b.since = now; i.src = to; }
        }
        again = true;
      });
    });
    if (again && !mend.timer) mend.timer = setTimeout(() => { mend.timer = 0; mend(); }, 1000);
  };

  // Load well ahead of the reader, one page after the other, until enough stories wait
  const later = (ms) => { clearTimeout(later.timer); later.timer = setTimeout(check, ms); };
  let ready = 0;
  const check = () => {
    if (window.__glassReadySent) mend();
    // Also for someone who doesn't want more of Discover to load by itself
    if (!byItself() && document.visibilityState !== 'hidden' && window.__glassReadySent) mixIn();
    if (!byItself() || document.visibilityState === 'hidden' || !window.__glassReadySent) return;
    if (!ready) { ready = Date.now(); later(400); return; } // the first stories come first
    if (Date.now() - ready < 400) return;
    places();
    mixIn();
    if (busy) return;
    // On mobile data, only for someone who is reading on
    if (!moved && (opts().metered || opts().ahead === 'less')) return;
    if (Date.now() < restUntil || Date.now() < turnAt) { fillUp(); return; }
    if (left() < wanted()) start(true);
  };
  document.addEventListener('visibilitychange', () => later(300));

  // How fast the reader goes, in screens a second, and whether they got to the empty places
  let from = 0, fromAt = 0;
  document.addEventListener('scroll', e => {
    const t = e.target, at = t === document || !t.clientHeight ? window.scrollY || (document.scrollingElement || document.documentElement).scrollTop : t.scrollTop, now = Date.now();
    if (t !== document && t.clientHeight && t.clientHeight < window.innerHeight * 0.5) return;
    if (now - fromAt > 400) { from = at; fromAt = now; return; }
    if (now - fromAt < 90) return;
    const v = Math.abs(at - from) / window.innerHeight / ((now - fromAt) / 1000);
    from = at; fromAt = now;
    const old = speed * Math.pow(0.5, (now - speedAt) / 20000);
    speed = Math.min(12, Math.max(v, old)); speedAt = now;
  }, { passive: true, capture: true });
  document.addEventListener('scroll', () => {
    moved = true;
    lastMove = Date.now();
    if (!check.timer) check.timer = setTimeout(() => {
      check.timer = 0;
      const met = !!waits().length && left() < 0;
      if (met && !stuck) caught++;
      stuck = met;
      tellSeen();
      check();
    }, 120);
  }, { passive: true, capture: true });

  window.__feedMore = { restyle, start, receive, label, check, fill, mix, left, refresh, keptPage };
  label();
})();
