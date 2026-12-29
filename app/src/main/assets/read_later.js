// The Read later tab: the stories that the person saved. Like My feed, everything in it is only ever text, a link
// or a picture. Removing goes through the same button that saved a story, in feed_tools.js.
(() => {
  if (window.__later) return;
  const opts = () => window.__feedOptions || {};
  const ask = (what, value) => window.GlassBridge && window.GlassBridge.readLater && window.GlassBridge.readLater(what, value || '');
  const el = (tag, cls, text) => {
    const e = document.createElement(tag);
    if (cls) e.className = cls;
    if (text !== undefined) e.textContent = text;
    return e;
  };
  const c = window.__feedShared.colors(!!window.__feedBlack), round = usual => (c.corners < 0 ? usual : c.corners) + 'px';
  const style = el('style');
  style.textContent = `
    body{color:${c.ink};font:16px/1.4 ${c.font || 'Roboto,system-ui,sans-serif'};-webkit-text-size-adjust:none;overflow-wrap:break-word}
    button{font:inherit;color:${c.accent};background:none;border:0;padding:0 6px;margin:0;min-height:44px;font-size:14px;font-weight:600;cursor:pointer;-webkit-tap-highlight-color:transparent}
    button{transition:opacity .16s}button:active{opacity:.55;transition-duration:.04s}.card a{transition:opacity .18s}.card a:active{opacity:.7;transition-duration:.05s}
    #later-top{display:flex;flex-wrap:wrap;align-items:center;padding:4px 16px}
    #later-top button{white-space:nowrap}#later-top span{flex:1;white-space:nowrap;color:${c.soft};font-size:13px}
    #later-end{padding:32px 24px;text-align:center;color:${c.soft};font-size:14px}
    .card{position:relative;padding:0 0 12px;margin:0 0 4px;border-bottom:1px solid ${c.line}}
    .card a{display:flex;flex-direction:row-reverse;align-items:flex-start;color:inherit;text-decoration:none;-webkit-tap-highlight-color:transparent}
    .card img{flex:0 0 104px;width:104px;height:104px;object-fit:cover;border-radius:${c.corners < 0 ? 12 : Math.min(c.corners, 16)}px;margin:12px 16px 0 0;background:${c.card}}
    .card h3{flex:1;min-width:0;margin:0;padding:12px 16px 0;font-size:17px;line-height:1.35;font-weight:500}
    .card.opened h3{color:${c.soft}}
    .meta{height:28px;line-height:28px;padding:6px ${108 + (opts().queue ? 40 : 0)}px 0 16px;color:${c.soft};font-size:13px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
    ${window.__feedShared.shapeCss(c)}
    .card.poster a{display:block}.card.poster .pic{overflow:hidden}.card.poster .pic img{display:block;width:100%;height:100%;margin:0;border-radius:0}
    ${c.tone ? `.card img{filter:${c.tone === 'grey' ? 'grayscale(1)' : 'brightness(.78)'}}` : ''}
  `;
  document.head.appendChild(style);
  const finder = el('div');
  const look = el('button', '', 'Search');
  look.type = 'button';
  look.addEventListener('click', () => window.__search.toggle());
  const top = el('div'), count = el('span'), clear = el('button', '', 'Remove read'), list = el('div'), end = el('div');
  top.id = 'later-top'; list.id = 'later-list'; end.id = 'later-end';
  clear.type = 'button';
  // Asks once more in the same place, since this one takes away several at once
  let sure = 0;
  clear.addEventListener('click', () => {
    const n = data.filter(s => s.opened).length;
    if (Date.now() - sure > 4000) {
      sure = Date.now();
      clear.textContent = `Tap again to remove ${n}`;
      setTimeout(() => { clear.textContent = 'Remove read'; }, 4000);
      return;
    }
    sure = 0;
    ask('clear');
  });
  const radio = el('button', '', 'My radio');
  radio.type = 'button';
  radio.addEventListener('click', () => window.GlassBridge.radio());
  const marks = opts().marks && window.GlassBridge && window.GlassBridge.marks ? el('button', '', 'Highlights') : null;
  if (marks) { marks.type = 'button'; marks.addEventListener('click', () => window.GlassBridge.marks()); }
  top.append(count, clear, ...(opts().radio && window.GlassBridge && window.GlassBridge.radio ? [radio] : []), ...(marks ? [marks] : []), look);
  document.body.append(top, finder, list, end);

  let found = null; // what a search found, or null
  const shown = () => found || data;
  let data = [], drawn = 0, ready = false, gone = 0;
  const card = (s) => {
    const box = el('article', 'card' + (s.opened ? ' opened' : '')), a = el('a');
    a.href = s.u;
    if (s.i && opts().pictures !== false) {
      const img = el('img');
      img.alt = ''; img.loading = 'lazy'; img.decoding = 'async'; img.referrerPolicy = 'no-referrer';
      img.src = s.i;
      if (c.shape === 'big') {
        const pic = el('div', 'pic');
        pic.append(img);
        a.append(pic);
        box.classList.add('poster');
        img.addEventListener('error', () => { pic.remove(); box.classList.remove('poster'); });
      } else {
        img.addEventListener('error', () => img.remove());
        a.append(img);
      }
      if (c.shape === 'glass') box.style.setProperty('--pic', window.__feedShared.cssUrl(s.i));
    }
    const name = el('h3');
    name.append(el('span', '', s.t));
    a.append(name);
    window.__search.dress(a, name.firstChild, s);
    let host = '';
    try { host = new URL(s.u).hostname.replace(/^www\./, ''); } catch (_) {}
    const meta = el('div', 'meta', (s.s || host) + (s.q ? ' · Highlight' : ''));
    if (s.a) meta.append(el('span', '', s.kept ? ' · saved on phone' : ' · will be saved on Wi-Fi'));
    else if (s.kept) meta.append(el('span', '', ' · saved on phone'));
    box.append(a, meta);
    return box;
  };
  const more = () => {
    const next = shown().slice(drawn, drawn + 30);
    drawn += next.length;
    list.append(...next.map(card));
  };
  const words = () => {
    const left = data.length - gone;
    count.textContent = left ? `${left} saved` : '';
    clear.style.display = data.some(s => s.opened) ? '' : 'none';
    end.textContent = left ? '' : 'Nothing saved yet. Tap the bookmark on any story to save it here.';
    end.style.display = left || found ? 'none' : '';
  };
  const draw = (upTo) => {
    drawn = 0;
    list.textContent = '';
    window.__feedList = list;
    while (drawn < Math.min(upTo, shown().length)) more();
  };
  window.__search.into(finder, stories => {
    found = stories;
    words();
    draw(30);
    if (window.__feedToolsRun) window.__feedToolsRun();
  });
  const show = (now) => {
    const key = x => JSON.stringify(x);
    const same = key(now) === key(data) && ready;
    data = now; gone = 0;
    words();
    if (!same && !found) draw(Math.max(30, drawn));
    if (window.__feedToolsRun) window.__feedToolsRun();
    if (!ready) {
      ready = true;
      // Drawn again for another look or text size: back to where the reader was
      if (window.__feedPlace) {
        const page = document.scrollingElement || document.documentElement, y = window.__feedPlace / (window.devicePixelRatio || 1);
        for (let before = -1; page.scrollHeight < y + window.innerHeight && drawn !== before;) { before = drawn; more(); }
        page.scrollTop = y;
        window.__feedPlace = 0;
      }
      requestAnimationFrame(() => requestAnimationFrame(() => console.log('[GlassDiscover] READY')));
    }
  };
  window.addEventListener('scroll', () => {
    const page = document.scrollingElement || document.documentElement;
    if (page.scrollTop + window.innerHeight * 4 > page.scrollHeight) more();
  }, { passive: true });
  window.__later = { show, changed: by => { gone = Math.max(0, gone - by); words(); } };
})();
