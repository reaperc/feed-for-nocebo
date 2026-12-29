// Search on My feed and Read later. The app looks through what is on the phone: headlines, saved texts and marked lines.
// This draws the box and passes on what was found.
(() => {
  if (window.__search) return;
  const c = window.__feedShared.colors(!!window.__feedBlack);
  let use = null, asked = '', timer = 0, open = false;
  const style = document.createElement('style');
  style.textContent = `.finder{display:none;align-items:center;gap:8px;padding:4px 16px 8px}.finder.open{display:flex}
    .finder input{flex:1;min-width:0;min-height:44px;box-sizing:border-box;padding:0 12px;border:1px solid ${c.soft};border-radius:12px;background:transparent;color:inherit;font:inherit;outline:none}
    .finder input:focus{border-color:${c.accent}}.finder input::placeholder{color:${c.soft};opacity:1}
    .finder button{flex:0 0 auto;min-height:44px;padding:0 6px;border:0;background:none;color:${c.accent};font:inherit;font-size:14px;font-weight:600}
    .finder-note{display:none;padding:0 16px 8px;color:${c.soft};font-size:13px}
    .finder-kinds{display:none;flex-wrap:wrap;gap:8px;padding:0 16px 10px}
    .finder-kinds button{min-height:38px;padding:0 13px;border:1px solid ${c.soft};border-radius:${c.corners < 0 ? 999 : c.corners}px;background:none;color:inherit;font:inherit;font-size:13px;font-weight:600}
    .finder-kinds [aria-pressed="true"]{background:${c.accent};color:${c.onAccent};border-color:${c.accent}}
    .hit{padding:6px 16px 0;color:${c.soft};font-size:14px;line-height:1.45}
    .hit b,.card h3 b.word{color:${c.accent};font-weight:700}`;
  document.head.appendChild(style);
  const box = document.createElement('div'), field = document.createElement('input'), shut = document.createElement('button'), note = document.createElement('div'), kinds = document.createElement('div');
  box.className = 'finder'; note.className = 'finder-note'; kinds.className = 'finder-kinds';
  field.type = 'search'; field.placeholder = 'Search stories and highlights'; field.autocapitalize = 'none'; field.autocomplete = 'off';
  field.setAttribute('enterkeyhint', 'search'); field.setAttribute('aria-label', field.placeholder);
  shut.type = 'button'; shut.textContent = 'Close';
  box.append(field, shut);
  const say = t => { note.textContent = t; note.style.display = t ? 'block' : 'none'; };
  // ---- what was found where, and only one kind of it ------------------------------------
  const KINDS = [['All', () => true], ['My feed', s => s.mine && !s.q], ['Read later', s => s.saved && !s.q], ['Highlights', s => !!s.q]];
  let all = [], kind = 0;
  const chip = (text, on, press) => {
    const b = document.createElement('button');
    b.type = 'button'; b.textContent = text;
    if (on !== null) b.setAttribute('aria-pressed', on);
    b.addEventListener('click', press);
    kinds.append(b);
  };
  const drawKinds = () => {
    kinds.textContent = '';
    if (open && all.length) {
      const some = KINDS.map(([name, is], i) => [name, i, all.filter(is).length]).filter(([, i, n]) => i === 0 || n);
      if (some.length > 2 || kind) some.forEach(([name, i, n]) => chip(i ? `${name} ${n}` : name, i === kind, () => { kind = i; drawKinds(); use(all.filter(KINDS[kind][1])); }));
    } else if (open && !asked) {
      const n = (window.__feedOptions || {}).marks;
      if (n && window.GlassBridge && window.GlassBridge.marks) chip(`See all highlights (${n})`, null, () => window.GlassBridge.marks());
    }
    kinds.style.display = kinds.firstChild ? 'flex' : 'none';
  };
  const clear = () => { all = []; kind = 0; };
  const top = () => { (document.scrollingElement || document.documentElement).scrollTop = 0; };
  const ask = () => {
    clearTimeout(timer);
    const q = field.value.trim();
    if (q === asked) return;
    asked = q;
    if (!q) { clear(); say(''); use(null); drawKinds(); return; }
    if (window.GlassBridge && window.GlassBridge.search) window.GlassBridge.search(q);
  };
  field.addEventListener('input', () => { clearTimeout(timer); timer = setTimeout(ask, 250); });
  field.addEventListener('keydown', e => { if (e.key === 'Enter') { ask(); field.blur(); } });
  const toggle = (on) => {
    open = on === undefined ? !open : on;
    box.classList.toggle('open', open);
    if (open) { top(); drawKinds(); field.focus(); return; }
    clearTimeout(timer);
    field.value = ''; asked = ''; field.blur();
    clear(); drawKinds();
    say(''); use(null); top();
  };
  // The words that were looked for stand out, in the headline and in the text around them
  const light = (el, text) => {
    const words = asked.toLowerCase().split(/\s+/).filter(Boolean).sort((a, b) => b.length - a.length).map(w => w.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'));
    if (!open || !words.length) return;
    el.textContent = '';
    text.split(new RegExp(`(${words.join('|')})`, 'gi')).forEach((part, i) => {
      if (!part) return;
      if (i % 2 === 0) { el.append(part); return; }
      const b = document.createElement('b');
      b.className = 'word'; b.textContent = part;
      el.append(b);
    });
  };
  shut.addEventListener('click', () => toggle(false));
  window.__search = {
    // use: gets the stories that were found, or null for the page's own list
    into: (place, how) => { use = how; place.append(box, note, kinds); },
    toggle,
    /** For a story in a card: its headline with the words lit up, and the line they were found in. */
    dress: (a, name, s) => {
      if (!open || !asked) return;
      light(name, s.t);
      if (s.m) {
        const line = document.createElement('div');
        line.className = 'hit';
        line.textContent = s.m;
        light(line, s.m);
        a.append(line);
      }
      if (s.q) a.setAttribute('data-mark', s.q);
    },
    results: (q, found) => {
      if (!open || q !== asked) return; // typed on in the meantime
      say(!found.length ? `Nothing found for “${q}”.` : found.length === 100 ? 'Showing the first 100 results' : found.length === 1 ? '1 result' : `${found.length} results`);
      all = found; kind = 0;
      drawKinds();
      use(found);
      top();
    }
  };
})();
