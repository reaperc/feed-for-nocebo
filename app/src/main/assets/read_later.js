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
    #later-note{padding:0 16px 8px;color:${c.soft};font-size:13px}
    #later-end{padding:32px 24px;text-align:center;color:${c.soft};font-size:14px}
    .card{position:relative;padding:0 0 12px;margin:0 0 4px;border-bottom:1px solid ${c.line}}
    .card a{display:flex;flex-direction:row-reverse;align-items:flex-start;color:inherit;text-decoration:none;-webkit-tap-highlight-color:transparent}
    .card img{flex:0 0 104px;width:104px;height:104px;object-fit:cover;border-radius:${c.corners < 0 ? 12 : Math.min(c.corners, 16)}px;margin:12px 16px 0 0;background:${c.card}}
    .card h3{flex:1;min-width:0;margin:0;padding:12px 16px 0;font-size:17px;line-height:1.35;font-weight:500}
    .card.opened h3{color:${c.soft}}
    .meta{height:28px;line-height:28px;padding:6px ${8 + 40 * [opts().share !== false, opts().hideButton !== false, opts().save !== false, opts().queue, opts().folders].filter(Boolean).length}px 0 16px;color:${c.soft};font-size:13px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
    #later-folders{display:none;flex-wrap:wrap;gap:8px;padding:2px 16px 10px}
    #later-folders button,#later-sheet .choice{min-height:38px;padding:0 13px;border:1px solid ${c.soft};border-radius:${c.corners < 0 ? 999 : c.corners}px;color:inherit;font-size:13px;max-width:100%;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
    #later-folders [aria-pressed="true"],#later-sheet [aria-pressed="true"]{background:${c.accent};color:${c.onAccent};border-color:${c.accent}}
    #later-folders button.plain{border-color:transparent;color:${c.accent};padding:0 6px}
    #later-dim{position:fixed;inset:0;z-index:9990;background:rgba(0,0,0,.6)}
    #later-sheet{position:fixed;z-index:9991;left:12px;right:12px;top:calc(12px + var(--later-top,56px));max-height:62vh;overflow:auto;box-sizing:border-box;padding:16px;border:1px solid ${c.line};border-radius:${round(20)};background:${c.card};color:${c.ink}}
    #later-sheet h2{margin:0 0 4px;font-size:17px;line-height:1.35;font-weight:600}#later-sheet p{margin:0 0 12px;color:${c.soft};font-size:13px;display:-webkit-box;-webkit-box-orient:vertical;-webkit-line-clamp:2;overflow:hidden}
    #later-sheet .all{display:flex;flex-wrap:wrap;gap:8px;margin:0 0 12px}#later-sheet .line{display:flex;gap:8px;align-items:center}
    #later-sheet input{flex:1;min-width:0;min-height:44px;box-sizing:border-box;padding:0 12px;border:1px solid ${c.soft};border-radius:12px;background:transparent;color:inherit;font:inherit;outline:none}#later-sheet input:focus{border-color:${c.accent}}#later-sheet input::placeholder{color:${c.soft};opacity:1}
    #later-sheet .low{display:flex;justify-content:flex-end;margin:8px 0 -6px}#later-sheet .why{color:${c.ink};margin:8px 0 0}#later-sheet .why+.all{margin-top:14px}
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
    const n = mine().filter(s => s.opened).length;
    if (Date.now() - sure > 4000) {
      sure = Date.now();
      clear.textContent = `Tap again to remove ${n}`;
      setTimeout(() => { clear.textContent = 'Remove read'; }, 4000);
      return;
    }
    sure = 0;
    ask('clear', at === null ? '' : JSON.stringify({ f: at }));
  });
  const radio = el('button', '', 'My radio');
  radio.type = 'button';
  radio.addEventListener('click', () => window.GlassBridge.radio());
  const note = el('div', '', opts().laterClean ? `Stories you’ve read leave ${opts().laterClean === 7 ? 'a week' : 'a month'} later.` : '');
  note.id = 'later-note';
  const marks = opts().marks && window.GlassBridge && window.GlassBridge.marks ? el('button', '', 'Highlights') : null;
  if (marks) { marks.type = 'button'; marks.addEventListener('click', () => window.GlassBridge.marks()); }
  const maker = opts().book ? el('button', '', 'E-book') : null;
  if (maker) { maker.type = 'button'; maker.addEventListener('click', () => bookBox()); }
  top.append(count, clear, ...(opts().radio && window.GlassBridge && window.GlassBridge.radio ? [radio] : []), ...(marks ? [marks] : []), ...(maker ? [maker] : []), look);
  const chips = el('div');
  chips.id = 'later-folders';
  document.body.append(top, finder, chips, note, list, end);

  let found = null; // what a search found, or null
  let data = [], folders = [], at = null, last = null, drawn = 0, ready = false, gone = 0; // at: the open folder, or null for all of them
  const mine = () => at === null ? data : data.filter(s => (s.f || '') === at);
  const shown = () => found || mine();

  // ---- folders ---------------------------------------------------------------------------

  let sheet = null;
  const shut = () => { if (sheet) sheet.forEach(e => e.remove()); sheet = null; };
  const press = (text, cls, act) => {
    const b = el('button', cls, text);
    b.type = 'button';
    b.addEventListener('click', act);
    return b;
  };
  // A box over the page with a title, and what [fill] puts in it. At the top, where the keyboard doesn't cover it
  const box = (title, note, fill) => {
    shut();
    const dim = el('div'), it = el('div');
    dim.id = 'later-dim'; it.id = 'later-sheet';
    dim.className = it.className = 'feed-tool';
    it.style.setProperty('--later-top', Math.round((window.__feedBarPx || 0) / (window.devicePixelRatio || 1)) + 'px');
    it.setAttribute('role', 'dialog');
    it.setAttribute('aria-label', title);
    dim.addEventListener('click', shut);
    it.append(el('h2', '', title));
    if (note) it.append(el('p', '', note));
    sheet = [dim, it];
    const field = fill(it);
    document.body.append(dim, it);
    if (field) field.focus();
  };
  const taken = name => folders.some(f => f.toLowerCase() === name.toLowerCase());
  // [then] gets the name, or this says why it can't be one
  const nameLine = (it, now, word, then) => {
    const line = el('div', 'line'), field = el('input'), why = el('div', 'why');
    field.type = 'text'; field.maxLength = 40; field.value = now; field.placeholder = 'Folder name'; field.autocomplete = 'off';
    field.setAttribute('aria-label', 'Folder name'); field.setAttribute('enterkeyhint', 'done');
    const go = () => {
      const name = field.value.replace(/\s+/g, ' ').trim();
      why.textContent = !name ? 'Type a name first.' : taken(name) && name !== now ? 'You already have a folder with that name.' : folders.length >= 30 && !now ? 'You have 30 folders, and that\'s the most.' : '';
      if (!why.textContent) { shut(); then(name); }
    };
    field.addEventListener('keydown', e => { if (e.key === 'Enter') go(); });
    line.append(field, press(word, '', go));
    it.append(line, why);
    return field;
  };
  const low = it => { const l = el('div', 'low'); l.append(press('Cancel', '', shut)); it.append(l); };
  const newFolder = () => box('New folder', '', it => { const f = nameLine(it, '', 'Create', name => { at = name; ask('addFolder', JSON.stringify({ f: name })); }); low(it); return f; });
  const rename = () => box('Rename folder', '', it => { const was = at, f = nameLine(it, was, 'Rename', name => { at = name; ask('renameFolder', JSON.stringify({ f: was, n: name })); }); low(it); return f; });
  const remove = () => box(`Delete “${at}”?`, 'The stories in it stay in Read later.', it => {
    const was = at, l = el('div', 'low');
    l.append(press('Cancel', '', shut), press('Delete folder', '', () => { shut(); at = null; ask('removeFolder', JSON.stringify({ f: was })); }));
    it.append(l);
  });
  const storyOf = url => data.find(s => s.u === url || s.g === url);
  const pick = url => {
    const s = storyOf(url);
    if (!s) return;
    const move = f => { shut(); ask('move', JSON.stringify({ u: s.u, f })); };
    box('Move to a folder', s.t, it => {
      const all = el('div', 'all');
      ['', ...folders].forEach(f => {
        const b = press(f || 'No folder', 'choice', () => move(f));
        b.setAttribute('aria-pressed', (s.f || '') === f);
        all.append(b);
      });
      if (folders.length) it.append(all);
      nameLine(it, '', folders.length ? 'New folder' : 'Create', move);
      low(it);
    });
  };
  // ---- an e-book of them ------------------------------------------------------------------

  // Which ones, and whether their pictures come along, stays as it was picked until the page is made again
  let fresh = false, pics = true, making = false;
  const many = (n, one, more) => n === 1 ? '1 ' + one : n + ' ' + more;
  const bookBox = () => {
    if (making) return;
    const all = mine().length, unread = mine().filter(s => !s.opened).length;
    if (!all) return;
    if (!unread || unread === all) fresh = false;
    box(at === null ? 'Make an e-book' : `Make an e-book of “${at}”`, '', it => {
      it.append(el('div', 'why', 'One EPUB file for an e-reader or a book app. Stories for subscribers, and stories from sites that ask for no copies, are left out.'));
      const which = el('div', 'all'), with_ = el('div', 'all');
      const choice = (into, text, on, act) => { const b = press(text, 'choice', () => { act(); bookBox(); }); b.setAttribute('aria-pressed', on); into.append(b); };
      if (unread && unread !== all) { choice(which, `All ${all}`, !fresh, () => { fresh = false; }); choice(which, `Only the ${unread} unread`, fresh, () => { fresh = true; }); it.append(which); }
      choice(with_, 'With pictures', pics, () => { pics = true; }); choice(with_, 'Only words', !pics, () => { pics = false; });
      it.append(with_);
      const l = el('div', 'low');
      l.append(press('Cancel', '', shut), press('Make it', '', () => {
        making = true;
        bookStep({ step: 'go', n: 0, of: fresh ? unread : all });
        ask('book', JSON.stringify({ ...(at === null ? {} : { f: at }), new: fresh, pics }));
      }));
      it.append(l);
    });
  };
  const leftOut = o => {
    if (!o) return '';
    const parts = [o.paid && `${o.paid} for subscribers`, o.closed && `${o.closed} from sites that ask for no copies`, o.sound && many(o.sound, 'video or podcast', 'videos or podcasts'), o.lost && `${o.lost} that couldn’t be opened`].filter(Boolean);
    const n = o.paid + o.closed + o.sound + o.lost;
    return n ? `${n} left out: ${parts.join(', ')}.` : '';
  };
  const bookStep = b => {
    if (b.step === 'go') {
      if (!making) return;
      // Only the words change while it works
      const now = document.getElementById('later-book'), words = b.n ? `Story ${b.n} of ${b.of}…` : 'Starting…';
      if (now) { now.textContent = words; return; }
      return box('Making your e-book', '', it => {
        const at = el('div', 'why', words), l = el('div', 'low');
        at.id = 'later-book';
        at.setAttribute('role', 'status');
        l.append(press('Stop', '', () => { making = false; ask('bookStop'); shut(); }));
        it.append(at, l);
      });
    }
    making = false;
    if (b.step === 'stopped') return shut();
    const out = leftOut(b.out), l = el('div', 'low');
    if (b.step === 'done') {
      return box('Your e-book is ready', '', it => {
        it.append(el('div', 'why', `“${b.name}” is in your Downloads, with ${many(b.n, 'story', 'stories')}.`));
        if (out) it.append(el('div', 'why', out));
        l.append(press('Close', '', shut), press('Open', '', () => { shut(); ask('bookOpen'); }), press('Share', '', () => { shut(); ask('bookSend'); }));
        it.append(l);
      });
    }
    const says = { none: ['Nothing to put in a book', out || 'None of these stories could be used.'], noapp: ['No app for e-books', 'Your phone has no app that opens EPUB files. The file is in your Downloads.'] }[b.step] || ['That didn’t work', 'The e-book couldn’t be saved. Check that your phone has room, and try again.'];
    box(says[0], '', it => { it.append(el('div', 'why', says[1])); l.append(press('Close', '', shut)); it.append(l); });
  };

  const drawChips = () => {
    if (at !== null && !folders.includes(at)) at = null;
    chips.textContent = '';
    const on = opts().folders && !found && (data.length > 0 || folders.length > 0);
    chips.style.display = on ? 'flex' : 'none';
    if (!on) return;
    const to = f => () => { at = last = f; gone = 0; draw(30); words(); drawChips(); if (window.__feedToolsRun) window.__feedToolsRun(); };
    const chip = (text, f) => { const b = press(text, '', to(f)); b.setAttribute('aria-pressed', at === f); return b; };
    if (folders.length) chips.append(chip('All', null), ...folders.map(f => chip(`${f} ${data.filter(s => s.f === f).length}`, f)));
    chips.append(press('New folder', 'plain', newFolder));
    if (at !== null) chips.append(press('Rename', 'plain', rename), press('Delete', 'plain', remove));
  };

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
    const meta = el('div', 'meta', (s.s || host) + (s.q ? ' · Highlight' : '') + (opts().folders && s.f && at === null ? ' · ' + s.f : ''));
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
    const left = mine().length - gone;
    count.textContent = left ? `${left} saved` : '';
    clear.style.display = mine().some(s => s.opened) ? '' : 'none';
    if (maker) maker.style.display = left ? '' : 'none';
    note.style.display = opts().laterClean && !found && mine().some(s => s.opened) ? '' : 'none';
    end.textContent = left ? '' : at !== null ? 'This folder is empty. Tap the folder button on a saved story to move it here.' : 'Nothing saved yet. Tap the bookmark on any story to save it here.';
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
    drawChips();
    words();
    draw(30);
    if (window.__feedToolsRun) window.__feedToolsRun();
  });
  const show = (now, named) => {
    const key = x => JSON.stringify(x), was = at;
    const alike = key(now) === key(data) && key(named || []) === key(folders) && ready;
    data = now; folders = named || []; gone = 0;
    drawChips();
    // A folder that was just made or left has its own list
    const same = alike && was === at && at === last;
    last = at;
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
  window.__later = { show, pick, book: bookStep, folderOf: url => { const s = storyOf(url); return s && s.f || ''; }, changed: by => { gone = Math.max(0, gone - by); words(); } };
})();
