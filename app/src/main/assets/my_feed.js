// The My feed tab. Everything a site sent arrives here as plain data, and only ever becomes text, a
// link or a picture: nothing in it can run.
(() => {
  if (window.__mine) return;
  const opts = () => window.__feedOptions || {};
  const dark = !!window.__feedBlack;
  const ask = (what, value) => window.GlassBridge && window.GlassBridge.myFeed && window.GlassBridge.myFeed(what, value || '');
  const el = (tag, cls, text) => {
    const e = document.createElement(tag);
    if (cls) e.className = cls;
    if (text !== undefined) e.textContent = text;
    return e;
  };
  const btn = (cls, text, press) => {
    const b = el('button', cls, text);
    b.type = 'button';
    b.addEventListener('click', press);
    return b;
  };

  const c = window.__feedShared.colors(dark), round = usual => (c.corners < 0 ? usual : c.corners) + 'px';
  const style = el('style');
  style.textContent = `
    body{color:${c.ink};font:16px/1.4 ${c.font || 'Roboto,system-ui,sans-serif'};-webkit-text-size-adjust:none;overflow-wrap:break-word}
    button,input{font:inherit;color:inherit}
    button{background:none;border:0;padding:0;margin:0;cursor:pointer;-webkit-tap-highlight-color:transparent}
    #mine-top{padding:8px 16px 4px}
    .box{background:${c.card};border-radius:${round(16)};padding:14px 16px;margin-bottom:10px}
    .row{display:flex;align-items:center;gap:8px}
    .grow{flex:1;min-width:0}
    .soft{color:${c.soft};font-size:13px}
    .link{color:${c.accent};font-size:14px;font-weight:600;min-height:44px;padding:0 6px;flex:0 0 auto}
    .pill{border:1px solid ${c.line};border-radius:${c.corners < 0 ? 999 : c.corners}px;padding:0 14px;min-height:40px;font-size:14px;font-weight:600;flex:0 0 auto}
    .now{font-size:34px;line-height:1.1}
    .sky{font-size:32px;line-height:1.1}
    .row.wrap{flex-wrap:wrap;gap:0 8px;margin:0 -6px}
    #mine-top>.link{margin-left:-6px}
    .hours{display:flex;justify-content:space-between;margin-top:12px;text-align:center;font-size:13px}
    .day{display:flex;align-items:center;min-height:34px;font-size:14px}
    .day>*{flex:1}.day>:last-child{text-align:right}
    form{display:flex;gap:8px;margin-top:8px}
    input{flex:1;min-width:0;background:transparent;border:1px solid ${c.soft};border-radius:12px;padding:0 12px;min-height:44px;outline:none}
    input:focus{border-color:${c.accent}}
    input::placeholder{color:${c.soft};opacity:1}
    .site{display:flex;align-items:center;min-height:48px;border-top:1px solid ${c.line}}
    .site>button:first-child{flex:1;text-align:left;min-height:48px;min-width:0}
    .card{position:relative;padding:0 0 12px;margin:0 0 8px;border-bottom:1px solid ${c.line}}
    .card a{display:block;color:inherit;text-decoration:none;-webkit-tap-highlight-color:transparent}
    .pic{background:${c.box === 'filled' ? c.page : c.card};aspect-ratio:16/9;overflow:hidden}
    .pic img{display:block;width:100%;height:100%;object-fit:cover}
    .pic.video{position:relative}.pic.video::after{content:'';position:absolute;left:50%;top:50%;width:52px;height:52px;margin:-26px 0 0 -26px;border-radius:50%;background:rgba(0,0,0,.62) url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 24 24' fill='%23fff'%3E%3Cpath d='M9 6.5v11l9-5.5z'/%3E%3C/svg%3E") center/30px no-repeat}
    .meta .sound{font-size:13px;min-height:34px;margin:-6px 0;padding:0 10px}
    #mine-views{display:flex;flex-wrap:wrap;gap:8px;padding:2px 0 8px}
    #mine-views .on{background:${c.accent};color:${c.onAccent};border-color:${c.accent}}
    .groups{display:flex;flex-wrap:wrap;gap:8px;padding:4px 0 12px}.groups form{flex:1 1 100%;margin-top:0}
    #mine-ideas{display:flex;flex-wrap:wrap;gap:8px;margin-top:10px}
    button{transition:opacity .16s}button:active{opacity:.55;transition-duration:.04s}
    .card a{transition:opacity .18s}.card a:active{opacity:.7;transition-duration:.05s}
    .late img{opacity:0}.soon img{transition:opacity .22s}
    .card h3{margin:0;padding:12px 16px 0;font-size:18px;line-height:1.35;font-weight:500}
    .meta{display:flex;gap:6px;height:28px;align-items:center;padding:6px ${36 + 40 * [opts().share, opts().hideButton, opts().save].filter(x => x !== false).length}px 0 16px;color:${c.soft};font-size:13px;white-space:nowrap;overflow:hidden}
    .meta span:first-child{overflow:hidden;text-overflow:ellipsis}
    .pic.sound{position:relative}.pic.sound::after{content:'';position:absolute;right:6px;bottom:6px;width:36px;height:36px;border-radius:50%;background:rgba(0,0,0,.66) url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 24 24' fill='%23fff'%3E%3Cpath d='M9 6.5v11l9-5.5z'/%3E%3C/svg%3E") center/22px no-repeat}
    .pic.whole{background:#fff;aspect-ratio:auto;height:52vw}.pic.whole img{object-fit:contain}.cap{padding:6px 16px 0;color:${c.soft};font-size:14px}
    .site.many{flex-wrap:wrap}.site.many>button:first-child{flex-basis:100%}
    .card.little a{display:flex;flex-direction:row-reverse;align-items:flex-start}
    .card.little .pic{flex:0 0 104px;aspect-ratio:1;border-radius:12px;margin:12px 16px 0 0}
    .card.little h3{flex:1}
    #mine-new{position:fixed;left:50%;bottom:calc(20px + var(--feed-low,0px));transform:translateX(-50%);z-index:9;background:${c.accent};color:${c.onAccent};border-radius:999px;padding:0 20px;min-height:44px;font-weight:600;font-size:14px}
    ${c.corners < 0 ? '' : `.card:not(.little) .pic{border-radius:${c.box === 'filled' ? 0 : c.corners}px}.card.little .pic{border-radius:${Math.min(c.corners, 16)}px}`}
    ${window.__feedShared.shapeCss(c)}
    ${c.tone ? `.pic img{filter:${c.tone === 'grey' ? 'grayscale(1)' : 'brightness(.78)'}}` : ''}
    .wait{display:flex;align-items:center;gap:14px;width:100%;text-align:left;min-height:48px}.wait+.wait{border-top:1px solid ${c.line}}.wait b{font-size:24px;min-width:52px;text-align:center;color:${c.accent};font-weight:600}
    .month{display:grid;grid-template-columns:repeat(7,1fr);gap:2px;margin:6px 0;text-align:center}.month button{min-height:40px;border-radius:999px}.month .on{background:${c.accent};color:${c.onAccent}}.month .now{outline:1px solid ${c.soft};font-size:inherit;line-height:inherit}
    .sum{display:flex;flex-wrap:wrap;gap:12px 22px;margin:10px 0}.sum b{display:block;font-size:26px;line-height:1.15;color:${c.accent};font-weight:600}
    #mine-day{background:${c.card};border-radius:${round(16)};margin-bottom:10px;overflow:hidden}#mine-day a{display:block;color:inherit;text-decoration:none;-webkit-tap-highlight-color:transparent}
    #mine-day img{display:block;width:100%;aspect-ratio:4/3;object-fit:cover;background:${c.page}}
    #mine-day .in{padding:12px 16px}#mine-day .in+.in{border-top:1px solid ${c.line}}#mine-day .big{font-size:17px;line-height:1.35;font-weight:500;margin:2px 0}
    #mine-end{padding:16px;text-align:center}
    @keyframes mine-rise{from{opacity:0;transform:translateY(28px)}}
    .rise{animation:mine-rise .4s cubic-bezier(.2,.9,.25,1.1) both}
  `;
  document.head.appendChild(style);

  const top = el('div'); top.id = 'mine-top';
  const sky = el('div'), day = el('div'), counts = el('div'), recap = el('div'), tools = el('div'), list = el('div'), end = el('div', 'soft');
  list.id = 'mine-list'; end.id = 'mine-end';
  top.append(sky, counts, recap, day, tools);
  document.body.append(top, list, end);

  let data = { sites: [], stories: [], weather: null }, only = null, view = '', drawn = 0, drawnKey = null, waiting = null;
  const say = (where, text) => { where.textContent = text; where.style.display = text ? '' : 'none'; };

  // A box with one line to type in
  const form = (hint, button, send) => {
    const f = el('form'), i = el('input');
    i.type = 'text'; i.placeholder = hint; i.autocapitalize = 'none'; i.autocomplete = 'off'; i.spellcheck = false;
    i.setAttribute('aria-label', hint);
    const go = btn('pill', button, () => {});
    go.type = 'submit';
    f.append(i, go);
    f.addEventListener('submit', e => {
      e.preventDefault();
      if (!i.value.trim()) return;
      i.blur();
      send(i.value.trim());
    });
    f.field = i;
    return f;
  };

  // ---- weather ---------------------------------------------------------------------------

  const SKY = [
    [[0], '☀️', 'Clear'], [[1], '🌤️', 'Mostly clear'], [[2], '⛅', 'Partly cloudy'], [[3], '☁️', 'Cloudy'], [[45, 48], '🌫️', 'Fog'],
    [[51, 53, 55], '🌦️', 'Drizzle'], [[56, 57, 66, 67], '🌧️', 'Freezing rain'], [[61, 63, 80, 81], '🌧️', 'Rain'], [[65, 82], '🌧️', 'Heavy rain'],
    [[71, 73, 77, 85], '🌨️', 'Snow'], [[75, 86], '❄️', 'Heavy snow'], [[95, 96, 97, 99], '⛈️', 'Thunderstorm']
  ];
  const look = (code, day) => {
    const s = SKY.find(x => x[0].includes(code)) || [[], '', ''];
    return { icon: day === 0 && code < 3 ? '🌙' : s[1], name: s[2] };
  };
  let open = false, skyForm = null;
  const drawSky = () => {
    if (skyForm) return; // not while the person picks a town
    const w = data.weather;
    sky.textContent = '';
    if (!w) {
      sky.append(btn('link', '+ Weather for your town', townForm));
      return;
    }
    const box = el('div', 'box'), d = w.data;
    const deg = t => (typeof t === 'number' ? Math.round(w.f ? t * 9 / 5 + 32 : t) + '°' : '–');
    const head = btn('row', undefined, () => { open = !open; drawSky(); });
    head.style.width = '100%'; head.style.textAlign = 'left';
    head.setAttribute('aria-expanded', open);
    if (!d) {
      head.append(el('span', 'grow', w.town), el('span', 'soft', 'No weather right now'));
      box.append(head);
    } else {
      const now = look(d.current.weather_code, d.current.is_day), day = d.daily || {};
      const words = el('div', 'grow');
      words.append(el('div', '', w.town), el('div', 'soft', [now.name, `feels like ${deg(d.current.apparent_temperature)}`].filter(Boolean).join(' · ')),
        el('div', 'soft', `High ${deg((day.temperature_2m_max || [])[0])} · Low ${deg((day.temperature_2m_min || [])[0])} · Rain ${((day.precipitation_probability_max || [])[0]) ?? '–'}%`));
      head.append(el('div', 'sky', now.icon), words, el('div', 'now', deg(d.current.temperature_2m)));
      box.append(head);
      if (open) {
        const h = d.hourly || {}, times = h.time || [], from = Math.max(0, times.findIndex(t => t > d.current.time));
        const hours = el('div', 'hours');
        for (let i = from, n = 0; i < times.length && n < 6; i += 3, n++) {
          const col = el('div');
          col.append(el('div', 'soft', clock(times[i])), el('div', '', look(h.weather_code[i], (h.is_day || [])[i]).icon), el('div', '', deg(h.temperature_2m[i])), el('div', 'soft', `${(h.precipitation_probability || [])[i] ?? '–'}%`));
          hours.append(col);
        }
        box.append(hours, el('div', 'soft'));
        (day.time || []).slice(1).forEach((t, k) => {
          const row = el('div', 'day'), n = k + 1;
          const [y, m, dd] = t.split('-').map(Number);
          row.append(el('span', '', new Date(y, m - 1, dd).toLocaleDateString(undefined, { weekday: 'short', month: 'short', day: 'numeric' })),
            el('span', '', `${look((day.weather_code || [])[n]).icon} ${day.precipitation_probability_max[n] ?? '–'}%`),
            el('span', '', `${deg(day.temperature_2m_max[n])} / ${deg(day.temperature_2m_min[n])}`));
          box.append(row);
        });
      }
    }
    if (open || !d) {
      const row = el('div', 'row');
      const by = el('a', 'soft grow', 'Weather data by Open-Meteo.com');
      by.href = 'https://open-meteo.com/';
      by.style.textDecoration = 'none';
      row.append(by, btn('link', w.f ? '°C' : '°F', () => ask('unit')), btn('link', 'Town', townForm), btn('link', 'Remove', () => { open = false; ask('no_weather'); }));
      box.append(row);
    }
    sky.append(box);
  };
  const clock = (t) => new Date(2000, 0, 1, +t.slice(11, 13)).toLocaleTimeString(undefined, { hour: 'numeric' });
  let townNote;
  const townForm = () => {
    sky.textContent = '';
    skyForm = el('div', 'box');
    const f = form('Town or city', 'Find', name => { say(townNote, 'Looking…'); ask('town', name); });
    townNote = el('div', 'soft');
    skyForm.append(el('div', '', 'Weather for which town?'), f, townNote, btn('link', 'Cancel', () => { skyForm = null; drawSky(); }));
    say(townNote, '');
    sky.append(skyForm);
    f.field.focus();
  };
  const towns = (found) => {
    if (!skyForm) return;
    skyForm.querySelectorAll('.site').forEach(x => x.remove());
    if (found === 'none') { say(townNote, 'No answer. Check your connection and try again.'); return; }
    say(townNote, found.length ? 'Tap yours:' : 'No town with that name. Try it in English, or a bigger town nearby.');
    found.forEach(p => {
      const row = el('div', 'site'), pick = btn('', undefined, () => { say(townNote, 'Getting the weather…'); skyForm.querySelectorAll('.site').forEach(x => x.remove()); ask('place', JSON.stringify(p)); skyForm = null; });
      pick.append(el('div', '', p.name), el('div', 'soft', p.area));
      row.append(pick);
      skyForm.append(row);
    });
  };

  // ---- the card of the day ---------------------------------------------------------------

  let dayDrawn = '', event = 0;
  const drawDay = () => {
    const d = data.daily, now = JSON.stringify([d || null, event]);
    if (now === dayDrawn) return;
    dayDrawn = now;
    day.textContent = '';
    day.id = d ? 'mine-day' : '';
    if (!d) return;
    const link = (u, ...parts) => { const a = el('a'); a.href = u; a.append(...parts); return a; };
    if (d.shot) {
      const words = el('div', 'in');
      words.append(el('div', 'soft', 'NASA’s picture of the day'), el('div', 'big', d.shot.t));
      if (d.shot.by) words.append(el('div', 'soft', (d.shot.own ? 'Picture © ' : 'Picture: ') + d.shot.by));
      const a = link(d.shot.u);
      if (opts().pictures !== false) {
        const img = el('img');
        img.alt = d.shot.t; img.decoding = 'async'; img.referrerPolicy = 'no-referrer';
        img.addEventListener('error', () => img.remove());
        img.src = d.shot.i;
        a.append(img);
      }
      a.append(words);
      day.append(a);
    }
    const f = d.facts.length ? d.facts[event % d.facts.length] : null, foot = el('div', 'in row');
    foot.style.padding = '0 10px 4px 16px';
    if (f) {
      const words = el('div', 'in');
      words.append(el('div', 'soft', `On ${d.date} in ${f.y > 0 ? f.y : -f.y + ' BC'}`), el('div', 'big', f.t));
      day.append(link(f.u, words));
      foot.style.border = '0';
      const by = el('a', 'soft grow', 'Wikipedia, CC BY-SA');
      by.href = 'https://creativecommons.org/licenses/by-sa/4.0/';
      foot.append(by);
      if (d.facts.length > 1) foot.append(btn('link', 'Another', () => { event++; drawDay(); }));
    } else foot.append(el('span', 'grow'));
    foot.append(btn('link', 'Hide today', () => { ask('daily_away'); data.daily = null; drawDay(); }));
    day.append(foot);
  };

  // ---- days until something ----------------------------------------------------------------

  let editing = null, countsDrawn = '';
  const two = n => String(n).padStart(2, '0'), iso = d => `${d.getFullYear()}-${two(d.getMonth() + 1)}-${two(d.getDate())}`;
  const dayOf = s => { const [y, m, d] = s.split('-').map(Number); return new Date(y, m - 1, d); };
  const today = () => { const n = new Date(); return new Date(n.getFullYear(), n.getMonth(), n.getDate()); };
  // One that comes every year moves on to the next time. February 29 falls on March 1 in most years
  const nextOf = k => { const d = dayOf(k.date), t = today(); if (k.yearly) while (d < t) { const w = dayOf(k.date); d.setTime(new Date(Math.max(d.getFullYear() + 1, t.getFullYear()), w.getMonth(), w.getDate()).getTime()); } return d; };
  const daysTo = d => Math.round((d - today()) / 864e5);
  const shortDay = d => d.toLocaleDateString(undefined, { weekday: 'short', month: 'short', day: 'numeric', year: 'numeric' });
  const drawCounts = () => {
    const all = data.counts, now = JSON.stringify([all || null, iso(today()), !!editing]);
    if (now === countsDrawn || editing && countsDrawn) return; // not while the person writes one
    countsDrawn = now;
    counts.textContent = '';
    if (!all) return;
    if (!all.length) return; // the button for the first one is with the others
    const box = el('div', 'box');
    all.map(k => ({ k, d: nextOf(k) })).sort((a, b) => (daysTo(a.d) < 0) - (daysTo(b.d) < 0) || a.d - b.d).forEach(({ k, d }) => {
      const n = daysTo(d), row = btn('wait', undefined, () => edit(k)), words = el('div', 'grow');
      words.append(el('div', '', k.name), el('div', 'soft', (n === 0 ? 'Today! ' : n === 1 ? 'Tomorrow, ' : n > 0 ? 'days, on ' : n === -1 ? 'Yesterday, ' : 'days ago, on ') + shortDay(d)));
      row.append(el('b', '', n === 0 ? '🎉' : String(Math.abs(n))), words);
      row.setAttribute('aria-label', `${k.name}, ${n === 0 ? 'today' : n > 0 ? n + ' days to go' : -n + ' days ago'}. Change it`);
      if (n < 0) row.style.opacity = '.6';
      box.append(row);
    });
    const add = btn('link', '+ Another countdown', () => edit({}));
    add.style.padding = '0';
    if (all.length < 20) box.append(add);
    counts.append(box);
  };
  const edit = k => {
    editing = { id: k.id || '', name: k.name || '', date: k.date || iso(today()), yearly: !!k.yearly };
    let month = dayOf(editing.date);
    counts.textContent = '';
    const box = el('div', 'box'), field = el('input'), cal = el('div'), foot = el('div', 'row wrap'), note = el('div', 'soft');
    field.type = 'text'; field.maxLength = 60; field.placeholder = 'What are you waiting for?'; field.value = editing.name; field.autocomplete = 'off';
    field.setAttribute('aria-label', 'Name');
    field.style.cssText = 'width:100%;box-sizing:border-box;margin:8px 0';
    const yearly = btn('pill', '', () => { editing.yearly = !editing.yearly; mark(); });
    const mark = () => { yearly.textContent = editing.yearly ? 'Every year' : 'Only once'; yearly.setAttribute('aria-pressed', editing.yearly); };
    // A month of buttons of our own, since a web page's date picker can't open over the home screen
    const draw = () => {
      cal.textContent = '';
      const head = el('div', 'row'), grid = el('div', 'month'), go = by => () => { month = new Date(month.getFullYear(), month.getMonth() + by, 1); draw(); };
      const step = (text, by, name) => { const b = btn('link', text, go(by)); b.setAttribute('aria-label', name); return b; };
      const title = el('div', 'grow', month.toLocaleDateString(undefined, { month: 'long', year: 'numeric' }));
      title.style.textAlign = 'center';
      head.append(step('«', -12, 'A year back'), step('‹', -1, 'The month before'), title, step('›', 1, 'The next month'), step('»', 12, 'A year on'));
      for (let i = 0; i < 7; i++) grid.append(el('div', 'soft', new Date(2026, 1, 1 + i).toLocaleDateString(undefined, { weekday: 'narrow' })));
      const first = new Date(month.getFullYear(), month.getMonth(), 1), many = new Date(month.getFullYear(), month.getMonth() + 1, 0).getDate();
      for (let i = 0; i < first.getDay(); i++) grid.append(el('div'));
      for (let d = 1; d <= many; d++) {
        const at = iso(new Date(month.getFullYear(), month.getMonth(), d)), b = btn(at === editing.date ? 'on' : at === iso(today()) ? 'now' : '', String(d), () => { editing.date = at; draw(); });
        b.setAttribute('aria-pressed', at === editing.date);
        b.setAttribute('aria-label', shortDay(dayOf(at)));
        grid.append(b);
      }
      cal.append(head, grid, el('div', 'soft', shortDay(dayOf(editing.date))));
    };
    const leave = () => { editing = null; countsDrawn = ''; drawCounts(); };
    const keep = btn('pill', 'Save', () => {
      const name = field.value.trim();
      if (!name) { say(note, 'Give it a name first.'); field.focus(); return; }
      const now = { id: editing.id || 'n' + Date.now().toString(36), name, date: editing.date, yearly: editing.yearly };
      data.counts = [...data.counts.filter(x => x.id !== now.id), now];
      ask('count', JSON.stringify(now));
      leave();
    });
    keep.style.borderColor = c.accent;
    foot.style.marginTop = '10px';
    foot.append(yearly, el('span', 'grow'));
    if (editing.id) foot.append(btn('link', 'Remove', () => { const id = editing.id; data.counts = data.counts.filter(x => x.id !== id); ask('count_gone', id); leave(); }));
    foot.append(btn('link', 'Cancel', leave), keep);
    say(note, '');
    mark(); draw();
    box.append(el('div', '', editing.id ? 'Change the countdown' : 'Count down to a day'), field, note, cal, foot);
    counts.append(box);
    if (!editing.id) field.focus();
  };
  // A page that stays open overnight still says the right number
  setInterval(() => { if (data.counts && data.counts.length && !editing && scroller().scrollTop < 80) drawCounts(); }, 60000);

  // ---- what was read this month ------------------------------------------------------------

  let recapOpen = false, recapDrawn = '', sure = 0;
  const month = (r, soFar) => {
    const box = el('div'), sum = el('div', 'sum');
    box.append(el('div', '', soFar ? `${r.month} so far` : `Your ${r.month}`));
    const n = (v, one, more) => { if (!v) return; const d = el('div'); d.append(el('b', '', String(v)), el('span', 'soft', v === 1 ? one : more)); sum.append(d); };
    n(r.story, 'story', 'stories'); n(r.video, 'video', 'videos'); n(r.episode, 'episode', 'episodes'); n(r.saved, 'saved', 'saved'); n(r.days, 'day', 'days');
    const min = Math.round(r.open / 60), lines = [];
    if (min) lines.push(`The feed was open for ${min < 60 ? min + ' min' : Math.floor(min / 60) + ' h ' + min % 60 + ' min'}.`);
    if (r.part) lines.push(`You read most ${r.part === 'night' ? 'at night' : 'in the ' + r.part}.`);
    if (r.sites.length) lines.push('Most opened: ' + r.sites.map(([s, k]) => `${s} (${k})`).join(', ') + '.');
    box.append(sum, ...lines.map(t => el('div', 'soft', t)));
    return box;
  };
  const drawRecap = () => {
    const r = data.recap, now = JSON.stringify([r && (recapOpen || r.fresh) ? r : null, recapOpen, sure]);
    if (now === recapDrawn) return;
    recapDrawn = now;
    recap.textContent = '';
    if (!r || !recapOpen && !r.fresh) return;
    const box = el('div', 'box'), foot = el('div', 'row wrap');
    if (r.last) box.append(month(r.last, false));
    if (recapOpen && r.now) { const m = month(r.now, true); if (r.last) m.style.marginTop = '16px'; box.append(m); }
    if (!r.last && !r.now) box.append(el('div', '', 'Nothing counted yet.'), el('div', 'soft', 'Open a few stories, and this fills up.'));
    foot.append(el('span', 'soft grow', 'Only numbers and site names, only on this phone.'));
    if (recapOpen && (r.last || r.now)) foot.append(btn('link', sure ? 'Clear it all?' : 'Clear', () => {
      if (sure) { clearTimeout(sure); sure = 0; data.recap = { now: null, last: null, fresh: false }; ask('recap_clear'); } else sure = setTimeout(() => { sure = 0; drawRecap(); }, 4000);
      drawRecap();
    }));
    foot.append(btn('link', 'Close', () => { recapOpen = false; if (r.fresh) { r.fresh = false; ask('recap_away'); } drawRecap(); }));
    box.append(foot);
    recap.append(box);
  };

  // ---- sites -----------------------------------------------------------------------------

  const WORDS = {
    OK: '', ALREADY: 'You already have that one.', REDDIT: 'Reddit ended its feeds in November 2026, so it can’t be added.',
    NO_FEED: 'That site has no feed that I could find. If you know the feed’s own address, paste that.',
    NO_CHANNEL: 'YouTube has no channel with that name. Check the spelling, or paste the channel’s link.',
    CHANNEL_UNREADABLE: 'YouTube answered, but not with that channel. Try again later, or paste the channel’s link. Copy Diagnostics says what came back.',
    NO_ANSWER: 'No answer from that site. Check the address and your connection.',
    NOT_AN_ADDRESS: 'Type an address like example.com, or a YouTube channel like @name.', TOO_MANY: 'The list is full. Remove a site first.',
    NO_NEWS: 'No news found for that. Try fewer or other words.',
    BROKE: 'Something went wrong in the app. Copy Diagnostics says what.'
  };
  const note = el('div', 'soft'), adder = el('div', 'box'), bar = el('div', 'row wrap'), names = el('div'), views = el('div');
  views.id = 'mine-views';
  let adding = false, listing = false, moving = null;
  // Everything, only videos, or one of the person's groups. The choice is kept for the next time
  const VIDEOS = '*videos', PODCASTS = '*podcasts';
  const isVideo = u => /^https?:\/\/((www\.|m\.)?youtube\.com\/(watch\?|shorts\/|live\/)|youtu\.be\/)/.test(u);
  const groups = () => [...new Set(data.sites.map(s => s.group).filter(Boolean))].sort((a, b) => a.localeCompare(b));
  const choose = v => { if (found) window.__search.toggle(false); view = v; only = null; say(trouble, ''); ask('view', v); drawTools(); scroller().scrollTop = 0; draw(); };
  const drawViews = () => {
    const all = [['', 'All']], videos = data.stories.filter(s => isVideo(s.u)).length;
    if (videos && videos < data.stories.length) all.push([VIDEOS, 'Videos']);
    const heard = data.stories.filter(s => s.a).length;
    if (heard && heard < data.stories.length) all.push([PODCASTS, 'Podcasts']);
    groups().forEach(g => all.push([g, g]));
    if (view && !all.some(([v]) => v === view)) view = '';
    views.textContent = '';
    views.style.display = all.length > 1 ? '' : 'none';
    all.forEach(([v, name]) => {
      const on = view === v && !only, b = btn(on ? 'pill on' : 'pill', name, () => choose(v));
      b.setAttribute('aria-pressed', on);
      views.append(b);
    });
  };
  // Which group a site is in, below its line in the list
  const groupsFor = s => {
    const box = el('div', 'groups'), put = name => { moving = null; ask('group', JSON.stringify({ id: s.id, name })); };
    groups().forEach(g => { const b = btn('pill', g, () => put(g)); if (g === s.group) b.style.borderColor = c.accent; box.append(b); });
    if (s.group) box.append(btn('pill', 'No group', () => put('')));
    const f = form('New group, like Comics', 'Put here', put);
    f.field.maxLength = 24; f.field.autocapitalize = 'words';
    box.append(f);
    return box;
  };
  const adderForm = form('example.com, @channel, or a link', 'Add', v => { say(note, 'Looking for its feed…'); ask('add', v); });
  adder.append(el('div', '', 'Add a website or a YouTube channel'), el('div', 'soft', 'Its newest stories or videos then show up here.'), adderForm, note);
  const topicNote = el('div', 'soft');
  const topicForm = form('comics, Android, your team', 'Follow', v => { say(topicNote, 'Looking for news…'); ask('topic', v); });
  const topicTitle = el('div', '', 'Or follow a topic');
  topicTitle.style.marginTop = '14px';
  adder.append(topicTitle, el('div', 'soft', 'News about it from many sites, found by Bing News.'), topicForm, topicNote);
  // A show by its name. Only the words that were typed go to Apple's list of podcasts
  const showTitle = el('div', '', 'Or find a podcast'), showNote = el('div', 'soft'), shows = el('div');
  const showForm = form('Name of the show', 'Find', v => { shows.textContent = ''; say(showNote, 'Looking for it…'); ask('podcast', v); });
  showTitle.style.marginTop = '14px';
  adder.append(showTitle, el('div', 'soft', 'Its episodes play right here. Apple’s list of podcasts finds them.'), showForm, showNote, shows);
  say(showNote, '');
  const podcasts = (found) => {
    shows.textContent = '';
    if (found === 'none') { say(showNote, 'No answer. Check your connection and try again.'); return; }
    say(showNote, found.length ? 'Tap yours:' : 'No show with that name.');
    found.forEach(p => {
      const row = el('div', 'site'), pick = btn('', undefined, () => { shows.textContent = ''; say(showNote, `Getting ${p.t}…`); adding = true; ask('add', p.feed); });
      pick.append(el('div', '', p.t), el('div', 'soft', p.by));
      row.append(pick);
      shows.append(row);
    });
  };
  // Only on an empty page. Nothing is followed without a tap
  const ideas = el('div'), chips = el('div'), older = btn('link', '', () => ask('backup'));
  chips.id = 'mine-ideas';
  ['Android', 'Comics', 'Movies', 'Gaming', 'Space', 'Science', 'Soccer', 'Cooking'].forEach(t => {
    const b = btn('pill', t, () => { say(topicNote, `Looking for news about ${t}…`); ask('topic', t); });
    b.setAttribute('aria-label', 'Follow ' + t);
    chips.append(b);
  });
  const ideasTitle = el('div', 'soft', 'Or tap one to start with:');
  ideasTitle.style.marginTop = '14px';
  older.style.padding = '0';
  ideas.append(ideasTitle, chips, older);
  adder.append(ideas);
  const other = btn('link', 'Bring in a list from another reader', () => ask('list'));
  other.style.padding = '0';
  adder.append(other);
  say(topicNote, '');
  say(note, '');
  adder.style.display = 'none'; // until it is known that there are no sites
  tools.append(bar, adder, names, views);
  const trouble = el('div', 'soft');
  say(trouble, '');
  tools.append(trouble);
  // Says at a glance whether a site gives anything, and how long ago it last did
  const holds = (s) => s.count === undefined ? s.host : !s.count ? 'No stories yet' : `${s.count} ${s.host === 'youtube.com' ? 'video' : s.sound ? 'episode' : s.count === 1 ? 'story' : 'storie'}${s.count === 1 ? '' : 's'}, newest ${age({ d: s.newest }) || 'today'}`;
  // Right after adding a site: only its stories, and how many came in
  const arrived = (id) => {
    const site = data.sites.find(s => s.id === id);
    if (!site) return;
    // Added while looking at a group: it goes in that group
    if (view && view[0] !== '*' && !site.group) { site.group = view; ask('group', JSON.stringify({ id, name: view })); }
    only = id; listing = false;
    drawTools();
    scroller().scrollTop = 0;
    draw();
    say(trouble, site.count ? `Added ${site.title}: ${holds(site)}. Tap Show all to see it mixed with your other sites.` : `Added ${site.title}, but it gave no stories right now. They show up here once it does.`);
  };
  const drawTools = () => {
    const empty = !data.sites.length;
    bar.textContent = '';
    bar.append(btn('link', adding && !empty ? 'Close' : '+ Add a site or topic', () => { adding = !adding; say(note, ''); say(topicNote, ''); drawTools(); if (adding || !data.sites.length) adderForm.field.focus(); }));
    bar.append(btn('link', 'Search', () => window.__search.toggle()));
    if (!empty) {
      if (data.counts && !data.counts.length) bar.append(btn('link', '+ Countdown', () => edit({})));
      if (opts().surprise) bar.append(btn('link', 'Surprise me', () => { if (window.__feedSurprise && !window.__feedSurprise()) say(trouble, 'You’ve seen every story here.'); }));
      bar.append(btn('link', listing ? 'Close list' : `My sites (${data.sites.length})`, () => { listing = !listing; drawTools(); }));
      if (only) bar.append(btn('link', 'Show all', () => { only = null; say(trouble, ''); drawTools(); draw(); }));
    }
    drawViews();
    adder.style.display = adding || empty ? '' : 'none';
    ideas.style.display = empty ? '' : 'none';
    older.textContent = data.backup ? `Bring back your backup from ${new Date(data.backup).toLocaleDateString(undefined, { month: 'short', day: 'numeric' })}` : 'Have a backup file? Bring your sites back';
    names.textContent = '';
    if (listing && !empty) {
      const box = el('div', 'box');
      data.sites.forEach(s => {
        const row = el('div', s.canAlert ? 'site many' : 'site');
        const show = btn('', undefined, () => { only = only === s.id ? null : s.id; listing = false; say(trouble, ''); drawTools(); draw(); });
        show.append(el('div', '', s.title), el('div', 'soft', (s.group ? s.group + '. ' : '') + (s.topic ? 'Topic. ' : '') + holds(s)));
        const into = btn('link', 'Group', () => { moving = moving === s.id ? null : s.id; drawTools(); });
        into.setAttribute('aria-label', 'Group for ' + s.title);
        const gone = btn('link', 'Remove', () => { if (only === s.id) only = null; ask('remove', s.id); });
        gone.setAttribute('aria-label', 'Remove ' + s.title);
        row.append(show);
        if (s.canAlert) {
          const bell = btn('link', s.alert ? 'Alerts on' : 'Alerts off', () => ask('alert', JSON.stringify({ id: s.id, on: !s.alert })));
          bell.setAttribute('aria-pressed', !!s.alert);
          bell.setAttribute('aria-label', 'Alerts for ' + s.title);
          if (!s.alert) bell.style.color = c.soft;
          row.append(bell, el('span', 'grow'));
        }
        row.append(into, gone);
        box.append(row);
        if (moving === s.id) box.append(groupsFor(s));
      });
      if (data.recap) {
        const b = btn('link', 'What did I read this month?', () => { recapOpen = true; recapDrawn = ''; listing = false; drawTools(); drawRecap(); scroller().scrollTop = 0; });
        b.style.padding = '0';
        box.append(b);
      }
      names.append(box);
    }
  };

  // ---- stories ---------------------------------------------------------------------------

  const age = (s) => {
    const m = Math.max(0, Math.floor((Date.now() - s.d) / 60000));
    if (s.dated === false) return '';
    return m < 60 ? `${Math.max(1, m)}m ago` : m < 1440 ? `${Math.floor(m / 60)}h ago` : m < 43200 ? `${Math.floor(m / 1440)}d ago` : new Date(s.d).toLocaleDateString();
  };
  const lasts = (s) => {
    const at = (data.heard || {})[s.a], min = n => n < 3600 ? `${Math.max(1, Math.round(n / 60))} min` : `${Math.floor(n / 3600)} h ${Math.round(n % 3600 / 60)} min`;
    if (at === -1) return 'Heard';
    return !s.len ? (at ? 'Started' : '') : at ? min(Math.max(60, s.len - at)) + ' left' : min(s.len);
  };
  const card = (s) => {
    const box = el('article', 'card'), a = el('a');
    a.href = s.u;
    if (s.a) { a.setAttribute('data-sound', ''); box.classList.add('little'); }
    // A video's player covers its picture, and a comic is all picture, so words never lie over those
    const video = opts().videos && isVideo(s.u), poster = c.shape === 'big' && !s.a && !s.w && !s.cap && !video;
    if (c.shape === 'tight' && !s.w) box.classList.add('little');
    if (s.i && opts().pictures !== false) {
      const pic = el('div', 'pic' + (video ? ' video' : s.a ? ' sound' : s.w ? ' whole' : '')), img = el('img');
      img.alt = ''; img.loading = 'lazy'; img.decoding = 'async'; img.referrerPolicy = 'no-referrer';
      const unseen = () => box.getBoundingClientRect().top > window.innerHeight;
      // Only a story that is still below the screen may change its height
      img.addEventListener('error', () => { if (unseen()) { pic.remove(); box.classList.remove('poster'); } else img.remove(); box.style.removeProperty('--pic'); });
      img.addEventListener('load', () => { 
        // A comic gets the height it needs, unless that would move what is being read
        if (s.w) { if (box.getBoundingClientRect().top >= 0 && img.naturalWidth) pic.style.height = Math.min(img.naturalHeight / img.naturalWidth, 3) * 100 + 'vw'; } else if (img.naturalWidth < 300 && unseen()) { box.classList.remove('poster'); box.classList.add('little'); }
      });
      img.src = s.i;
      if (pic.classList.contains('video')) pic.__video = s.u;
      pic.append(img);
      a.append(pic);
      // A picture that takes a moment fades in instead of popping up
      if (opts().animate !== false && !img.complete) {
        pic.classList.add('late', 'soon');
        const there = () => pic.classList.remove('late');
        img.addEventListener('load', there);
        img.addEventListener('error', there);
      }
      if (poster) box.classList.add('poster');
      if (c.shape === 'glass') box.style.setProperty('--pic', window.__feedShared.cssUrl(s.i));
    }
    const name = el('h3');
    name.append(el('span', '', s.t));
    a.append(name);
    if (s.cap) a.append(el('div', 'cap', s.cap));
    const meta = el('div', 'meta'), old = age(s);
    meta.append(el('span', '', s.saved ? `${s.s || 'Read later'}${s.s ? ' · Read later' : ''}` : s.about ? `${s.s} · ${s.about}` : s.s));
    if (old) meta.append(el('span', '', old));
    if (s.a) meta.append(el('span', '', lasts(s)));
    box.append(a, meta);
    return box;
  };
  // ---- videos that start by themselves ---------------------------------------------------
  // The page only says where a video's picture came to rest. The player is a view of its own over that place.
  const auto = (() => {
    const over = new Set(); // played to the end, or can't be played here
    let at = null, told = '', timer = 0, button = null;
    const send = what => { if (what !== told) { told = what; window.GlassBridge.videoAt(what); } };
    const bar = () => (window.__feedBar && window.__feedBar.covers ? window.__feedBar.covers() : 0);
    const inView = (pic, part) => {
      if (!pic.isConnected || pic.closest('.card').style.display === 'none') return false;
      const r = pic.getBoundingClientRect(), high = window.innerHeight;
      if (r.width < 200 || r.height < 200 || r.top < (part < 1 ? (bar() || -r.height) : bar()) - 1) return false;
      return Math.min(r.bottom, high) - Math.max(r.top, 0) >= r.height * part - 1;
    };
    const place = () => {
      const r = at.getBoundingClientRect(), k = window.devicePixelRatio || 1, px = n => Math.round(n * k);
      send(JSON.stringify({ url: at.__video, x: px(r.left + window.scrollX), y: px(r.top + window.scrollY), w: px(r.width), h: px(r.height) }));
    };
    const quiet = () => { if (button) { button.remove(); button = null; } };
    const stop = () => { at = null; quiet(); send(''); };
    const look = () => {
      if (!opts().autoplay || !window.GlassBridge || !window.GlassBridge.videoAt) return;
      if (at && !inView(at, 0.5)) stop();
      if (!at) at = [...list.querySelectorAll('.pic.video')].find(p => !over.has(idOf(p.__video)) && inView(p, 1)) || null;
      if (at) place();
    };
    const idOf = u => (u.match(/(?:v=|shorts\/|live\/|youtu\.be\/)([\w-]{11})/) || [])[1] || '';
    window.addEventListener('scroll', () => {
      if (at && !inView(at, 0.5)) stop();
      clearTimeout(timer);
      timer = setTimeout(look, 450);
    }, { passive: true });
    // A picture above it that arrives late can move it
    setInterval(() => { if (at) look(); }, 700);
    window.__mineVideo = {
      look: () => { told = ''; clearTimeout(timer); timer = setTimeout(look, 450); },
      playing: id => {
        if (!at || idOf(at.__video) !== id || button) return;
        let on = false;
        button = btn('link', 'Sound on', () => { on = !on; button.textContent = on ? 'Sound off' : 'Sound on'; window.GlassBridge.videoSound(on); });
        button.classList.add('sound');
        at.closest('.card').querySelector('.meta').append(button);
      },
      stopped: id => { if (at && idOf(at.__video) === id) { quiet(); told = ''; at = null; } },
      over: id => { over.add(id); window.__mineVideo.stopped(id); window.__mineVideo.look(); }
    };
    return { look: () => { clearTimeout(timer); timer = setTimeout(look, 700); } };
  })();

  let found = null; // what a search found, or null
  const chosen = () => found ? found : only ? data.stories.filter(s => s.id === only) : ofView(data.stories);
  const ofView = all => {
    if (!view) return all;
    if (view === VIDEOS) return all.filter(s => isVideo(s.u));
    if (view === PODCASTS) return all.filter(s => s.a);
    const ids = new Set(data.sites.filter(s => s.group === view).map(s => s.id));
    return all.filter(s => ids.has(s.id));
  };
  const scroller = () => document.scrollingElement || document.documentElement;
  const more = () => {
    const all = chosen(), next = all.slice(drawn, drawn + 20);
    if (!next.length) return;
    const part = document.createDocumentFragment(), first = drawn === 0;
    next.forEach((s, i) => {
      const n = card(s);
      if (opts().animate !== false && first && i < 4) {
        n.classList.add('rise');
        n.style.animationDelay = i * 55 + 'ms';
        setTimeout(() => { n.classList.remove('rise'); n.style.removeProperty('animation-delay'); }, 460 + i * 55);
      }
      part.append(n);
    });
    drawn += next.length;
    list.append(part);
    drawEnd();
  };
  const drawEnd = () => {
    const all = chosen();
    if (ready) say(end, found ? '' : !data.sites.length ? '' : drawn < all.length ? '' : all.length ? 'That’s everything for now.' : busy ? 'Getting your stories…' : 'No stories yet.');
  };
  const keyOf = () => (found ? 'search' : only || view) + '|' + chosen().map(s => s.u).join('|');
  const draw = () => {
    if (waiting) { waiting.remove(); waiting = null; }
    drawnKey = keyOf();
    drawn = 0;
    list.textContent = '';
    window.__feedList = list;
    more();
    drawEnd();
    auto.look();
  };

  const finder = el('div');
  finder.style.margin = '0 -16px';
  tools.append(finder);
  window.__search.into(finder, stories => { found = stories; draw(); });

  let busy = false, ready = false;
  // Until the app has given the list, the page says that it waits for it, and never that there is nothing
  let tries = 0, wait = 0;
  const lift = () => requestAnimationFrame(() => requestAnimationFrame(() => console.log('[GlassDiscover] READY')));
  const stuck = () => {
    end.textContent = 'My feed didn’t load. Your sites are still saved. ';
    end.style.display = '';
    end.append(btn('link', 'Try again', () => { tries = 0; expect(); ask('again'); }));
    lift();
  };
  const expect = () => {
    clearTimeout(wait);
    say(end, 'Getting your stories…');
    wait = setTimeout(() => { if (ready) return; if (++tries > 2) stuck(); else { expect(); ask('again'); } }, 2500);
  };
  const show = (now) => {
    const hadNone = !data.stories.length;
    data = now;
    if (only && !data.sites.some(s => s.id === only)) only = null;
    const first = !ready;
    if (first) view = now.view || '';
    drawSky();
    // Further down, nothing above the reader may change
    if (first || scroller().scrollTop < 80) { drawCounts(); drawRecap(); drawDay(); }
    drawTools();
    ready = true;
    clearTimeout(wait);
    if (keyOf() !== drawnKey) {
      // Nothing changes under the reader: further down, new stories wait for a tap
      if (now.first || hadNone || scroller().scrollTop < 80) draw();
      else if (!waiting) {
        waiting = btn('feed-tool', 'New stories', () => { scroller().scrollTop = 0; draw(); });
        waiting.id = 'mine-new';
        document.body.append(waiting);
      }
    } else drawEnd();
    if (first) {
      // Drawn again for another look or text size: back to where the reader was
      if (window.__feedPlace) {
        const page = document.scrollingElement || document.documentElement, y = window.__feedPlace / (window.devicePixelRatio || 1);
        for (let before = -1; page.scrollHeight < y + window.innerHeight && drawn !== before;) { before = drawn; more(); }
        page.scrollTop = y;
        window.__feedPlace = 0;
      }
      lift();
    }
  };

  window.addEventListener('scroll', () => {
    if (scroller().scrollTop + window.innerHeight * 6 > scroller().scrollHeight) more();
  }, { passive: true });

  window.__mine = {
    show, towns, podcasts,
    // Draws down to a story by chance, so that it can be shown. Only among the newest ones
    reach: good => {
      const all = chosen().slice(0, 240).map((s, i) => [s, i]).filter(([s]) => good(s.u));
      if (!all.length) return false;
      const [, at] = all[Math.floor(Math.random() * all.length)];
      while (drawn <= at && drawn < chosen().length) more();
      return true;
    },
    added: how => { say(note, WORDS[how] === undefined ? WORDS.NO_FEED : WORDS[how]); if (showNote.textContent) say(showNote, how === 'OK' ? '' : WORDS[how] || WORDS.NO_FEED); if (how === 'OK') { adderForm.field.value = ''; showForm.field.value = ''; adding = false; drawTools(); } },
    topic: how => { say(topicNote, how === 'OK' ? '' : how === 'ALREADY' ? 'You already follow that.' : how === 'NO_ANSWER' ? 'No answer. Check your connection and try again.' : WORDS[how] || ''); if (how === 'OK') { topicForm.field.value = ''; adding = false; drawTools(); } },
    broke: () => { if (!ready) { clearTimeout(wait); stuck(); } },
    forecast: () => { if (!data.weather || skyForm) return; open = true; drawSky(); scroller().scrollTop = 0; },
    busy: now => { busy = now; drawEnd(); },
    arrived,
    failed: names => { if (!names.length && only) return; say(trouble, names.length ? `No answer from ${names.length > 3 ? names.slice(0, 3).join(', ') + ` and ${names.length - 3} more` : names.join(', ')}. Showing what I had.` : ''); }
  };
  expect();
})();
