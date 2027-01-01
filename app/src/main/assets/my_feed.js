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
    #mine-bar{display:flex;margin:2px -8px 4px}
    .ico{flex:1 0 auto;max-width:88px;min-width:44px;min-height:56px;padding:0 2px;box-sizing:border-box;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:4px;color:${c.accent}}
    .ico svg{flex:0 0 auto;width:24px;height:24px;fill:none;stroke:currentColor;stroke-width:1.9;stroke-linecap:round;stroke-linejoin:round}
    .ico span{color:${c.soft};font-size:11.5px;line-height:1.2;font-weight:600;white-space:nowrap}
    .tight .ico{min-width:40px;padding:0 1px}.tight .ico span{font-size:10px;letter-spacing:-.1px}
    .bare .ico{flex:1 1 0;min-width:0}.bare .ico span{display:none}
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
    .meta{display:flex;gap:6px;height:28px;align-items:center;padding:6px ${36 + 40 * [opts().share, opts().hideButton, opts().save, !!opts().queue].filter(x => x !== false).length}px 0 16px;color:${c.soft};font-size:13px;white-space:nowrap;overflow:hidden}
    .meta .here{flex:0 0 auto;width:15px;height:15px;background:${c.soft};-webkit-mask:var(--here) center/15px no-repeat;mask:var(--here) center/15px no-repeat;--here:url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 24 24' fill='none' stroke='%23000' stroke-width='2.4' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M12 4v10M7.5 10l4.5 4.5L16.5 10M5 19.5h14'/%3E%3C/svg%3E")}
    .meta span:first-child{overflow:hidden;text-overflow:ellipsis}
    .pic.sound{position:relative}.pic.sound::after{content:'';position:absolute;right:6px;bottom:6px;width:36px;height:36px;border-radius:50%;background:rgba(0,0,0,.66) url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 24 24' fill='%23fff'%3E%3Cpath d='M9 6.5v11l9-5.5z'/%3E%3C/svg%3E") center/22px no-repeat}
    .pic.whole{background:#fff;aspect-ratio:auto;height:52vw}.pic.whole img{object-fit:contain}.cap{padding:6px 16px 0;color:${c.soft};font-size:14px}
    .words{flex:1;min-width:0}.card.little .words h3{flex:none}.card.small .pic{flex-basis:64px}
    .meta .turn{flex:0 0 auto;position:relative;height:20px;padding:0 6px;border:1px solid currentColor;border-radius:${c.corners < 0 ? 6 : Math.min(c.corners, 10)}px;box-sizing:border-box;font-size:11px;line-height:18px;font-weight:700;letter-spacing:.3px;color:inherit}.meta .turn::before{content:'';position:absolute;inset:-12px -8px}
    .site.many{flex-wrap:wrap}.site.many>button:first-child{flex-basis:100%}
    .card.little a{display:flex;flex-direction:row-reverse;align-items:flex-start}
    .card.little .pic{flex:0 0 104px;aspect-ratio:1;border-radius:12px;margin:12px 16px 0 0}
    .card.little h3{flex:1}
    .face{position:relative}.same{padding:0 16px}.same>button{display:flex;align-items:center;gap:8px;width:100%;min-height:44px;text-align:left;color:${c.soft};font-size:13px;font-weight:600}
    .same>button span{flex:0 1 auto;min-width:0;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}.same>button::after{content:'';flex:0 0 auto;width:7px;height:7px;margin:-4px 4px 0 2px;border:solid currentColor;border-width:0 2px 2px 0;transform:rotate(45deg)}
    .same>button[aria-expanded="true"]::after{transform:rotate(225deg);margin-top:4px}
    .card .same a{display:block;padding:10px 0;border-top:1px solid ${c.line}}.same a b{display:block;font-size:15px;line-height:1.35;font-weight:500}
    @keyframes mine-open{from{opacity:0;transform:translateY(-6px)}}.same.move a{animation:mine-open .22s ease-out both}
    .card.poster .same{color:#fff}.card.poster .same>button,.card.poster .same .soft{color:#ddd}.card.poster .same a{border-color:rgba(255,255,255,.2)}
    #mine-lead{display:flex;align-items:center;gap:4px;min-height:44px}
    #mine-new{position:fixed;left:50%;bottom:calc(20px + var(--feed-low,0px));transform:translateX(-50%);z-index:9;background:${c.accent};color:${c.onAccent};border-radius:999px;padding:0 20px;min-height:44px;font-weight:600;font-size:14px}
    ${c.corners < 0 ? '' : `.card:not(.little) .pic{border-radius:${c.box === 'filled' ? 0 : c.corners}px}.card.little .pic{border-radius:${Math.min(c.corners, 16)}px}`}
    ${window.__feedShared.shapeCss(c)}
    .card.post:not(.poster) h3{font-size:16px;line-height:1.4;font-weight:400}.card.post h3{white-space:pre-line;overflow-wrap:anywhere}.card.post:not(.poster) h3 span{display:-webkit-box;-webkit-box-orient:vertical;-webkit-line-clamp:12;overflow:hidden}
    @keyframes mine-turn{from{opacity:.15}}.card.turned h3 span,.same.turned b{animation:mine-turn .35s ease-out both}
    ${c.tone ? `.pic img{filter:${c.tone === 'grey' ? 'grayscale(1)' : 'brightness(.78)'}}` : ''}
    .wait{display:flex;align-items:center;gap:14px;width:100%;text-align:left;min-height:48px}.wait+.wait{border-top:1px solid ${c.line}}.wait b{font-size:24px;min-width:52px;text-align:center;color:${c.accent};font-weight:600}
    .month{display:grid;grid-template-columns:repeat(7,1fr);gap:2px;margin:6px 0;text-align:center}.month button{min-height:40px;border-radius:999px}.month .on{background:${c.accent};color:${c.onAccent}}.month .now{outline:1px solid ${c.soft};font-size:inherit;line-height:inherit}
    .sum{display:flex;flex-wrap:wrap;gap:12px 22px;margin:10px 0}.sum b{display:block;font-size:26px;line-height:1.15;color:${c.accent};font-weight:600}
    #mine-day{background:${c.card};border-radius:${round(16)};margin-bottom:10px;overflow:hidden}#mine-day a{display:block;color:inherit;text-decoration:none;-webkit-tap-highlight-color:transparent}
    #mine-day img{display:block;width:100%;aspect-ratio:4/3;object-fit:cover;background:${c.page}}
    #mine-day .in{padding:12px 16px}#mine-day .in+.in{border-top:1px solid ${c.line}}#mine-day .big{font-size:17px;line-height:1.35;font-weight:500;margin:2px 0}
    #mine-end{padding:16px;text-align:center}
    .wname{display:flex;align-items:center;gap:8px;width:100%;min-height:44px;margin:-12px 0 -6px;text-align:left;color:${c.soft};font-size:13px;font-weight:600}
    .wname::after{content:'';flex:0 0 auto;width:7px;height:7px;margin:-4px 4px 0 auto;border:solid currentColor;border-width:0 2px 2px 0;transform:rotate(45deg)}
    .wname[aria-expanded="true"]::after{transform:rotate(225deg);margin-top:4px}
    .wname[aria-expanded="false"]{margin-bottom:-12px}
    .wrow{display:flex;align-items:center;gap:12px;width:100%;min-height:48px;padding:6px 0;text-align:left;color:inherit;text-decoration:none;-webkit-tap-highlight-color:transparent;box-sizing:border-box}
    .wrow+.wrow{border-top:1px solid ${c.line}}.wrow .big{font-size:22px;line-height:1.2;white-space:nowrap}.wrow .when{flex:0 0 72px}
    .wrow .stripe{flex:0 0 4px;align-self:stretch;border-radius:4px}
    .wday{margin:8px 0 0;font-size:13px;font-weight:600;color:${c.accent}}
    .tick{flex:0 0 auto;width:44px;height:44px;margin:-6px -8px -6px -10px;display:flex;align-items:center;justify-content:center}
    .tick::before{content:'';width:18px;height:18px;border:2px solid ${c.soft};border-radius:50%;box-sizing:content-box}
    .tick[aria-checked="true"]::before{border-color:${c.accent};background:${c.accent} url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 24 24' fill='none' stroke='%23${c.onAccent.slice(1)}' stroke-width='3.4' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M5 12.5l4.5 4.5L19 7.5'/%3E%3C/svg%3E") center/16px no-repeat}
    .note{display:flex;align-items:center;min-height:44px;text-align:left}.note span{flex:1;min-width:0;line-height:1.4}
    .gone{text-decoration:line-through;color:${c.soft}}
    .cells{display:flex;flex-wrap:wrap;gap:14px 16px;margin-top:4px}.cells>*{flex:1 1 40%;min-width:0}.cells b{display:block;font-size:19px;line-height:1.3;font-weight:500}.cells>.wide{flex-basis:100%;display:flex;align-items:center;gap:12px}
    .choices{display:flex;flex-wrap:wrap;gap:8px;margin-top:10px}.word{font-size:26px;line-height:1.25;font-weight:600}.means{margin:8px 0 0;padding-left:20px}.means li{margin:0 0 6px}
    .wfoot{margin-top:6px}.wfoot a{color:inherit}
    ${opts().hold === false ? '' : '.whost{-webkit-user-select:none;user-select:none;-webkit-touch-callout:none}.whost a,.whost img{-webkit-user-drag:none}.whost input{-webkit-user-select:text;user-select:text}'}
    html.mine-moving{overflow-anchor:none}.mine-held{position:relative;z-index:8;scale:1.02}
    .mine-held>.box,.mine-held#mine-day{background:${c.shape === 'glass' ? c.page : c.card};box-shadow:0 0 0 2px ${c.accent},0 12px 32px rgba(0,0,0,${c.dark === false ? '.22' : '.45'})}
    .mine-soft{transition:scale .16s ease-out}
    @keyframes mine-rise{from{opacity:0;transform:translateY(28px)}}
    .rise{animation:mine-rise .4s cubic-bezier(.2,.9,.25,1.1) both}
  `;
  document.head.appendChild(style);

  const top = el('div'); top.id = 'mine-top';
  const sky = el('div'), day = el('div'), counts = el('div'), recap = el('div'), HOSTS = { weather: sky, counts, recap, daily: day }, tools = el('div'), list = el('div'), end = el('div', 'soft');
  list.id = 'mine-list'; end.id = 'mine-end';
  ['calendar', 'notes', 'clocks', 'rates', 'word', 'sun', 'quakes', 'scores', 'shows'].forEach(k => { HOSTS[k] = el('div'); });
  Object.values(HOSTS).forEach(h => { h.className = 'whost'; });
  top.append(sky, counts, recap, day, tools);
  document.body.append(top, list, end);

  // While a widget is in the hand nothing above the stories is drawn. What came meanwhile is drawn when it's let go
  let held = null, behind = false;
  const inHand = () => { if (held) behind = true; return !!held; };

  let data = { sites: [], stories: [], weather: null, lead: '' }, only = null, view = '', drawn = 0, drawnKey = null, waiting = null;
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
    if (skyForm || inHand()) return; // not while the person picks a town
    const w = data.weather;
    sky.textContent = '';
    if (!isShown('weather')) return;
    if (!w) {
      sky.append(btn('link', '+ Add weather for your town', () => townForm()));
      return;
    }
    const box = el('div', 'box'), d = w.data;
    const deg = t => (typeof t === 'number' ? Math.round(w.f ? t * 9 / 5 + 32 : t) + '°' : '–');
    const head = btn('row', undefined, () => { open = !open; drawSky(); });
    head.style.width = '100%'; head.style.textAlign = 'left';
    head.setAttribute('aria-expanded', open);
    if (!d) {
      head.append(el('span', 'grow', w.town), el('span', 'soft', 'No weather available right now'));
      box.append(head);
    } else {
      const now = look(d.current.weather_code, d.current.is_day), day = d.daily || {};
      const words = el('div', 'grow');
      words.append(el('div', '', w.town), el('div', 'soft', [now.name, `feels like ${deg(d.current.apparent_temperature)}`].filter(Boolean).join(' · ')),
        el('div', 'soft', `High ${deg((day.temperature_2m_max || [])[0])} · Low ${deg((day.temperature_2m_min || [])[0])} · Rain ${((day.precipitation_probability_max || [])[0]) ?? '–'}%`));
      head.append(el('div', 'sky', now.icon), words, el('div', 'now', deg(d.current.temperature_2m)));
      box.append(head);
      // In the morning the next hours stand there from the start. The week stays behind a tap
      if (open || data.lead === 'news') {
        const h = d.hourly || {}, times = h.time || [], from = Math.max(0, times.findIndex(t => t > d.current.time));
        const hours = el('div', 'hours');
        for (let i = from, n = 0; i < times.length && n < 6; i += 3, n++) {
          const col = el('div');
          col.append(el('div', 'soft', clock(times[i])), el('div', '', look(h.weather_code[i], (h.is_day || [])[i]).icon), el('div', '', deg(h.temperature_2m[i])), el('div', 'soft', `${(h.precipitation_probability || [])[i] ?? '–'}%`));
          hours.append(col);
        }
        box.append(hours, el('div', 'soft'));
        if (open) (day.time || []).slice(1).forEach((t, k) => {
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
      row.append(by, btn('link', w.f ? '°C' : '°F', () => ask('unit')), btn('link', 'Change town', () => townForm()), btn('link', 'Remove', () => { open = false; ask('no_weather'); }));
      box.append(row);
    }
    sky.append(box);
  };
  const clock = (t) => new Date(2000, 0, 1, +t.slice(11, 13)).toLocaleTimeString(undefined, { hour: 'numeric' });
  let townNote;
  // Another widget that needs the town asks for it in its own place
  const townForm = (host) => {
    const at = host && host.append ? host : sky;
    if (skyForm) skyForm.remove();
    at.textContent = '';
    Object.keys(HOSTS).forEach(k => { if (HOSTS[k] === at) drawnAs[k] = ''; });
    skyForm = el('div', 'box');
    const f = form('Town or city', 'Find', name => { say(townNote, 'Searching…'); ask('town', name); });
    townNote = el('div', 'soft');
    skyForm.append(el('div', '', at === sky ? 'Which town do you want weather for?' : 'Which town?'), f, townNote, btn('link', 'Cancel', () => { skyForm = null; drawSky(); drawWidgets(true); }));
    say(townNote, '');
    at.append(skyForm);
    f.field.focus();
  };
  const towns = (found) => {
    if (!skyForm) return;
    skyForm.querySelectorAll('.site').forEach(x => x.remove());
    if (found === 'none') { say(townNote, 'Couldn’t connect. Check your connection and try again.'); return; }
    say(townNote, found.length ? 'Pick one:' : 'No town found with that name. Try the English spelling, or a bigger town nearby.');
    found.forEach(p => {
      const row = el('div', 'site'), pick = btn('', undefined, () => { say(townNote, 'Loading…'); skyForm.querySelectorAll('.site').forEach(x => x.remove()); ask('place', JSON.stringify(p)); skyForm = null; });
      pick.append(el('div', '', p.name), el('div', 'soft', p.area));
      row.append(pick);
      skyForm.append(row);
    });
  };

  // ---- the card of the day ---------------------------------------------------------------

  let dayDrawn = '', event = 0;
  const drawDay = () => {
    if (inHand()) return;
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
      if (d.facts.length > 1) foot.append(btn('link', 'Show another', () => { event++; drawDay(); }));
    } else foot.append(el('span', 'grow'));
    foot.append(btn('link', 'Hide for today', () => { ask('daily_away'); data.daily = null; drawDay(); }));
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
    if (inHand()) return;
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
      row.setAttribute('aria-label', `${k.name}, ${n === 0 ? 'today' : n > 0 ? n + ' days to go' : -n + ' days ago'}. Tap to edit`);
      if (n < 0) row.style.opacity = '.6';
      box.append(row);
    });
    const add = btn('link', '+ Add another countdown', () => edit({}));
    add.style.padding = '0';
    if (all.length < 20) box.append(add);
    counts.append(box);
  };
  const edit = k => {
    editing = { id: k.id || '', name: k.name || '', date: k.date || iso(today()), yearly: !!k.yearly };
    let month = dayOf(editing.date);
    counts.textContent = '';
    const box = el('div', 'box'), field = el('input'), cal = el('div'), foot = el('div', 'row wrap'), note = el('div', 'soft');
    field.type = 'text'; field.maxLength = 60; field.placeholder = 'What are you counting down to?'; field.value = editing.name; field.autocomplete = 'off';
    field.setAttribute('aria-label', 'Name');
    field.style.cssText = 'width:100%;box-sizing:border-box;margin:8px 0';
    const yearly = btn('pill', '', () => { editing.yearly = !editing.yearly; mark(); });
    const mark = () => { yearly.textContent = editing.yearly ? 'Every year' : 'Just once'; yearly.setAttribute('aria-pressed', editing.yearly); };
    // A month of buttons of our own, since a web page's date picker can't open over the home screen
    const draw = () => {
      cal.textContent = '';
      const head = el('div', 'row'), grid = el('div', 'month'), go = by => () => { month = new Date(month.getFullYear(), month.getMonth() + by, 1); draw(); };
      const step = (text, by, name) => { const b = btn('link', text, go(by)); b.setAttribute('aria-label', name); return b; };
      const title = el('div', 'grow', month.toLocaleDateString(undefined, { month: 'long', year: 'numeric' }));
      title.style.textAlign = 'center';
      head.append(step('«', -12, 'Previous year'), step('‹', -1, 'Previous month'), title, step('›', 1, 'Next month'), step('»', 12, 'Next year'));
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
      if (!name) { say(note, 'Enter a name first.'); field.focus(); return; }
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
    box.append(el('div', '', editing.id ? 'Edit countdown' : 'New countdown'), field, note, cal, foot);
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
    if (min) lines.push(`You spent ${min < 60 ? min + ' min' : Math.floor(min / 60) + ' h ' + min % 60 + ' min'} in the feed.`);
    if (r.part) lines.push(`You read the most ${r.part === 'night' ? 'at night' : 'in the ' + r.part}.`);
    if (r.sites.length) lines.push('Your top sites: ' + r.sites.map(([s, k]) => `${s} (${k})`).join(', ') + '.');
    box.append(sum, ...lines.map(t => el('div', 'soft', t)));
    return box;
  };
  const drawRecap = () => {
    if (inHand()) return;
    const r = data.recap, now = JSON.stringify([r && (recapOpen || r.fresh) ? r : null, recapOpen, sure]);
    if (now === recapDrawn) return;
    recapDrawn = now;
    recap.textContent = '';
    if (!r || !recapOpen && !r.fresh) return;
    const box = el('div', 'box'), foot = el('div', 'row wrap');
    if (r.last) box.append(month(r.last, false));
    if (recapOpen && r.now) { const m = month(r.now, true); if (r.last) m.style.marginTop = '16px'; box.append(m); }
    if (!r.last && !r.now) box.append(el('div', '', 'Nothing to show yet.'), el('div', 'soft', 'Read a few stories and check back.'));
    foot.append(el('span', 'soft grow', 'Only you can see this. It stays on your phone.'));
    if (recapOpen && (r.last || r.now)) foot.append(btn('link', sure ? 'Tap again to clear' : 'Clear', () => {
      if (sure) { clearTimeout(sure); sure = 0; data.recap = { now: null, last: null, fresh: false }; ask('recap_clear'); } else sure = setTimeout(() => { sure = 0; drawRecap(); }, 4000);
      drawRecap();
    }));
    foot.append(btn('link', 'Close', () => { recapOpen = false; if (r.fresh) { r.fresh = false; ask('recap_away'); } drawRecap(); }));
    box.append(foot);
    recap.append(box);
  };

  // ---- the other widgets -------------------------------------------------------------------
  // The app says which ones are on and in which order. Each is drawn again only when something on it changed, and
  // never while the person types in it

  let placed = 'weather,counts,recap,daily', late = false, folded = null;
  const wd = () => data.widgets || {}, isShown = k => !data.widgets || !data.widgets.order || data.widgets.order.includes(k);
  const place = () => {
    const order = wd().order;
    if (inHand() || !order || order.join() === placed) return;
    placed = order.join();
    Object.keys(HOSTS).forEach(k => { if (!order.includes(k)) HOSTS[k].remove(); });
    order.forEach(k => { if (HOSTS[k]) top.insertBefore(HOSTS[k], tools); });
  };
  const time = (ms, zone) => new Date(ms).toLocaleTimeString(undefined, { hour: 'numeric', minute: '2-digit', ...(wd().h24 ? { hourCycle: 'h23' } : { hour12: true }), ...(zone ? { timeZone: zone } : {}) });
  const ago = ms => { const m = Math.max(0, Math.floor((Date.now() - ms) / 60000)); return m < 1 ? 'just now' : m < 60 ? `${m} min ago` : m < 1440 ? `${Math.floor(m / 60)} h ago` : `${Math.floor(m / 1440)} ${m < 2880 ? 'day' : 'days'} ago`; };
  const plainDay = d => { const n = daysTo(d); return n === 0 ? 'Today' : n === 1 ? 'Tomorrow' : n === -1 ? 'Yesterday' : d.toLocaleDateString(undefined, { weekday: 'long', month: 'short', day: 'numeric' }); };
  const away = (href, text, cls) => { const a = el('a', cls || '', text); a.href = href; a.style.textDecoration = 'none'; return a; };
  const drawnAs = {}, state = { calendar: {}, notes: {}, clocks: {}, rates: {}, word: {}, sun: {}, quakes: {}, scores: {}, shows: {} };
  const typing = host => { const i = document.activeElement; return !!i && i.tagName === 'INPUT' && host.contains(i) && !!i.value; };
  const NAMES = { calendar: 'Calendar', notes: 'Notes', clocks: 'World clocks', rates: 'Exchange rates', word: 'Word of the day', sun: 'Sun and air', quakes: 'Earthquakes', scores: 'Sports scores', shows: 'TV shows' };
  // A box with its name on top, which folds it away
  const drawOne = (k, force) => {
    if (inHand()) return;
    const host = HOSTS[k], what = wd()[k], s = state[k];
    if (what === undefined || !isShown(k)) { host.textContent = ''; drawnAs[k] = ''; return; }
    if (skyForm && host.contains(skyForm) || !force && typing(host)) return;
    const now = JSON.stringify([what, folded.has(k), s, wd().town, wd().h24, CLOCKED[k] ? Math.floor(Date.now() / 60000) : 0]);
    if (now === drawnAs[k]) return;
    drawnAs[k] = now;
    host.textContent = '';
    const box = el('div', 'box'), name = btn('wname', NAMES[k] + ((k === 'sun' || k === 'quakes') && wd().town ? ' · ' + wd().town : ''), () => {
      const on = !folded.has(k);
      if (on) folded.add(k); else folded.delete(k);
      ask('fold', (on ? '' : '-') + k);
      drawOne(k, true);
    });
    name.setAttribute('aria-expanded', !folded.has(k));
    box.append(name);
    if (!folded.has(k)) DRAW[k](box, what, s, () => drawOne(k, true));
    host.append(box);
  };
  const drawWidgets = force => {
    if (!folded) folded = new Set(wd().folded || []);
    Object.keys(DRAW).forEach(k => drawOne(k, force === true));
  };
  const foot = (box, ...parts) => { const f = el('div', 'soft wfoot'); f.append(...parts); box.append(f); return f; };
  const link0 = (text, press) => { const b = btn('link', text, press); b.style.padding = '0'; return b; };
  const needTown = (box, k) => box.append(el('div', 'soft', 'Pick your town first. The weather uses it too.'), link0('Pick a town', () => townForm(HOSTS[k])));

  // Every currency that has a name and that the service has a rate for
  const MONEY = 'AED AFN ALL AMD ANG AOA ARS AUD AWG AZN BAM BBD BDT BHD BIF BMD BND BOB BRL BSD BTN BWP BYN BZD CAD CDF CHF CLP CNY COP CRC CUP CVE CZK DJF DKK DOP DZD EGP ERN ETB EUR FJD FKP GBP GEL GHS GIP GMD GNF GTQ GYD HKD HNL HTG HUF IDR ILS INR IQD IRR ISK JMD JOD JPY KES KGS KHR KMF KPW KRW KWD KYD KZT LAK LBP LKR LRD LSL LYD MAD MDL MGA MKD MMK MNT MOP MRU MUR MVR MWK MXN MYR MZN NAD NGN NIO NOK NPR NZD OMR PAB PEN PGK PHP PKR PLN PYG QAR RON RSD RUB RWF SAR SBD SCR SDG SEK SGD SHP SLE SOS SRD SSP STN SVC SYP SZL THB TJS TMT TND TOP TRY TTD TWD TZS UAH UGX USD UYU UZS VES VND VUV WST XAF XCD XOF XPF YER ZAR ZMW'.split(' ');
  const COMMON = ['USD', 'EUR', 'JPY', 'GBP', 'CAD', 'AUD', 'CNY', 'KRW', 'INR', 'MXN'];
  const moneyNames = (() => { try { const n = new Intl.DisplayNames(undefined, { type: 'currency' }); return x => n.of(x); } catch (e) { return x => x; } })();
  const amount = r => { const many = r < 0.001 ? 10000 : r < 0.1 ? 100 : 1; return [many.toLocaleString(), (r * many).toLocaleString(undefined, { maximumSignificantDigits: 5 })]; };

  // How far a place's clock is ahead of the phone's, in minutes, and the day it is there
  const wall = (at, zone) => {
    const p = {};
    new Intl.DateTimeFormat('en-US', { timeZone: zone, year: 'numeric', month: 'numeric', day: 'numeric', hour: 'numeric', minute: 'numeric', hourCycle: 'h23' }).formatToParts(new Date(at)).forEach(x => { p[x.type] = +x.value; });
    return Date.UTC(p.year, p.month - 1, p.day, p.hour, p.minute);
  };
  const cities = found => {
    const s = state.clocks;
    if (!s.adding && (wd().clocks || []).length) return;
    s.found = found === 'none' ? [] : found;
    s.says = found === 'none' ? 'Couldn’t connect. Check your connection and try again.' : found.length ? 'Pick one:' : 'No city found with that name. Try the English spelling, or a bigger city nearby.';
    drawOne('clocks', true);
  };

  // What the search for a team found
  const teams = found => {
    const s = state.scores;
    if (!s.adding) return;
    s.found = found === 'none' ? [] : found;
    s.says = found === 'none' ? 'Couldn’t connect. Check your connection and try again.' : found.length ? 'Pick one:' : 'No team found with that name.';
    drawOne('scores', true);
  };

  // What the search for a show found
  const shows0 = found => {
    const s = state.shows;
    if (!s.adding && (wd().shows && wd().shows.list || []).length) return;
    s.found = found === 'none' ? [] : found;
    s.says = found === 'none' ? 'Couldn’t connect. Check your connection and try again.' : found.length ? 'Pick one:' : 'No show found with that name.';
    drawOne('shows', true);
  };

  const CLOCKED = { calendar: 1, clocks: 1, quakes: 1, sun: 1, rates: 1, scores: 1, shows: 1 }; // what they say changes as time goes by
  const DRAW = {
    calendar: (box, w, s, again) => {
      if (!w.allowed) {
        box.append(el('div', 'soft', 'To show your next events here, the app needs permission to read your calendar. Your events stay on your phone.'), link0('Allow', () => ask('calendar')));
        return;
      }
      const now = Date.now(), all = w.events.filter(e => e.all || e.e > now || e.e === e.b && e.b >= now - 60000);
      if (!all.length) box.append(el('div', '', `No events ${w.days === 2 ? 'today or tomorrow' : `in the next ${w.days} days`}.`));
      let day = '';
      all.slice(0, s.more ? 40 : 4).forEach(e => {
        if (e.on !== day) { day = e.on; box.append(el('div', 'wday', plainDay(dayOf(e.on)))); }
        const row = btn('wrow', undefined, () => ask('event', JSON.stringify({ id: e.id, b: e.b, e: e.e }))), stripe = el('span', 'stripe'), words = el('div', 'grow');
        stripe.style.background = e.c;
        const later = e.until > e.on, long = e.b < now && !e.all ? `Until ${later ? plainDay(dayOf(e.until)) : time(e.e)}` : later ? `Until ${plainDay(dayOf(e.until))}` : '';
        words.append(el('div', '', e.t || '(No title)'));
        if (long || e.w) words.append(el('div', 'soft', [long, e.w].filter(Boolean).join(' · ')));
        row.append(stripe, el('span', 'when soft', e.all ? 'All day' : e.b < now ? 'Now' : time(e.b)), words);
        box.append(row);
      });
      const line = el('div', 'row wrap');
      if (all.length > 4) line.append(btn('link', s.more ? 'Show fewer' : `Show all ${all.length}`, () => { s.more = !s.more; again(); }));
      line.append(btn('link', 'Open calendar', () => ask('event', '{}')));
      box.append(line);
    },

    notes: (box, w, s, again) => {
      const set = all => { data.widgets.notes = all; again(); };
      [...w].sort((a, b) => a.done - b.done).forEach(n => {
        const row = el('div', 'wrow');
        if (s.edit === n.id) {
          const f = form('Note', 'Save', text => { s.edit = null; const next = { ...n, text: text.slice(0, 200) }; ask('note', JSON.stringify(next)); set(w.map(x => x.id === n.id ? next : x)); });
          f.field.value = n.text; f.field.maxLength = 200; f.field.autocapitalize = 'sentences';
          const line = el('div', 'row wrap');
          line.append(btn('link', 'Remove', () => { s.edit = null; ask('note_gone', 'id:' + n.id); set(w.filter(x => x.id !== n.id)); }), btn('link', 'Cancel', () => { s.edit = null; again(); }));
          box.append(f, line);
          setTimeout(() => f.field.focus(), 0);
          return;
        }
        const tick = btn('tick', '', () => { const next = { ...n, done: !n.done }; ask('note', JSON.stringify(next)); set(w.map(x => x.id === n.id ? next : x)); });
        tick.setAttribute('role', 'checkbox'); tick.setAttribute('aria-checked', n.done); tick.setAttribute('aria-label', n.text);
        const words = btn('grow note', undefined, () => { s.edit = n.id; again(); });
        words.append(el('span', n.done ? 'gone' : '', n.text));
        words.setAttribute('aria-label', 'Edit: ' + n.text);
        row.append(tick, words);
        box.append(row);
      });
      if (s.edit) return;
      if (w.length < 50) {
        const f = form('Add a note', 'Add', text => { const n = { id: 'n' + Date.now().toString(36), text: text.slice(0, 200), done: false }; ask('note', JSON.stringify(n)); set([...w, n]); });
        f.field.maxLength = 200; f.field.autocapitalize = 'sentences'; f.field.spellcheck = true;
        box.append(f);
      } else foot(box, 'Your list is full. Remove a note to add another.');
      if (w.some(n => n.done)) box.append(link0('Remove finished notes', () => { ask('note_gone', 'done'); set(w.filter(n => !n.done)); }));
    },

    clocks: (box, w, s, again) => {
      const at = Date.now(), here = wall(at);
      w.forEach(k => {
        let there; try { there = wall(at, k.zone); } catch (e) { return; }
        const min = Math.round((there - here) / 60000), h = Math.floor(Math.abs(min) / 60), m = Math.abs(min) % 60, id = k.name + '|' + k.zone;
        const day = Math.floor(there / 864e5) - Math.floor(here / 864e5), name = day > 0 ? 'Tomorrow' : day < 0 ? 'Yesterday' : 'Today';
        const row = btn('wrow', undefined, () => { s.open = s.open === id ? '' : id; again(); }), words = el('div', 'grow');
        words.append(el('div', '', k.name), el('div', 'soft', min === 0 ? 'Same time as you' : `${name}, ${[h && h + ' h', m && m + ' min'].filter(Boolean).join(' ')} ${min > 0 ? 'ahead' : 'behind'}`));
        row.append(words, el('div', 'big', time(at, k.zone)));
        row.setAttribute('aria-expanded', s.open === id);
        box.append(row);
        if (s.open === id) box.append(link0(`Remove ${k.name}`, () => { s.open = ''; ask('clock_gone', JSON.stringify(k)); data.widgets.clocks = w.filter(x => x !== k); again(); }));
      });
      if (!s.adding && w.length) { if (w.length < 12) box.append(link0('+ Add a city', () => { s.adding = true; again(); HOSTS.clocks.querySelector('input').focus(); })); return; }
      const f = form('City, like London', 'Find', name => { s.found = []; s.says = 'Searching…'; ask('city', name); say(note1, s.says); }), note1 = el('div', 'soft');
      f.field.autocapitalize = 'words';
      say(note1, s.says || '');
      box.append(f, note1);
      (s.found || []).forEach(p => {
        const pick = btn('wrow', undefined, () => { Object.assign(s, { adding: false, found: [], says: '' }); const k = { name: p.name, zone: p.zone }; ask('clock', JSON.stringify(k)); if (!w.some(x => x.name === k.name && x.zone === k.zone)) data.widgets.clocks = [...w, k]; again(); }), words = el('div', 'grow');
        words.append(el('div', '', p.name), el('div', 'soft', p.area));
        pick.append(words, el('div', 'soft', time(at, p.zone)));
        box.append(pick);
      });
      if (w.length) box.append(link0('Cancel', () => { Object.assign(s, { adding: false, found: [], says: '' }); again(); }));
    },

    rates: (box, w, s, again) => {
      const add = (a, b) => { Object.assign(s, { step: 0, a: '' }); ask('pair', a + '/' + b); if (!w.pairs.some(p => p.a === a && p.b === b)) data.widgets.rates = { ...w, pairs: [...w.pairs, { a, b, r: null, d: '' }], waits: true }; again(); };
      w.pairs.forEach(p => {
        const id = p.a + '/' + p.b, row = btn('wrow', undefined, () => { s.open = s.open === id ? '' : id; again(); }), words = el('div', 'grow'), [many, sum] = p.r ? amount(p.r) : ['1', ''];
        words.append(el('div', '', `${many} ${p.a}`), el('div', 'soft', moneyNames(p.a) + ' to ' + moneyNames(p.b)));
        row.append(words, p.r ? el('div', 'big', `${sum} ${p.b}`) : el('div', 'soft', w.waits ? 'Loading…' : w.failed || !w.at ? 'No answer yet' : 'No rate available'));
        row.setAttribute('aria-expanded', s.open === id);
        box.append(row);
        if (s.open === id) {
          const line = el('div', 'row wrap');
          line.append(btn('link', 'Swap', () => { s.open = ''; ask('pair_turn', id); data.widgets.rates = { ...w, pairs: w.pairs.map(x => x === p ? { a: p.b, b: p.a, r: p.r ? 1 / p.r : null, d: p.d } : x) }; again(); }),
            btn('link', 'Remove', () => { s.open = ''; ask('pair_gone', id); data.widgets.rates = { ...w, pairs: w.pairs.filter(x => x !== p) }; again(); }));
          box.append(line);
        }
      });
      if (s.step) {
        const list0 = el('div'), f = el('input'), pick = x => { if (s.step === 1) { s.a = x; s.step = 2; again(); HOSTS.rates.querySelector('input').focus(); } else add(s.a, x); };
        f.type = 'text'; f.placeholder = 'Search, like yen or JPY'; f.setAttribute('aria-label', 'Search currencies'); f.autocomplete = 'off'; f.autocapitalize = 'none';
        f.style.cssText = 'width:100%;box-sizing:border-box;margin:8px 0';
        const fill = () => {
          const q = f.value.trim().toLowerCase();
          list0.textContent = '';
          (q ? MONEY.filter(x => x.toLowerCase().startsWith(q) || moneyNames(x).toLowerCase().includes(q)) : COMMON).filter(x => s.step === 1 || x !== s.a).slice(0, 10).forEach(x => {
            const b = btn('wrow', undefined, () => pick(x));
            b.append(el('span', 'when', x), el('span', 'grow soft', moneyNames(x)));
            list0.append(b);
          });
          if (!list0.firstChild) list0.append(el('div', 'soft', 'No currency found with that name.'));
        };
        f.addEventListener('input', fill);
        fill();
        const title = el('div', '', s.step === 1 ? 'Convert from:' : `Convert ${s.a} to:`);
        title.style.marginTop = '8px';
        box.append(title, f, list0, link0('Cancel', () => { Object.assign(s, { step: 0, a: '' }); again(); }));
        return;
      }
      if (!w.pairs.length) {
        const some = el('div', 'choices');
        [['USD', 'JPY'], ['EUR', 'USD'], ['GBP', 'USD']].forEach(([a, b]) => some.append(btn('pill', `${a} to ${b}`, () => add(a, b))));
        box.append(el('div', 'soft', 'Which rate do you want to see?'), some);
      }
      if (w.pairs.length < 10) box.append(link0(w.pairs.length ? '+ Add a rate' : 'Pick other currencies', () => { s.step = 1; again(); }));
      const days = w.pairs.map(p => p.d).filter(Boolean).sort();
      if (days.length) {
        // The service can already name the rate for the next working day
        const d = new Date(Math.min(dayOf(days[0]), today()));
        foot(box, `Rate from ${plainDay(d).replace(/^(To|Yes)/, x => x.toLowerCase())}, by `, away('https://frankfurter.dev/', 'Frankfurter'), w.failed ? `. Couldn’t update it since ${ago(w.at)}.` : '. Banks and cards use their own.');
      }
    },

    word: (box, w, s, again) => {
      if (!w.w) { box.append(el('div', 'soft', w.failed ? 'Couldn’t get the word of the day. The app tries again within the hour.' : 'Loading…')); return; }
      const a = away(w.u, undefined, 'wtop'), means = el('ol', 'means');
      a.style.color = 'inherit'; a.style.display = 'block';
      a.append(el('span', 'word', w.w), el('span', 'soft', w.k ? '  ' + w.k : ''));
      w.m.slice(0, s.more ? 6 : 2).forEach(m => means.append(el('li', '', m)));
      if (w.m.length === 1) { means.style.listStyle = 'none'; means.style.paddingLeft = '0'; }
      box.append(a, means);
      if (w.m.length > 2) box.append(link0(s.more ? 'Show fewer' : 'More meanings', () => { s.more = !s.more; again(); }));
      foot(box, w.today ? '' : `The word for ${new Date(w.at).toLocaleDateString(undefined, { month: 'long', day: 'numeric', timeZone: 'UTC' })}. `, 'From ', away('https://en.wiktionary.org/wiki/Wiktionary:Word_of_the_day', 'Wiktionary'), ', shortened, ', away('https://creativecommons.org/licenses/by-sa/4.0/', 'CC BY-SA'));
    },

    sun: (box, w) => {
      if (!w.town) { needTown(box, 'sun'); return; }
      const cells = el('div', 'cells'), cell = (name, big, small) => { const d = el('div'); d.append(el('div', 'soft', name), el('b', '', big)); if (small) d.append(el('div', 'soft', small)); cells.append(d); return d; };
      // The town's own clock times, whatever the phone's time zone is
      const at = t => { const [h, m] = t.slice(11, 16).split(':').map(Number); return time(new Date(2000, 0, 1, h, m)); };
      if (w.rise && w.set) { cell('Sunrise', at(w.rise)); cell('Sunset', at(w.set)); }
      const uv = x => x < 3 ? 'low' : x < 6 ? 'moderate' : x < 8 ? 'high' : x < 11 ? 'very high' : 'extreme';
      if (w.uv !== undefined || w.uv_max !== undefined) { const n = Math.round(w.uv ?? w.uv_max), top0 = Math.round(w.uv_max ?? 0); cell(w.uv === undefined ? 'UV today' : 'UV now', `${n}, ${uv(n)}`, w.uv !== undefined && w.uv_max !== undefined ? `Highest today: ${top0}, ${uv(top0)}` : ''); }
      const air = x => x <= 50 ? 'good' : x <= 100 ? 'moderate' : x <= 150 ? 'unhealthy for sensitive groups' : x <= 200 ? 'unhealthy' : x <= 300 ? 'very unhealthy' : 'hazardous';
      if (w.aqi !== undefined) cell('Air quality', `${w.aqi}, ${air(w.aqi)}`, w.pm === undefined ? '' : `PM2.5: ${Math.round(w.pm)} µg/m³`);
      const m = w.moon, moon = el('div', 'wide'), words = el('div', 'grow'), soon = d => { const n = daysTo(new Date(new Date(d).setHours(0, 0, 0, 0))); return n <= 0 ? 'today' : n === 1 ? 'tomorrow' : 'on ' + new Date(d).toLocaleDateString(undefined, { month: 'short', day: 'numeric' }); };
      words.append(el('div', '', m.name), el('div', 'soft', `${m.lit}% lit. ${m.name === 'Full moon' ? `New moon ${soon(m.new)}` : `Full moon ${soon(m.full)}`}.`));
      moon.append(el('span', 'sky', m.icon), words);
      cells.append(moon);
      box.append(cells);
      if (!w.rise && w.aqi === undefined) box.append(el('div', 'soft', w.failed ? 'Couldn’t get the sun and air for your town. The app will try again soon.' : 'Loading…'));
      const f = foot(box, w.air_at && Date.now() - w.air_at > 2.5 * 36e5 ? `Air quality from ${ago(w.air_at)}. ` : '', 'Data by ', away('https://open-meteo.com/', 'Open-Meteo'), ' and ', away('https://atmosphere.copernicus.eu/', 'Copernicus'));
      if (w.aqi !== undefined) f.append('. Air quality is on the US scale, where up to 50 is good.');
    },

    quakes: (box, w, s, again) => {
      if (!w.town && w.near) { needTown(box, 'quakes'); return; }
      const far = km => w.miles ? `${Math.round(km * 0.6214).toLocaleString()} miles` : `${km.toLocaleString()} km`;
      if (!w.list) { box.append(el('div', 'soft', w.failed ? 'Couldn’t get the earthquakes. The app will try again soon.' : 'Loading…')); return; }
      if (!w.list.length) box.append(el('div', '', w.near ? `None listed within ${far(w.near)} in the last 7 days.` : 'None of magnitude 5 or more in the last 7 days.'));
      w.list.slice(0, s.more ? 20 : 3).forEach(q => {
        const row = away(q.u, undefined, 'wrow'), words = el('div', 'grow');
        words.append(el('div', '', q.p || 'Unnamed place'), el('div', 'soft', [ago(q.d), q.far === null ? '' : far(q.far) + ' away', q.deep === null ? '' : far(q.deep) + ' deep'].filter(Boolean).join(' · ')));
        const size = el('b', 'big', q.m.toFixed(1));
        size.style.color = c.accent;
        size.setAttribute('aria-label', 'Magnitude ' + q.m.toFixed(1));
        row.append(size, words);
        box.append(row);
      });
      if (w.list.length > 3) box.append(link0(s.more ? 'Show fewer' : `Show all ${w.list.length}`, () => { s.more = !s.more; again(); }));
      foot(box, w.failed || Date.now() - w.at > 2 * 36e5 ? `Last checked ${ago(w.at)}. ` : '', 'This is news, not a warning. Small ones can be missing. From the ', away('https://earthquake.usgs.gov/', 'US Geological Survey'), '.');
    },

    // Live where a source has it. Where volunteers write the results down, a game that is over can be without one for a while
    scores: (box, w, s, again) => {
      const now = Date.now(), teams = w.teams || [], google = w.google || [], from = new Set();
      const change = more => { data.widgets.scores = { ...w, ...more }; again(); };
      const on = b => { b.setAttribute('aria-pressed', true); b.style.cssText = `background:${c.accent};color:${c.onAccent};border-color:${c.accent}`; };
      const part = text => { const t = el('div', 'wday', text); box.append(t); return t; };

      // ---- picking leagues, and what only Google has
      if (s.pick || !w.chosen.length && !teams.length && !google.length && !s.adding) {
        const full = w.chosen.length >= w.most;
        box.append(el('div', 'soft', full ? `That’s ${w.most}, the most there can be.` : 'Which leagues do you want to see?'));
        [...new Set(w.all.map(l => l.g))].forEach(g => {
          const some = el('div', 'choices');
          part(g);
          w.all.filter(l => l.g === g).forEach(l => {
            const has = w.chosen.includes(l.k), b = btn('pill', l.n, () => {
              if (!has && full) return;
              s.pick = true;
              ask('league', l.k);
              change({ chosen: has ? w.chosen.filter(k => k !== l.k) : [...w.chosen, l.k], leagues: has ? w.leagues.filter(x => x.k !== l.k) : [...w.leagues, { ...l, waits: true }] });
            });
            b.setAttribute('aria-pressed', false);
            if (has) on(b); else if (full) b.style.opacity = '.45';
            some.append(b);
          });
          box.append(some);
        });
        part('Scores on Google');
        box.append(el('div', 'soft', 'No free source has these, so you get a button that opens Google’s scores.'));
        const turn = name => { const has = google.find(x => x.toLowerCase() === name.toLowerCase()); if (!has && google.length >= 12) return; s.pick = true; ask('google_scores', has || name); change({ google: has ? google.filter(x => x !== has) : [...google, name] }); };
        const some = el('div', 'choices');
        [...new Set([...w.offers, ...google])].forEach(name => { const b = btn('pill', name, () => turn(name)); b.setAttribute('aria-pressed', false); if (google.includes(name)) on(b); some.append(b); });
        const f = form('Another sport or league', 'Add', name => turn(name.trim().slice(0, 40)));
        f.field.autocapitalize = 'words';
        box.append(some, f);
        if (w.chosen.length || teams.length || google.length) box.append(link0('Done', () => { s.pick = false; again(); }));
        return;
      }

      // ---- one game
      const short = d => { const n = daysTo(new Date(d.getFullYear(), d.getMonth(), d.getDate())); return n === 0 ? 'Today' : n === 1 ? 'Tomorrow' : n === -1 ? 'Yesterday' : d.toLocaleDateString(undefined, Math.abs(n) < 6 ? { weekday: 'long' } : { month: 'short', day: 'numeric' }); };
      const match = (m, credit) => {
        from.add(credit);
        const row = el('div', 'wrow'), when = el('div', 'when soft'), both = el('div', 'grow'), points = m.x !== undefined, begun = m.d <= now || m.f || m.l;
        // Of some games only the day is known, and it is the day where they were played
        const d = m.day ? dayOf(m.day) : new Date(m.d), day = m.day ? d.toLocaleDateString(undefined, { month: 'short', day: 'numeric' }) : short(d);
        const playing = m.l || begun && !m.f && !m.off && credit === 'OpenLigaDB' && now - m.d < 125 * 6e4;
        const state = m.off ? m.off : m.l ? m.s || 'Playing' : playing ? time(m.d) : m.f ? 'Final' : begun ? 'No result yet' : m.day ? '' : time(m.d);
        when.append(el('div', '', playing ? m.l ? 'Live' : 'Playing' : day), el('div', '', state));
        if (playing) { when.firstChild.style.color = c.accent; when.firstChild.style.fontWeight = '600'; }
        [[m.a, m.x, 1], [m.b, m.y, 2]].forEach(([team, n, side]) => {
          const line = el('div', 'row'), name = el('div', 'grow', team);
          name.style.cssText = 'overflow:hidden;text-overflow:ellipsis;white-space:nowrap';
          line.append(name);
          if (points && begun) line.append(el('div', '', String(n)));
          if (m.f && m.w === side) line.style.fontWeight = '600'; else if (m.f && points) line.style.color = c.soft;
          both.append(line);
        });
        const small = [m.c, m.e].filter(Boolean).join(' · ');
        if (small) both.append(el('div', 'soft', small));
        row.append(when, both);
        row.setAttribute('role', 'group');
        row.setAttribute('aria-label', (points && begun ? `${m.a} ${m.x}, ${m.b} ${m.y}. ` : `${m.a} against ${m.b}. `) + [playing ? m.l ? 'Live' : 'Playing' : day, state, small].filter(Boolean).join(', '));
        return row;
      };
      const waits = bad => box.append(el('div', 'soft', bad ? 'Couldn’t get the scores. The app will try again soon.' : 'Loading…'));

      // ---- the teams that the person follows
      teams.forEach(t => {
        const open = s.team === t.id, name = btn('wday', t.n, () => { s.team = open ? '' : t.id; again(); });
        name.style.cssText = 'display:block;min-height:36px;text-align:left;width:100%';
        name.setAttribute('aria-expanded', open);
        name.setAttribute('aria-label', `${t.n}, ${t.of}. Options`);
        box.append(name);
        if (open) {
          const line = el('div', 'row wrap'), put = more => change({ teams: teams.map(x => x === t ? { ...t, ...more } : x) });
          line.append(btn('link', t.alert ? 'Stop final score alerts' : 'Tell me the final score', () => { ask('team_alert', JSON.stringify({ id: t.id, on: !t.alert })); s.team = ''; if (t.alert) put({ alert: false }); else again(); }),
            btn('link', 'Unfollow', () => { ask('team_gone', t.id); s.team = ''; change({ teams: teams.filter(x => x !== t) }); }));
          box.append(line);
        }
        if (t.waits) return waits(t.bad);
        if (!t.last && !t.next) return box.append(el('div', 'soft', 'No games to show right now.'));
        if (t.last) box.append(match(t.last, t.from));
        if (t.next) box.append(match(t.next, t.from));
      });
      if (s.adding) {
        part('Follow a team');
        const note1 = el('div', 'soft'), close = () => Object.assign(s, { adding: false, found: [], says: '' });
        const f = form('Team or tennis player', 'Find', name => { s.found = []; s.says = 'Searching…'; ask('team_find', name); say(note1, s.says); });
        f.field.autocapitalize = 'words';
        say(note1, s.says || '');
        box.append(f, note1);
        (s.found || []).forEach(t => {
          const id = t.at + '/' + (t.s || t.n), pick = btn('wrow', undefined, () => { close(); ask('team', JSON.stringify(t)); if (teams.some(x => x.id === id)) again(); else change({ teams: [...teams, { id, n: t.n, of: t.of, waits: true }] }); }), words = el('div', 'grow');
          words.append(el('div', '', t.n), el('div', 'soft', t.of));
          pick.append(words);
          box.append(pick);
        });
        box.append(link0('Cancel', () => { close(); again(); }));
      }

      // ---- the leagues
      w.leagues.forEach(l => {
        const all = s.open === l.k, done = l.done || [], next = l.next || [], a = done.slice(0, all ? 40 : 3), b = next.slice(0, all ? 40 : done.length ? 1 : 3);
        part([l.n, (done[0] || next[0] || {}).r].filter(Boolean).join(' · '));
        if (l.waits) return waits(l.bad);
        if (l.races) {
          from.add(l.from);
          const last = l.races.filter(r => r.f).pop(), coming = l.races.find(r => !r.f && r.d > now);
          if (last) {
            box.append(el('div', '', `${last.n}, ${new Date(last.d).toLocaleDateString(undefined, { month: 'short', day: 'numeric' })}`));
            last.top.slice(0, all ? 10 : 3).forEach((r, i) => {
              const row = el('div', 'wrow'), words = el('div', 'grow');
              words.append(el('div', '', r[0]), el('div', 'soft', r[1]));
              const place = el('div', 'soft', String(i + 1));
              place.style.minWidth = '1.2em';
              row.append(place, words, el('div', 'soft', r[2]));
              box.append(row);
            });
          }
          if (coming) { const d = new Date(new Date(coming.d).setHours(0, 0, 0, 0)); box.append(el('div', 'soft', `Next: ${coming.n}, ${plainDay(d)}, ${time(coming.d)}`)); }
          if (last && last.top.length > 3) box.append(link0(all ? 'Show fewer' : 'Show the first ten', () => { s.open = all ? '' : l.k; again(); }));
          if (!last && !coming) box.append(el('div', 'soft', 'No races to show right now.'));
          return;
        }
        if (!done.length && !next.length) { box.append(el('div', 'soft', 'No games to show right now.')); return; }
        a.forEach(m => box.append(match(m, l.from)));
        if (b.length && a.length) { const t = el('div', 'soft', 'Coming up'); t.style.marginTop = '6px'; box.append(t); }
        b.forEach(m => box.append(match(m, l.from)));
        if (a.length + b.length < done.length + next.length || all) box.append(link0(all ? 'Show fewer' : `Show all ${done.length + next.length}`, () => { s.open = all ? '' : l.k; again(); }));
      });
      if (google.length) {
        const some = el('div', 'choices');
        part('Scores on Google');
        google.forEach(name => { const a = away('https://www.google.com/search?q=' + encodeURIComponent(name + ' scores'), name, 'pill'); a.style.cssText += ';display:inline-flex;align-items:center;color:inherit'; some.append(a); });
        box.append(some);
      }
      const last = el('div', 'row wrap');
      if (!s.adding) last.append(teams.length < 12 ? btn('link', 'Follow a team', () => { s.adding = true; again(); HOSTS.scores.querySelector('input').focus(); }) : '');
      last.append(btn('link', 'Change leagues', () => { s.pick = true; s.adding = false; again(); }));
      last.style.marginLeft = '-6px';
      box.append(last);

      // ---- whose work it is
      const by = [], lic = (href, text) => away(href, text);
      if (from.has('SportScore')) by.push(['Powered by ', away('https://sportscore.com/', 'SportScore'), '. ']);
      if (from.has('OpenLigaDB')) by.push(['Soccer results from ', away('https://www.openligadb.de/', 'OpenLigaDB'), ' (', lic('https://opendatacommons.org/licenses/odbl/1-0/', 'ODbL'), '), where volunteers add them. ']);
      if (from.has('nflverse')) by.push(['NFL from ', away('https://github.com/nflverse/nflverse-data', 'nflverse'), ' (', lic('https://creativecommons.org/licenses/by/4.0/', 'CC BY'), '), soon after each game. ']);
      if (from.has('Wikipedia')) by.push(['Hockey, baseball, and college football from the season pages on ', away('https://en.wikipedia.org/', 'Wikipedia'), ' (', lic('https://creativecommons.org/licenses/by-sa/4.0/', 'CC BY-SA'), '), mostly by the next day. ']);
      if (from.has('Jolpica')) by.push(['Formula 1 from ', away('https://github.com/jolpica/jolpica-f1', 'Jolpica'), ' (', lic('https://creativecommons.org/licenses/by-nc-sa/4.0/', 'CC BY-NC-SA'), '). ']);
      if (by.length) foot(box, ...by.flat());
    },

    // The next episode of each show, in the phone's own time. Streaming services only name the day
    shows: (box, w, s, again) => {
      const now = Date.now(), change = list => { data.widgets.shows = { ...w, list }; again(); };
      const poster = t => {
        const frame = el('span');
        frame.style.cssText = `flex:0 0 40px;height:56px;border-radius:${c.corners < 0 ? 6 : Math.min(c.corners, 8)}px;overflow:hidden;background:${c.page}`;
        if (t.i && opts().pictures !== false) {
          const img = el('img');
          img.alt = ''; img.loading = 'lazy'; img.referrerPolicy = 'no-referrer';
          img.style.cssText = 'display:block;width:100%;height:100%;object-fit:cover';
          img.addEventListener('error', () => img.remove());
          img.src = t.i;
          frame.append(img);
        }
        return frame;
      };
      const long = e => (e.min || 30) * 6e4, which = e => (e.no ? `S${e.s} E${e.no}` : 'Special') + (e.e ? ` · ${e.e}` : '');
      const dayOn = e => plainDay(e.day ? dayOf(e.day) : new Date(new Date(e.d).setHours(0, 0, 0, 0)));
      const when = e => e.day ? dayOn(e) : e.d <= now && now - e.d < long(e) ? 'On now' : `${dayOn(e)}, ${time(e.d)}`;
      const out = e => e.day ? daysTo(dayOf(e.day)) < 0 : now - e.d >= long(e);
      w.list.slice(0, s.more ? 99 : 5).forEach(t => {
        const open = s.open === t.id, row = btn('wrow', undefined, () => { s.open = open ? 0 : t.id; again(); }), words = el('div', 'grow');
        const next = t.next && !out(t.next) ? t.next : null, last = t.next && out(t.next) ? t.next : t.last;
        words.append(el('div', '', t.n));
        if (t.waits) words.append(el('div', 'soft', t.bad ? 'Couldn’t get the dates. The app will try again soon.' : 'Loading…'));
        else if (next) {
          const at = el('div', '', when(next));
          at.style.cssText = `font-size:14px;font-weight:600;color:${c.accent}`;
          words.append(at, el('div', 'soft', which(next) + (t.on ? ` · ${t.on}` : '')));
        } else words.append(el('div', 'soft', t.over ? 'This show has ended.' : last ? `Last one: ${which(last)}, ${dayOn(last).replace(/^(To|Yes)/, x => x.toLowerCase())}. No new date yet.` : 'No date for the next episode yet.'));
        row.style.alignItems = 'flex-start';
        row.append(poster(t), words);
        row.setAttribute('aria-expanded', open);
        box.append(row);
        if (!open) return;
        const line = el('div', 'row wrap');
        if (!t.over || t.alert) line.append(btn('link', t.alert ? 'Stop alerts' : 'Tell me when it’s on', () => { ask('show_alert', JSON.stringify({ id: t.id, on: !t.alert })); s.open = 0; if (t.alert) change(w.list.map(x => x === t ? { ...t, alert: false } : x)); else again(); }));
        line.append(btn('link', 'Remove', () => { s.open = 0; ask('show_gone', String(t.id)); change(w.list.filter(x => x !== t)); }));
        const page = away(next && next.u || t.u || 'https://www.tvmaze.com/shows/' + t.id, 'More on TVmaze', 'link');
        page.style.cssText += ';display:inline-flex;align-items:center';
        line.append(page);
        box.append(line);
      });
      const last = el('div', 'row wrap');
      last.style.marginLeft = '-6px';
      if (w.list.length > 5) last.append(btn('link', s.more ? 'Show fewer' : `Show all ${w.list.length}`, () => { s.more = !s.more; again(); }));
      if (!s.adding && w.list.length) {
        if (w.list.length < w.most) last.append(btn('link', '+ Add a show', () => { s.adding = true; again(); HOSTS.shows.querySelector('input').focus(); }));
      } else {
        const note1 = el('div', 'soft'), close = () => Object.assign(s, { adding: false, found: [], says: '' });
        if (!w.list.length) box.append(el('div', 'soft', 'Which shows do you watch? You’ll see here when the next episode comes.'));
        const f = form('Show name', 'Find', name => { s.found = []; s.says = 'Searching…'; ask('show_find', name); say(note1, s.says); });
        f.field.autocapitalize = 'words';
        say(note1, s.says || '');
        box.append(f, note1);
        (s.found || []).forEach(t => {
          const pick = btn('wrow', undefined, () => { close(); ask('show', JSON.stringify(t)); if (w.list.some(x => x.id === t.id)) again(); else change([...w.list, { ...t, waits: true }]); }), words = el('div', 'grow');
          words.append(el('div', '', t.n), el('div', 'soft', t.of));
          pick.append(poster(t), words);
          box.append(pick);
        });
        if (w.list.length) last.append(btn('link', 'Cancel', () => { close(); again(); }));
      }
      if (last.firstChild) box.append(last);
      foot(box, 'Dates from ', away('https://www.tvmaze.com/', 'TVmaze'), ' (', away('https://creativecommons.org/licenses/by-sa/4.0/', 'CC BY-SA'), '). ');
    }
  };
  // The clocks go on, and an event that ended leaves
  setInterval(() => { if (ready && folded && scroller().scrollTop < 80) Object.keys(CLOCKED).forEach(k => drawOne(k)); }, 5000);

  const drawTop = () => { place(); drawCounts(); drawRecap(); drawDay(); drawWidgets(); };

  // ---- hold a widget to move it --------------------------------------------------------------
  // The finger must rest first, so that a scroll, a tap and the swipe that closes the feed stay what they are. The
  // widget then follows the finger, and the one it passes changes places with it

  const REST = 420, SLOP = 10, EDGE = 120;
  let aim = null, letGoAt = 0;
  const tops = k => HOSTS[k].offsetTop, highs = k => HOSTS[k].offsetHeight;
  const standing = () => (wd().order || []).filter(k => HOSTS[k] && highs(k) > 0); // one with nothing to show has no height
  const smooth = () => opts().animate !== false && !!top.animate;
  const slide = (host, by, ms) => {
    if (host.__slide) host.__slide.cancel();
    host.__slide = Math.abs(by) > 0.5 && smooth() ? host.animate([{ transform: `translateY(${by}px)` }, { transform: 'none' }], { duration: ms, easing: 'cubic-bezier(.2,.8,.2,1)' }) : null;
    return host.__slide;
  };
  // What the app sends can be older than what the finger just did
  const keepOrder = now => {
    const mine = wd().order;
    if (now && now.order && mine && (held || Date.now() - letGoAt < 3000) && now.order.length === mine.length && mine.every(k => now.order.includes(k))) now.order = mine;
    return now;
  };
  const noAim = () => { if (aim) { clearTimeout(aim.timer); aim = null; } };
  const pickUp = () => {
    const { k, x, y } = aim, host = HOSTS[k], all = standing();
    aim = null;
    if (all.length < 2 || !all.includes(k)) return;
    const field = document.activeElement;
    if (field && field.tagName === 'INPUT') field.blur();
    all.forEach(o => slide(HOSTS[o], 0));
    held = { k, host, x, y, now: y, went: false, scroll: scroller().scrollTop, from: tops(k), by: 0, before: wd().order, last: 0, frame: 0 };
    if (window.GlassBridge && window.GlassBridge.widgetHeld) window.GlassBridge.widgetHeld();
    document.documentElement.classList.add('mine-moving');
    host.classList.toggle('mine-soft', smooth());
    host.classList.add('mine-held');
    held.frame = requestAnimationFrame(frame);
  };
  const trade = (one, down) => {
    const rest = standing().filter(k => k !== held.k), was = rest.map(k => HOSTS[k].getBoundingClientRect().top);
    top.insertBefore(HOSTS[one], down ? held.host : held.host.nextSibling);
    const order = wd().order.filter(k => k !== one);
    order.splice(order.indexOf(held.k) + (down ? 0 : 1), 0, one);
    data.widgets.order = order;
    placed = order.join();
    rest.forEach(k => { if (HOSTS[k].__slide) HOSTS[k].__slide.cancel(); });
    rest.forEach((k, i) => slide(HOSTS[k], was[i] - HOSTS[k].getBoundingClientRect().top, 220));
    if (window.GlassBridge && window.GlassBridge.tick) window.GlassBridge.tick();
  };
  const follow = () => {
    const h = held, want = h.from + h.now - h.y + scroller().scrollTop - h.scroll;
    for (let n = 0; n < 12; n++) {
      const all = standing(), i = all.indexOf(h.k), next = all[i + 1], prev = all[i - 1];
      if (i < 0) break;
      if (next && want + highs(h.k) > tops(next) + highs(next) / 2) trade(next, true);
      else if (prev && want < tops(prev) + highs(prev) / 2) trade(prev, false);
      else break;
    }
    h.by = want - tops(h.k);
    h.host.style.transform = `translateY(${h.by}px)`;
  };
  // Near an edge of the screen the page goes along
  const frame = at => {
    if (!held) return;
    const page = scroller(), ms = held.last ? Math.min(40, at - held.last) : 0, up = EDGE - held.now, down = held.now - (window.innerHeight - EDGE), all = standing();
    held.last = at;
    const fast = far => ms * Math.min(1, 0.15 + far / 130);
    if (held.went && up > 0 && page.scrollTop > 0) page.scrollTop -= fast(up);
    else if (held.went && down > 0 && all[all.length - 1] !== held.k) page.scrollTop += fast(down);
    follow();
    held.frame = requestAnimationFrame(frame);
  };
  const letGo = back => {
    const h = held;
    if (!h) return;
    if (!back) follow();
    cancelAnimationFrame(h.frame);
    held = null;
    letGoAt = Date.now();
    const was = h.host.getBoundingClientRect().top, changed = !back && wd().order && wd().order.join() !== h.before.join();
    if (back && wd().order) { data.widgets.order = h.before; place(); }
    h.host.style.transform = '';
    h.host.classList.remove('mine-soft', 'mine-held');
    const rest = slide(h.host, was - h.host.getBoundingClientRect().top, 200), over = () => { h.host.style.zIndex = h.host.style.position = ''; if (!held) document.documentElement.classList.remove('mine-moving'); };
    if (rest) { h.host.style.position = 'relative'; h.host.style.zIndex = 7; rest.onfinish = rest.oncancel = over; } else over();
    if (changed) ask('widget_order', wd().order.join());
    if (behind) { behind = false; drawSky(); if (scroller().scrollTop < 80) drawTop(); else late = true; }
  };
  top.addEventListener('touchstart', e => {
    noAim();
    if (held) { letGo(); return; }
    const t = e.target, k = Object.keys(HOSTS).find(o => HOSTS[o].contains(t));
    if (!k || e.touches.length !== 1 || opts().hold === false || t.closest('input,form,.month') || typing(document.body) || skyForm || editing) return;
    aim = { k, x: e.touches[0].clientX, y: e.touches[0].clientY, timer: setTimeout(pickUp, REST) };
  }, { passive: true });
  top.addEventListener('touchmove', e => {
    const f = e.touches[0];
    if (held) {
      if (e.touches.length > 1 || !e.cancelable) { letGo(); return; }
      e.preventDefault();
      held.now = f.clientY;
      if (Math.abs(f.clientY - held.y) > SLOP) held.went = true;
    } else if (aim && (e.touches.length > 1 || Math.hypot(f.clientX - aim.x, f.clientY - aim.y) > SLOP)) noAim();
  }, { passive: false });
  top.addEventListener('touchend', e => { noAim(); if (held) { if (e.cancelable) e.preventDefault(); letGo(); } }, { passive: false });
  top.addEventListener('touchcancel', () => { noAim(); letGo(true); }, { passive: true });
  window.addEventListener('scroll', noAim, { passive: true });
  // Letting go is no tap, and a long press opens nothing
  top.addEventListener('click', e => { if (Date.now() - letGoAt < 350) { e.preventDefault(); e.stopPropagation(); } }, true);
  top.addEventListener('contextmenu', e => { if (opts().hold !== false && !e.target.closest('input')) e.preventDefault(); });

  // ---- sites -----------------------------------------------------------------------------

  const WORDS = {
    OK: '', ALREADY: 'You already added that one.', REDDIT: 'Reddit stopped offering feeds in November 2026, so it can’t be added.',
    NO_FEED: 'Couldn’t find a feed on that site. If you know the feed’s address, paste it here.',
    NO_CHANNEL: 'Couldn’t find a YouTube channel with that name. Check the spelling, or paste the link to the channel.',
    CHANNEL_UNREADABLE: 'Couldn’t load that channel from YouTube. Try again later, or paste the link to the channel.',
    NO_ANSWER: 'Couldn’t reach that site. Check the address and your connection.',
    NOT_AN_ADDRESS: 'Enter a site like example.com, or a YouTube channel like @name.', TOO_MANY: 'Your list is full. Remove a site first.',
    NO_NEWS: 'No news found for that. Try different words.',
    NO_PERSON: 'Couldn’t find that person. Check the name, like @name.bsky.social or @name@mastodon.social.',
    NO_PROJECT: 'Couldn’t find that project. Check the name, like owner/project.',
    BROKE: 'Something went wrong. If it keeps happening, copy the diagnostics under Backup and help.'
  };
  const note = el('div', 'soft'), adder = el('div', 'box'), bar = el('div'), alone = el('div', 'row'), names = el('div'), views = el('div');
  views.id = 'mine-views'; bar.id = 'mine-bar'; alone.id = 'mine-alone';
  // The buttons above the stories: an icon with a word under it, always in one row
  const ICONS = {
    add: 'M12 5v14M5 12h14', close: 'M6 6l12 12M18 6L6 18',
    search: 'M10.5 4a6.5 6.5 0 1 0 0 13a6.5 6.5 0 1 0 0-13M15.5 15.5L20 20',
    radio: 'M4 15v-2a8 8 0 0 1 16 0v2M4 15h3v5H6a2 2 0 0 1-2-2zM20 15h-3v5h1a2 2 0 0 0 2-2z',
    briefing: 'M3 18h18M6.5 14.5a5.5 5.5 0 0 1 11 0M12 3v3M4.2 7.2l2 2M19.8 7.2l-2 2M8 21h8',
    widgets: 'M4.5 4H10v7H4.5zM14 4h5.5v4H14zM14 12h5.5v8H14zM4.5 15H10v5H4.5z',
    countdown: 'M6.5 4h11M6.5 20h11M8 4v3.5l4 4.5 4-4.5V4M8 20v-3.5l4-4.5 4 4.5V20',
    surprise: 'M7 4h10a3 3 0 0 1 3 3v10a3 3 0 0 1-3 3H7a3 3 0 0 1-3-3V7a3 3 0 0 1 3-3zM9 9v.01M15 9v.01M12 12v.01M9 15v.01M15 15v.01',
    sites: 'M9 7h11M9 12h11M9 17h11M4.5 7v.01M4.5 12v.01M4.5 17v.01'
  };
  const icon = (kind, word, says, press, open) => {
    const b = btn('ico', undefined, press), NS = 'http://www.w3.org/2000/svg', svg = document.createElementNS(NS, 'svg'), path = document.createElementNS(NS, 'path');
    svg.setAttribute('viewBox', '0 0 24 24'); svg.setAttribute('aria-hidden', 'true');
    path.setAttribute('d', ICONS[open ? 'close' : kind]);
    svg.append(path);
    b.append(svg, el('span', '', open ? 'Close' : word));
    b.setAttribute('aria-label', says);
    if (open !== undefined) b.setAttribute('aria-expanded', open);
    bar.append(b);
  };
  // With large text or many buttons the words don't fit next to each other. Then they get smaller first, and go if that isn't enough
  const fitBar = () => { bar.className = ''; ['tight', 'bare'].forEach(k => { if (bar.scrollWidth > bar.clientWidth + 1) bar.className = k; }); };
  window.addEventListener('resize', fitBar, { passive: true });
  let adding = false, listing = false, moving = null;
  // Everything, only videos, or one of the person's groups. The choice is kept for the next time
  const VIDEOS = '*videos', PODCASTS = '*podcasts', PHONE = '*phone', PEOPLE = '*people';
  let phone = new Set(), off = false; // what can be read or heard without a connection, and whether there's none now
  const isVideo = u => /^https?:\/\/((www\.|m\.)?youtube\.com\/(watch\?|shorts\/|live\/)|youtu\.be\/)/.test(u);
  const groups = () => [...new Set(data.sites.map(s => s.group).filter(Boolean))].sort((a, b) => a.localeCompare(b));
  // Why the order is another one than usual, at this time of day
  const lead = el('div', 'soft');
  lead.id = 'mine-lead';
  const drawLead = () => {
    const words = { news: data.weather ? 'news and weather first' : 'news first', fun: 'comics and videos first', sound: 'podcasts first' }[data.lead];
    lead.textContent = '';
    lead.style.display = words && !view && !only && !found && data.stories.length ? '' : 'none';
    if (words) lead.append(el('span', '', `${data.mode}: ${words}`), btn('link', 'Change', () => ask('modes')));
  };
  const choose = v => { if (found) window.__search.toggle(false); view = v; only = null; say(trouble, ''); ask('view', v); drawTools(); scroller().scrollTop = 0; draw(); };
  const drawViews = () => {
    const all = [['', 'All']], videos = data.stories.filter(s => isVideo(s.u)).length;
    if (videos && videos < data.stories.length) all.push([VIDEOS, 'Videos']);
    const heard = data.stories.filter(s => s.a).length;
    if (heard && heard < data.stories.length) all.push([PODCASTS, 'Podcasts']);
    const posts = data.stories.filter(s => s.p === 'post').length;
    if (posts && posts < data.stories.length) all.push([PEOPLE, 'People']);
    if (phone.size && data.stories.some(s => phone.has(s.u))) all.push([PHONE, 'On phone']);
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
    const f = form('New group, like Comics', 'Add', put);
    f.field.maxLength = 24; f.field.autocapitalize = 'words';
    box.append(f);
    return box;
  };
  const adderForm = form('example.com, @channel, or a link', 'Add', v => { say(note, 'Adding…'); ask('add', v); });
  adder.append(el('div', '', 'Add a website or a YouTube channel'), el('div', 'soft', 'New stories and videos will show up here.'), adderForm, note);
  const topicNote = el('div', 'soft');
  const topicForm = form('comics, Android, your team', 'Follow', v => { say(topicNote, 'Looking for news…'); ask('topic', v); });
  const topicTitle = el('div', '', 'Or follow a topic');
  topicTitle.style.marginTop = '14px';
  // Or let the app find them. The switch itself is in the settings, with everything there is to know about it
  const learn = btn('link', '', () => ask('interests'));
  learn.style.padding = '0';
  adder.append(topicTitle, el('div', 'soft', 'Get news about it from many sites, through Bing News.'), topicForm, topicNote, learn);
  // A show by its name. Only the words that were typed go to Apple's list of podcasts
  const showTitle = el('div', '', 'Or find a podcast'), showNote = el('div', 'soft'), shows = el('div');
  const showForm = form('Podcast name', 'Find', v => { shows.textContent = ''; say(showNote, 'Searching…'); ask('podcast', v); });
  showTitle.style.marginTop = '14px';
  adder.append(showTitle, el('div', 'soft', 'Episodes play right here in the feed. The search uses Apple Podcasts.'), showForm, showNote, shows);
  say(showNote, '');
  const podcasts = (found) => {
    shows.textContent = '';
    if (found === 'none') { say(showNote, 'Couldn’t connect. Check your connection and try again.'); return; }
    say(showNote, found.length ? 'Pick one:' : 'No podcast found with that name.');
    found.forEach(p => {
      const row = el('div', 'site'), pick = btn('', undefined, () => { shows.textContent = ''; say(showNote, `Adding ${p.t}…`); adding = true; ask('add', p.feed); });
      pick.append(el('div', '', p.t), el('div', 'soft', p.by));
      row.append(pick);
      shows.append(row);
    });
  };
  // A person or a project: by its full name at once, and otherwise from a list of those that fit
  const LOOKS = {};
  const lookFor = (kind, title, about, hint, none) => {
    const head = el('div', '', title), it = { note: el('div', 'soft'), list: el('div'), none };
    head.style.marginTop = '14px';
    it.form = form(hint, 'Find', v => { it.list.textContent = ''; say(it.note, 'Searching…'); ask(kind, v); });
    adder.append(head, el('div', 'soft', about), it.form, it.note, it.list);
    say(it.note, '');
    LOOKS[kind] = it;
  };
  lookFor('person', 'Or follow a person', 'Their posts on Bluesky or Mastodon show up here. You don’t need an account.', 'Name, or @name@mastodon.social', 'Nobody on Bluesky has that name. For Mastodon, type the whole name, like @name@mastodon.social.');
  lookFor('project', 'Or follow an app or project on GitHub', 'Every new release shows up here.', 'Name, or owner/project', 'No project found with that name.');
  const people = ({ w, found }) => {
    const it = LOOKS[w];
    if (!it) return;
    it.list.textContent = '';
    if (!found) { say(it.note, 'Couldn’t connect. Check your connection and try again.'); return; }
    say(it.note, found.length ? 'Pick one:' : it.none);
    found.forEach(p => {
      const row = el('div', 'site'), pick = btn('', undefined, () => { it.list.textContent = ''; say(it.note, `Adding ${p.t}…`); ask('follow', JSON.stringify({ w, u: p.feed })); });
      pick.append(el('div', '', p.t), el('div', 'soft', p.by));
      row.append(pick);
      it.list.append(row);
    });
  };
  const followed = ({ w, how }) => {
    const it = LOOKS[w];
    if (!it) return;
    say(it.note, how === 'OK' ? '' : WORDS[how] || WORDS.BROKE);
    if (how === 'OK') { it.form.field.value = ''; adding = false; drawTools(); }
  };
  // Only on an empty page. Nothing is followed without a tap
  const ideas = el('div'), chips = el('div'), older = btn('link', '', () => ask('backup'));
  chips.id = 'mine-ideas';
  ['Android', 'Comics', 'Movies', 'Gaming', 'Space', 'Science', 'Soccer', 'Cooking'].forEach(t => {
    const b = btn('pill', t, () => { say(topicNote, `Looking for news about ${t}…`); ask('topic', t); });
    b.setAttribute('aria-label', 'Follow ' + t);
    chips.append(b);
  });
  const ideasTitle = el('div', 'soft', 'Or start with one of these:');
  ideasTitle.style.marginTop = '14px';
  older.style.padding = '0';
  ideas.append(ideasTitle, chips, older);
  adder.append(ideas);
  const other = btn('link', 'Import a list from another app', () => ask('list'));
  other.style.padding = '0';
  adder.append(other);
  say(topicNote, '');
  say(note, '');
  adder.style.display = 'none'; // until it is known that there are no sites
  tools.append(bar, adder, names, alone, views, lead);
  const trouble = el('div', 'soft');
  say(trouble, '');
  tools.append(trouble);
  const talkAt = el('div');
  tools.append(talkAt);
  // Says at a glance whether a site gives anything, and how long ago it last did
  const holds = (s) => s.count === undefined ? s.host : !s.count ? 'No stories yet' : `${s.count} ${s.kind === 'post' ? 'post' : s.kind === 'release' ? 'release' : s.host === 'youtube.com' ? 'video' : s.sound ? 'episode' : s.count === 1 ? 'story' : 'storie'}${s.count === 1 ? '' : 's'}, newest ${age({ d: s.newest }) || 'today'}`;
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
    say(trouble, site.count ? `Added ${site.title}: ${holds(site)}. Tap Show all to see your other sites too.` : `Added ${site.title}, but it has no stories right now. New ones will show up here.`);
  };
  const drawTools = () => {
    const empty = !data.sites.length;
    bar.textContent = '';
    icon('add', 'Add', adding && !empty ? 'Close adding' : 'Add a site or topic', () => { adding = !adding; say(note, ''); say(topicNote, ''); drawTools(); if (adding || !data.sites.length) adderForm.field.focus(); }, adding && !empty);
    icon('search', 'Search', 'Search', () => window.__search.toggle());
    if (opts().radio && !empty && window.GlassBridge && window.GlassBridge.radio) icon('radio', 'Radio', 'My radio', () => window.GlassBridge.radio());
    if (opts().briefing && (!empty || data.weather) && window.GlassBridge && window.GlassBridge.briefing) icon('briefing', 'Briefing', 'Read me my briefing', () => window.GlassBridge.briefing());
    if (data.widgets) icon('widgets', 'Widgets', 'Widgets', () => ask('widgets'));
    alone.textContent = '';
    if (!empty) {
      if (data.counts && !data.counts.length) icon('countdown', 'Countdown', 'Add a countdown', () => edit({}));
      if (opts().surprise) icon('surprise', 'Surprise', 'Surprise me', () => { if (window.__feedSurprise && !window.__feedSurprise()) say(trouble, 'You’ve already seen every story here.'); });
      icon('sites', 'Sites', listing ? 'Close my sites' : `My sites (${data.sites.length})`, () => { listing = !listing; drawTools(); }, listing);
      const one = only && data.sites.find(s => s.id === only);
      if (only) alone.append(el('span', 'soft grow', one ? `Only ${one.title}` : ''), btn('link', 'Show all', () => { only = null; say(trouble, ''); drawTools(); draw(); }));
    }
    alone.style.display = alone.firstChild ? '' : 'none';
    fitBar();
    drawViews();
    adder.style.display = adding || empty ? '' : 'none';
    ideas.style.display = empty ? '' : 'none';
    learn.textContent = opts().learn ? 'Learn my interests is on' : 'Or let the feed learn my interests';
    older.textContent = data.backup ? `Restore your backup from ${new Date(data.backup).toLocaleDateString(undefined, { month: 'short', day: 'numeric' })}` : 'Have a backup? Restore your sites';
    names.textContent = '';
    if (listing && !empty) {
      const box = el('div', 'box');
      data.sites.forEach(s => {
        const row = el('div', s.canAlert ? 'site many' : 'site');
        const show = btn('', undefined, () => { only = only === s.id ? null : s.id; listing = false; say(trouble, ''); drawTools(); draw(); });
        show.append(el('div', '', s.title), el('div', 'soft', (s.group ? s.group + '. ' : '') + (s.auto ? 'Topic, found for you. ' : s.topic ? 'Topic. ' : '') + holds(s)));
        const into = btn('link', 'Group', () => { moving = moving === s.id ? null : s.id; drawTools(); });
        into.setAttribute('aria-label', 'Group for ' + s.title);
        const gone = btn('link', 'Remove', () => { if (only === s.id) only = null; ask('remove', s.id); });
        gone.setAttribute('aria-label', 'Remove ' + s.title);
        // A topic that came by itself can stay for good, or go for good
        const keep = s.auto && btn('link', 'Keep', () => ask('keep', s.id));
        if (keep) keep.setAttribute('aria-label', 'Keep ' + s.title);
        row.append(show);
        if (s.canAlert) {
          const bell = btn('link', s.alert ? 'Alerts on' : 'Alerts off', () => ask('alert', JSON.stringify({ id: s.id, on: !s.alert })));
          bell.setAttribute('aria-pressed', !!s.alert);
          bell.setAttribute('aria-label', 'Alerts for ' + s.title);
          if (!s.alert) bell.style.color = c.soft;
          row.append(bell, el('span', 'grow'));
        }
        if (keep) row.append(keep); else row.append(into);
        row.append(gone);
        box.append(row);
        if (moving === s.id) box.append(groupsFor(s));
      });
      if (data.recap) {
        const b = btn('link', 'See my reading recap', () => { recapOpen = true; recapDrawn = ''; listing = false; drawTools(); drawRecap(); scroller().scrollTop = 0; });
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
    if (at === -1) return 'Played';
    return !s.len ? (at ? 'Started' : '') : at ? min(Math.max(60, s.len - at)) + ' left' : min(s.len);
  };
  // ---- the same story from several sites --------------------------------------------------
  // The app finds them by their headlines. The first one is the card, and the others are listed inside it

  const also = new Map(); // a story, and the others that tell the same
  const hides = s => !!window.__feedHides && window.__feedHides({ t: s.o ? s.t + ' ' + s.o : s.t, s: s.s, u: s.u, p: s.p });
  const fold = all => {
    also.clear();
    const first = new Map();
    return all.filter(s => {
      if (s.k === undefined || hides(s)) return true;
      const lead = first.get(s.k);
      if (!lead) { first.set(s.k, s); return true; }
      if (!also.has(lead)) also.set(lead, []);
      also.get(lead).push(s);
      return false;
    });
  };
  const sameLine = others => {
    const box = el('div', 'same'), names = others.map(s => s.s), n = names.length;
    const line = btn('', undefined, () => {
      const on = line.getAttribute('aria-expanded') !== 'true';
      line.setAttribute('aria-expanded', on);
      box.classList.toggle('move', opts().animate !== false);
      if (!on) { box.querySelectorAll('a').forEach(a => a.remove()); return; }
      others.forEach(s => {
        const a = el('a'), old = age(s);
        a.href = s.u;
        a.setAttribute('data-same', '');
        a.__story = { t: s.t, s: s.s };
        a.__s = s;
        a.append(el('b', '', s.t), el('span', 'soft', old ? `${s.s} · ${old}` : s.s));
        box.append(a);
      });
      if (window.__feedDimSame) window.__feedDimSame(box);
    });
    line.setAttribute('aria-expanded', 'false');
    line.append(el('span', '', `Also on ${names[0]}${n === 1 ? '' : n === 2 ? ` and ${names[1]}` : ` and ${n - 1} more sites`}`));
    box.append(line);
    return box;
  };
  // Hiding a site takes its story out of a card, and never the others with it. An undo puts it back
  const restack = () => list.querySelectorAll('.card').forEach(box => {
    const all = box.__stack;
    if (!all) return;
    const left = all.slice(1).filter(s => !hides(s)), away = hides(all[0]), key = away + left.map(s => s.u).join(' ');
    if (key === box.__stackKey) return;
    box.__stackKey = key;
    const old = box.querySelector('.same'), open = old && old.querySelector('a');
    if (old) old.remove();
    if (box.__heir) { box.__heir.remove(); box.__heir = null; }
    if (away) {
      if (left.length) { also.set(left[0], left.slice(1)); box.__heir = card(left[0]); box.after(box.__heir); }
    } else if (left.length) {
      const now = sameLine(left);
      box.append(now);
      if (open) now.firstChild.click();
    }
  });

  const card = (s) => {
    const box = el('article', 'card'), a = el('a');
    a.href = s.u;
    if (s.a) { a.setAttribute('data-sound', ''); box.classList.add('little'); }
    if (s.p) box.__named = true;
    if (s.p === 'post') { a.setAttribute('data-post', ''); box.classList.add('post'); }
    if (s.p === 'release') box.classList.add('little', 'small');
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
    // What is new in a release stands beside its picture, under the name
    const inside = s.p === 'release' ? el('div', 'words') : a;
    if (inside !== a) a.append(inside);
    inside.append(name);
    window.__search.dress(a, name.firstChild, s);
    if (s.cap) inside.append(el('div', 'cap', s.cap));
    const meta = el('div', 'meta'), old = age(s);
    meta.append(el('span', '', s.q ? `${s.s}${s.s ? ' · ' : ''}Highlight` : s.saved ? `${s.s || 'Read later'}${s.s ? ' · Read later' : ''}` : s.about ? `${s.s} · ${s.about}` : s.on ? `${s.s} · ${s.on}` : s.s));
    if (old) meta.append(el('span', '', old));
    if (s.a) meta.append(el('span', '', lasts(s)));
    const others = also.get(s);
    if (others && others.length) {
      // Its own box, so that words over a picture stay over it when the list below opens
      const face = el('div', 'face');
      face.append(a, meta);
      box.append(face, sameLine(others));
      box.__stack = [s, ...others];
      box.__stackKey = false + others.map(o => o.u).join(' ');
    } else box.append(a, meta);
    box.__s = s;
    if (s.o) turner(box);
    box.__link = s.u;
    box.__sound = !!s.a;
    mark(box);
    return box;
  };
  // ---- headlines from other languages -------------------------------------------------------
  // The app translates them while they show. A small button with two letters goes to the site's own words and back

  const turner = box => {
    const s = box.__s, words = box.querySelector('h3 span');
    const b = btn('turn', '', () => { s.raw = !s.raw; put(); });
    const put = () => {
      const now = s.raw ? s.o : s.t;
      // A search has marked some of its words
      if (words.textContent !== now) words.textContent = now;
      b.textContent = s.raw ? 'EN' : s.c || '…';
      b.setAttribute('aria-label', s.raw ? 'Show it in English' : `Translated from ${s.l}. Show the original`);
    };
    box.__also = s.t + ' ' + s.o;
    box.querySelector('.meta').append(b);
    put();
  };
  const english = now => {
    const put = s => { const e = !s.o && now[s.t]; if (!e || !e.e) return false; s.o = s.t; s.t = e.e; s.l = e.l; s.c = e.c; return true; };
    const all = new Set(data.stories.filter(put));
    if (found) found.forEach(s => { if (put(s)) all.add(s); });
    if (!all.size) return;
    const soft = e => { if (opts().animate === false) return; e.classList.add('turned'); setTimeout(() => e.classList.remove('turned'), 500); };
    list.querySelectorAll('.card').forEach(box => { if (all.has(box.__s) && !box.querySelector('.turn')) { turner(box); soft(box); } });
    list.querySelectorAll('.same a').forEach(a => { if (!all.has(a.__s)) return; a.querySelector('b').textContent = a.__s.t; a.__story = { t: a.__s.t, s: a.__s.s }; soft(a.parentElement); });
    if (window.__feedToolsRun) window.__feedToolsRun();
  };
  // Each is asked for once, a little before it comes into view
  let wanted = new Set();
  const wantEnglish = all => {
    if (!opts().english) return;
    const some = all.slice(Math.max(0, drawn - 20), drawn + 20).flatMap(s => [s, ...(also.get(s) || [])]).filter(s => !s.o && !s.q && !s.saved && !wanted.has(s.u));
    if (!some.length) return;
    some.forEach(s => wanted.add(s.u));
    ask('english', JSON.stringify(some.map(s => s.u)));
  };
  const talk = el('div', 'box');
  talk.style.display = 'none';
  const language = now => {
    talk.textContent = '';
    talk.style.display = now.is ? '' : 'none';
    if (!now.is) return;
    const line = el('div', 'row wrap'), press = (text, what) => line.append(btn('link', text, () => ask('language', JSON.stringify({ do: what, l: now.l }))));
    const words = {
      ask: `Some headlines here are in ${now.n}. Your phone can turn them into English by itself. It first needs to download the language from Mozilla, the makers of Firefox: ${now.mb} MB, just this once.${now.metered ? ' You’re on mobile data right now.' : ''}`,
      loading: `Downloading ${now.n}: ${now.got} of ${now.all} MB`,
      download: `${now.n || 'The language'} couldn’t be downloaded. Check your connection and try again.`,
      room: 'Your phone doesn’t have enough free space for this language.',
      memory: 'Your phone doesn’t have enough free memory to translate headlines right now. Close a few other apps and try again.',
      fault: 'The headlines couldn’t be translated. If that keeps happening, update “Android System WebView” in the Play Store.'
    };
    talk.append(el('div', '', words[now.is]));
    if (now.is === 'ask') { press('Download', 'load'); press(`Leave ${now.n} as it is`, 'skip'); }
    else if (now.is === 'loading') press('Stop', 'stop');
    else press('Try again', 'again');
    talk.append(line);
  };

  // A small arrow into a tray: this one opens without a connection. While there is one, only episodes show it, where
  // it saves data to know. On every story it would only be noise
  const mark = box => {
    const on = (off || box.__sound) && phone.has(box.__link), meta = box.querySelector('.meta'), now = meta.querySelector('.here');
    if (on === !!now) return;
    if (now) return now.remove();
    const sign = el('span', 'here');
    sign.setAttribute('role', 'img');
    sign.setAttribute('aria-label', 'Saved on your phone');
    meta.children[0].after(sign);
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
        button = btn('link', 'Unmute', () => { on = !on; button.textContent = on ? 'Mute' : 'Unmute'; window.GlassBridge.videoSound(on); });
        button.classList.add('sound');
        at.closest('.card').querySelector('.meta').append(button);
      },
      stopped: id => { if (at && idOf(at.__video) === id) { quiet(); told = ''; at = null; } },
      over: id => { over.add(id); window.__mineVideo.stopped(id); window.__mineVideo.look(); }
    };
    return { look: () => { clearTimeout(timer); timer = setTimeout(look, 700); } };
  })();

  let found = null; // what a search found, or null
  const chosen = () => {
    if (!found && !only) return fold(ofView(data.stories));
    also.clear(); // a search and a single site show each story by itself
    return found || data.stories.filter(s => s.id === only);
  };
  const ofView = all => {
    if (!view) return all;
    if (view === VIDEOS) return all.filter(s => isVideo(s.u));
    if (view === PODCASTS) return all.filter(s => s.a);
    if (view === PEOPLE) return all.filter(s => s.p === 'post');
    if (view === PHONE) return all.filter(s => phone.has(s.u));
    const ids = new Set(data.sites.filter(s => s.group === view).map(s => s.id));
    return all.filter(s => ids.has(s.id));
  };
  // Before the first story that was here last time, or nowhere. Not in a search, and not among the few of one site
  const lineAt = all => {
    if (opts().caught === false || found || only || view === PHONE) return -1;
    const at = all.findIndex(s => s.n === 0);
    return at >= 0 && all.slice(at).every(s => s.n === 0) ? at : -1;
  };
  const scroller = () => document.scrollingElement || document.documentElement;
  const more = () => {
    const all = chosen(), next = all.slice(drawn, drawn + 20);
    if (!next.length) return;
    const part = document.createDocumentFragment(), first = drawn === 0;
    const cut = lineAt(all);
    next.forEach((s, i) => {
      if (drawn + i === cut) part.append(window.__feedShared.caughtLine(c, 'You’re all caught up', cut ? 'The stories below were here last time.' : 'Nothing new since last time. These were here before.'));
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
    wantEnglish(all);
  };
  const drawEnd = () => {
    const all = chosen();
    if (ready) say(end, found ? '' : !data.sites.length ? '' : drawn < all.length ? '' : all.length ? (lineAt(all) < 0 ? 'You’re all caught up.' : 'That’s everything for now.') : busy ? 'Loading your stories…' : 'No stories yet.');
  };
  const keyOf = () => (found ? 'search' : only || view) + '|' + chosen().map(s => [s, ...(also.get(s) || [])].map(x => x.u + (x.q || x.m || '')).join('+')).join('|') + '|' + (data.lead || '') + '|' + lineAt(chosen());
  const draw = () => {
    if (waiting) { waiting.remove(); waiting = null; }
    drawnKey = keyOf();
    drawn = 0;
    drawLead();
    list.textContent = '';
    window.__feedList = list;
    more();
    drawEnd();
    auto.look();
  };

  const finder = el('div');
  finder.style.margin = '0 -16px';
  tools.append(finder);
  talkAt.append(talk);
  window.__search.into(finder, stories => { found = stories; draw(); });

  let busy = false, ready = false;
  // Until the app has given the list, the page says that it waits for it, and never that there is nothing
  let tries = 0, wait = 0;
  const lift = () => requestAnimationFrame(() => requestAnimationFrame(() => console.log('[GlassDiscover] READY')));
  const stuck = () => {
    end.textContent = 'My feed couldn’t load. Your sites are safe. ';
    end.style.display = '';
    end.append(btn('link', 'Try again', () => { tries = 0; expect(); ask('again'); }));
    lift();
  };
  const expect = () => {
    clearTimeout(wait);
    say(end, 'Loading your stories…');
    wait = setTimeout(() => { if (ready) return; if (++tries > 2) stuck(); else { expect(); ask('again'); } }, 2500);
  };
  const show = (now) => {
    const hadNone = !data.stories.length;
    keepOrder(now.widgets);
    data = now;
    phone = new Set(now.phone || []);
    off = !!now.off;
    list.querySelectorAll('.card').forEach(mark);
    if (only && !data.sites.some(s => s.id === only)) only = null;
    const first = !ready;
    if (first) view = now.view || '';
    drawSky();
    // Further down, nothing above the reader may change
    if (first || scroller().scrollTop < 80) drawTop(); else late = true;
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
    if (late && scroller().scrollTop < 4) { late = false; drawTop(); }
    if (scroller().scrollTop + window.innerHeight * 6 > scroller().scrollHeight) more();
  }, { passive: true });

  window.__mine = {
    show, towns, podcasts, restack, cities, teams, shows: shows0, people, followed, english, language,
    widgets: now => { data.widgets = keepOrder(now); if (scroller().scrollTop < 80) { place(); drawWidgets(); } else late = true; },
    // Draws down to a story by chance, so that it can be shown. Only among the newest ones
    reach: good => {
      const all = chosen().slice(0, 240).map((s, i) => [s, i]).filter(([s]) => good(s.u));
      if (!all.length) return false;
      const [, at] = all[Math.floor(Math.random() * all.length)];
      while (drawn <= at && drawn < chosen().length) more();
      return true;
    },
    added: how => { say(note, WORDS[how] === undefined ? WORDS.NO_FEED : WORDS[how]); if (showNote.textContent) say(showNote, how === 'OK' ? '' : WORDS[how] || WORDS.NO_FEED); if (how === 'OK') { adderForm.field.value = ''; showForm.field.value = ''; adding = false; drawTools(); } },
    topic: how => { say(topicNote, how === 'OK' ? '' : how === 'ALREADY' ? 'You already follow that.' : how === 'NO_ANSWER' ? 'Couldn’t connect. Check your connection and try again.' : WORDS[how] || ''); if (how === 'OK') { topicForm.field.value = ''; adding = false; drawTools(); } },
    broke: () => { if (!ready) { clearTimeout(wait); stuck(); } },
    forecast: () => { if (!data.weather || skyForm) return; open = true; drawSky(); scroller().scrollTop = 0; },
    phone: now => { phone = new Set(now); list.querySelectorAll('.card').forEach(mark); drawViews(); if (view === PHONE && keyOf() !== drawnKey && scroller().scrollTop < 80) draw(); },
    offline: () => {
      off = true;
      list.querySelectorAll('.card').forEach(mark);
      const n = data.stories.filter(s => phone.has(s.u)).length;
      say(trouble, n ? `You’re offline. ${n} saved ${n === 1 ? 'item is' : 'stories and episodes are'} ready to open. ` : 'You’re offline. These are the last stories you got.');
      if (n && view !== PHONE) trouble.append(btn('link', 'Show them', () => choose(PHONE)));
    },
    busy: now => { busy = now; drawEnd(); },
    arrived,
    failed: names => { if (!names.length && only) return; say(trouble, names.length ? `Couldn’t reach ${names.length > 3 ? names.slice(0, 3).join(', ') + ` and ${names.length - 3} more` : names.join(', ')}. You’re seeing earlier stories.` : ''); }
  };
  expect();
})();
