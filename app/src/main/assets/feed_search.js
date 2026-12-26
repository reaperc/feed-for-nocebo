// Search on My feed and Read later. The app looks through what is on the phone; this draws the box and passes on what
// was found.
(() => {
  if (window.__search) return;
  const c = window.__feedShared.colors(!!window.__feedBlack);
  let use = null, asked = '', timer = 0, open = false;
  const style = document.createElement('style');
  style.textContent = `.finder{display:none;align-items:center;gap:8px;padding:4px 16px 8px}.finder.open{display:flex}
    .finder input{flex:1;min-width:0;min-height:44px;box-sizing:border-box;padding:0 12px;border:1px solid ${c.soft};border-radius:12px;background:transparent;color:inherit;font:inherit;outline:none}
    .finder input:focus{border-color:${c.accent}}.finder input::placeholder{color:${c.soft};opacity:1}
    .finder button{flex:0 0 auto;min-height:44px;padding:0 6px;border:0;background:none;color:${c.accent};font:inherit;font-size:14px;font-weight:600}
    .finder-note{display:none;padding:0 16px 8px;color:${c.soft};font-size:13px}`;
  document.head.appendChild(style);
  const box = document.createElement('div'), field = document.createElement('input'), shut = document.createElement('button'), note = document.createElement('div');
  box.className = 'finder'; note.className = 'finder-note';
  field.type = 'search'; field.placeholder = 'Search My feed and Read later'; field.autocapitalize = 'none'; field.autocomplete = 'off';
  field.setAttribute('enterkeyhint', 'search'); field.setAttribute('aria-label', field.placeholder);
  shut.type = 'button'; shut.textContent = 'Close';
  box.append(field, shut);
  const say = t => { note.textContent = t; note.style.display = t ? 'block' : 'none'; };
  const top = () => { (document.scrollingElement || document.documentElement).scrollTop = 0; };
  const ask = () => {
    clearTimeout(timer);
    const q = field.value.trim();
    if (q === asked) return;
    asked = q;
    if (!q) { say(''); use(null); return; }
    if (window.GlassBridge && window.GlassBridge.search) window.GlassBridge.search(q);
  };
  field.addEventListener('input', () => { clearTimeout(timer); timer = setTimeout(ask, 250); });
  field.addEventListener('keydown', e => { if (e.key === 'Enter') { ask(); field.blur(); } });
  const toggle = (on) => {
    open = on === undefined ? !open : on;
    box.classList.toggle('open', open);
    if (open) { top(); field.focus(); return; }
    clearTimeout(timer);
    field.value = ''; asked = ''; field.blur();
    say(''); use(null); top();
  };
  shut.addEventListener('click', () => toggle(false));
  window.__search = {
    // use: gets the stories that were found, or null for the page's own list
    into: (place, how) => { use = how; place.append(box, note); },
    toggle,
    results: (q, found) => {
      if (!open || q !== asked) return; // typed on in the meantime
      say(!found.length ? `Nothing found for “${q}”.` : found.length === 100 ? 'The first 100 found' : found.length === 1 ? '1 story found' : `${found.length} stories found`);
      use(found);
      top();
    }
  };
})();
