(() => {
  // The colors of the chosen look on Google's pages. Google draws them in a few greys and one blue,
  // so each of those becomes the matching color of the look. The usual look is AMOLED black, which
  // only turns the dark greys into pure black.
  if (!document.head) return;
  const look = window.__feedLook || (window.__feedBlack ? { key: 'amoled', dark: true, page: '#000000', card: '#141414', line: '#2C2D30', ink: '#E8EAED', soft: '#9AA0A6', accent: '#8AB4F8', onAccent: '#000000' } : null);
  if (!look) return;

  const rgb = (hex) => [1, 3, 5].map(i => parseInt(hex.slice(i, i + 2), 16));
  const css = (hex, a) => { const [r, g, b] = rgb(hex); return a < 1 ? `rgba(${r}, ${g}, ${b}, ${a})` : `rgb(${r}, ${g}, ${b})`; };
  const COLOR = /rgba?\(\s*(\d+),\s*(\d+),\s*(\d+)(?:,\s*([\d.]+))?\s*\)/;
  const COLORS = new RegExp(COLOR.source, 'g');
  // Newer pages mix their colors, and those are given in parts of one
  const flat = (value) => (value || '').replace(/color\(srgb ([\d.e-]+) ([\d.e-]+) ([\d.e-]+)(?: \/ ([\d.]+))?\)/g, (m, r, g, b, a) =>
    `rgb${a ? 'a' : ''}(${[r, g, b].map(v => Math.round(v * 255)).join(', ')}${a ? ', ' + a : ''})`);
  const parse = (value) => { if (/^#/.test(value)) return [...rgb(value), 1]; const m = COLOR.exec(value || ''); return m ? [+m[1], +m[2], +m[3], m[4] === undefined ? 1 : +m[4]] : null; };
  const mine = new Set(['page', 'card', 'line', 'ink', 'soft', 'accent'].filter(k => look[k]).map(k => rgb(look[k]).join()));
  const { dark } = look;

  // Google's blues for links and buttons, not the pale ones behind chips
  const blue = (r, g, b) => b - r > 60 && g > r && b > g;
  const paleBlue = (r, g, b) => !dark && Math.min(r, g, b) > 200 && b - r > 8 && b - r <= 60 || dark && b < 110 && b - r > 14 && b - r <= 60;

  // Which color of the look stands for this background, or null to leave it
  const back = (r, g, b, a) => {
    const hi = Math.max(r, g, b), lo = Math.min(r, g, b);
    if (a === 0) return null;
    if (dark) {
      if (hi === 0 || hi - lo > 14) return look.text && paleBlue(r, g, b) ? 'card' : null;
      if (hi <= 44) return 'page';
      if (hi <= 56) return 'card';
      return look.text && hi <= 76 ? 'line' : null;
    }
    if (!look.text) return null;
    if (hi - lo > 14) return paleBlue(r, g, b) ? 'card' : null;
    return lo >= 250 ? 'page' : lo >= 236 ? 'card' : lo >= 214 && a === 1 ? 'line' : null;
  };
  const swap = (value) => value.replace(COLORS, (m, r, g, b, a) => {
    const to = mine.has([+r, +g, +b].join()) ? null : back(+r, +g, +b, a === undefined ? 1 : +a);
    return to ? css(look[to], a === undefined ? 1 : +a) : m;
  });

  // Text: near white or near black is a headline, the greys between are for sources and times
  const front = (value) => {
    const c = parse(value);
    if (!c || c[3] === 0 || mine.has(c.slice(0, 3).join())) return null;
    const [r, g, b] = c, hi = Math.max(r, g, b), lo = Math.min(r, g, b);
    if (blue(r, g, b)) return look.links || look.text ? look.accent : null;
    if (!look.text || hi - lo > 14) return null;
    if (dark) return hi >= 215 ? (c[3] < 0.9 ? look.soft : look.ink) : hi >= 110 ? look.soft : null;
    return hi <= 70 ? (c[3] < 0.9 ? look.soft : look.ink) : hi <= 150 ? look.soft : null;
  };

  const OURS = '.feed-tool, .feed-tool *, #glass-discover-refresh, #glass-discover-refresh *, script, style';
  const speaks = (el) => /^(INPUT|TEXTAREA)$/.test(el.tagName) || Array.from(el.childNodes).some(n => n.nodeType === 3 && n.nodeValue.trim());
  const shape = look.shape || '', glass = shape === 'glass', extra = look.extra || [];
  const recolor = look.text || look.links, filled = look.box === 'filled';
  // Stories that stand on something of their own, so that the page's color inside them has to go
  const boxed = filled || /^(outlined|bubbles|glass)$/.test(shape);
  const pageColor = css(look.page, 1);
  // Something that stays in place while the page moves below it needs its solid background
  const floats = (el) => {
    for (let e = el; e && e !== document.documentElement; e = e.parentElement) if (/fixed|sticky/.test(window.getComputedStyle(e).position)) return true;
    return false;
  };

  // ---- menus, dialogs, and everything else that opens above the stories ---------------------
  // They need a solid background of their own in every style, also where the stories are see-through. Google's
  // class names change, so a layer is known by the role that screen readers go by, or else by how it is drawn:
  // placed freely, with a background, and with a shadow or several things to tap.
  const ROLES = '[role="menu"], [role="listbox"], [role="dialog"], [role="alertdialog"], [role="tooltip"], [aria-modal="true"], dialog';
  const TAPS = 'a[href], button, [role="button"], [role^="menuitem"], [role="option"], [tabindex]';
  const words = (el) => (el.textContent || '').trim();
  const light = (c) => { const [r, g, b] = c.map(v => (v /= 255) <= 0.03928 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4); return 0.2126 * r + 0.7152 * g + 0.0722 * b; };
  const contrast = (a, b) => { const x = light(a.slice(0, 3)), y = light(b.slice(0, 3)); return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05); };
  // Google's own light colors stay on a white page, and its menus there are white already
  const paints = dark || look.text;
  let pass = { layers: new Set(), buttons: new Set(), grounds: new Map() };
  const up = (el, test) => { for (let e = el; e && e.nodeType === 1; e = e.parentElement) if (test(e)) return e; return null; };
  const layerOf = (el) => el && up(el, e => pass.layers.has(e) || e.hasAttribute('data-feed-layer'));
  const buttonOf = (el) => up(el, e => pass.buttons.has(e) || e.hasAttribute('data-feed-accent'));
  const solid = (c) => !!c && c[3] >= 0.9;
  const free = (cs) => /absolute|fixed/.test(cs.position);
  const isLayer = (el, cs, c) => {
    if (/^(HTML|BODY|MAIN|HEADER|NAV|BUTTON|IMG|svg|path)$/i.test(el.tagName)) return false;
    const named = el.matches(ROLES);
    if (solid(c)) {
      // A list that drops down inside a dialog has its own edge
      if (layerOf(el.parentElement)) return free(cs) && (named || /\d/.test(cs.boxShadow || ''));
      if (named) return true;
      // The panel inside a dialog whose own box is only the dimmed screen around it
      if (el.closest(ROLES)) return cs.opacity !== '0' && words(el) !== '';
      if (!free(cs)) return false;
      // The box around a menu, and nothing more than that menu
      const inner = el.querySelector(ROLES);
      if (inner && !inner.matches('[role="tooltip"]') && words(el).length <= words(inner).length + 40) return true;
      if (cs.position === 'fixed' || words(el) === '') return false;
      return /\d/.test(cs.boxShadow || '') || el.querySelectorAll(TAPS).length > 1;
    }
    // A menu without a background anywhere: neither its own, nor around it, nor inside it
    if (!el.matches('[role="menu"], [role="listbox"], [role="tooltip"]') || layerOf(el)) return false;
    let floating = false;
    for (let e = el, i = 0; e && e !== document.body && i < 5; e = e.parentElement, i++) {
      const s = e === el ? cs : window.getComputedStyle(e);
      if (free(s)) { floating = true; break; }
    }
    if (!floating) return false;
    const all = words(el).length;
    return !Array.from(el.querySelectorAll('*')).some(e => solid(parse(flat(window.getComputedStyle(e).backgroundColor))) && words(e).length > all / 2);
  };
  const sheet = (el) => !!el.closest('[role="dialog"], [role="alertdialog"], [aria-modal="true"], dialog') && !el.closest('[role="menu"], [role="listbox"]');
  // The background a text in a layer really stands on
  const ground = (el) => {
    for (let e = el; e && e.nodeType === 1; e = e.parentElement) {
      const c = pass.grounds.has(e) ? pass.grounds.get(e) : parse(flat(window.getComputedStyle(e).backgroundColor));
      if (solid(c)) return c;
    }
    return rgb(look.page);
  };

  // Everything is read first and written after, so the page lays out once and not for each element
  const read = (el, todo) => {
    if (el.nodeType !== 1 || el.matches(OURS)) return;
    const cs = window.getComputedStyle(el);
    const set = (name, value) => {
      if (name === 'background-color') pass.grounds.set(el, value === 'transparent' ? null : parse(value));
      todo.push([el, name, value]);
    };
    const bg = flat(cs.backgroundColor);
    const c = parse(bg);
    let button = false;
    if (isLayer(el, cs, c)) {
      pass.layers.add(el);
      todo.push([el, null, 'data-feed-layer']);
    }
    const layer = layerOf(el);
    const own = c && c.slice(0, 3).join();
    if (recolor && c && c[3] === 1 && blue(c[0], c[1], c[2]) && (own === rgb(look.accent).join() || !mine.has(own))) {
      set('background-color', css(look.accent, 1));
      button = true;
      pass.buttons.add(el);
      todo.push([el, null, 'data-feed-accent']);
    } else if (layer) {
      // Inside, Google's page color is the layer's own, and its boxes stand out from that in the page's color
      if (layer === el) {
        if (solid(c) && !el.__feedOwn) el.__feedOwn = own; // Google's color for it
        // A dialog or a sheet has the corners that Google gave it. A menu gets the style's, and nothing inside sticks out
        if (!sheet(el)) {
          todo.push([el, null, 'data-feed-round']);
          if (/visible/.test(cs.overflowX || cs.overflow || 'visible') && !el.querySelector('[role="tooltip"]')) set('overflow', 'clip');
          // Boxes right around the menu may draw its shadow or a line. The menu has its own, so those would only show square corners
          for (let e = el.parentElement, i = 0; e && i < 3 && e !== document.body && !e.classList.contains('feed-story') && words(e) === words(el); e = e.parentElement, i++) {
            if (free(window.getComputedStyle(e))) todo.push([e, null, 'data-feed-plain']);
          }
        }
        if (paints || !solid(c)) set('background-color', css(paints ? look.card : look.page, 1));
      } else if (solid(c)) {
        const same = own === layer.__feedOwn || paints && own === rgb(look.card).join(), to = mine.has(own) ? null : back(...c);
        // What only repeats the menu's background would cover the line around it, with square corners
        if ((to === 'page' || same) && !sheet(layer) && !/sticky|fixed/.test(cs.position)) set('background-color', 'transparent');
        else if (to) set('background-color', css(to === 'page' ? look.card : look.page, 1));
      }
    } else if (!el.classList.contains('feed-story')) { // a story has its background already
      const now = swap(bg);
      if (glass && now === pageColor && !floats(el)) set('background-color', 'transparent');
      else if (now !== bg) set('background-color', boxed && now === pageColor && cs.position !== 'fixed' && el.closest('.feed-story') ? 'transparent' : now);
    }
    const img = flat(cs.backgroundImage);
    if (img.includes('gradient(')) {
      const now = swap(img);
      if (now !== img) set('background-image', now);
    }
    if (look.text) {
      for (const side of ['top', 'bottom']) {
        if (parseFloat(cs[`border${side === 'top' ? 'Top' : 'Bottom'}Width`]) > 0) {
          const b = parse(flat(cs[`border${side === 'top' ? 'Top' : 'Bottom'}Color`]));
          if (b && b[3] > 0 && Math.max(b[0], b[1], b[2]) - Math.min(b[0], b[1], b[2]) <= 14 && !mine.has(b.slice(0, 3).join())) set(`border-${side}-color`, css(look.line, 1));
        }
      }
    }
    bars(el, cs, todo);
    // What stands on a button has the button's own color
    if (button) return;
    const onButton = !!buttonOf(el);
    // Whatever Google meant it to stand on, in a layer it has to be readable on the layer's background
    const clear = (to, least) => {
      const now = layer && paints && parse(flat(to));
      if (!now || now[3] === 0) return null;
      const on = ground(el);
      const seen = now.slice(0, 3).map((v, i) => v * now[3] + on[i] * (1 - now[3]));
      return contrast(seen, on) >= least ? null : contrast(rgb(look.ink), on) >= contrast(rgb(look.page), on) ? look.ink : look.page;
    };
    if (/^(path|svg|circle|rect|polygon)$/i.test(el.tagName) && !onButton) {
      const to = recolor && front(flat(cs.fill));
      const better = clear(to || cs.fill, 3);
      if (better || to) set('fill', better || to);
    }
    if ((recolor || look.font || layer) && speaks(el) && !onButton) {
      const to = recolor && front(flat(cs.color));
      const better = clear(to || cs.color, 4.5);
      if (better || to) set('color', better || to);
      if (look.font && !/icon|symbol/i.test(cs.fontFamily || '')) set('font-family', look.font);
    }
  };
  // Google also draws the thick bars between its sections as a shadow, or with something that is not an element.
  // They are as quiet as the look's boxes, and thin ones are lines.
  const grey = (c) => solid(c) && !mine.has(c.slice(0, 3).join()) && Math.max(...c.slice(0, 3)) - Math.min(...c.slice(0, 3)) <= 14 && back(...c);
  const bars = (el, cs, todo) => {
    if (!look.text || !/^(DIV|C-WIZ|SECTION|ARTICLE|HR|UL|LI|MAIN|HEADER|FOOTER|NAV)$/.test(el.tagName) || layerOf(el)) return;
    const shadow = /^rgb\((\d+), (\d+), (\d+)\) (-?\d+px) (-?\d+px)(?: 0px)?(?: (-?\d+px))?$/.exec(flat(cs.boxShadow));
    if (shadow && grey([+shadow[1], +shadow[2], +shadow[3], 1])) {
      const thick = Math.max(...shadow.slice(4).map(v => Math.abs(parseFloat(v) || 0))) >= 4;
      todo.push([el, 'box-shadow', `${css(thick ? look.card : look.line, 1)} ${shadow.slice(4, 6).join(' ')} 0px ${shadow[6] || '0px'}`]);
    }
    for (const side of ['before', 'after']) {
      const p = window.getComputedStyle(el, '::' + side);
      if (!p || !p.content || /^(none|normal)$/.test(p.content)) continue;
      const as = (thick) => parseFloat(thick) >= 4 ? 'bar' : 'line';
      if (grey(parse(flat(p.backgroundColor)))) todo.push([el, null, 'data-feed-' + side, back(...parse(flat(p.backgroundColor))) === 'page' ? 'page' : as(p.height)]);
      const edge = ['Top', 'Bottom'].find(k => parseFloat(p[`border${k}Width`]) > 0 && grey(parse(flat(p[`border${k}Color`]))));
      if (edge) todo.push([el, null, 'data-feed-edge-' + side, as(p[`border${edge}Width`])]);
    }
  };
  const MARKS = ['data-feed-accent', 'data-feed-layer', 'data-feed-round', 'data-feed-plain', 'data-feed-wide', 'data-feed-open', 'data-feed-before', 'data-feed-after', 'data-feed-edge-before', 'data-feed-edge-after'];

  // What was there before is kept, so that another look can start from Google's own colors again
  const dress = (el, name, value) => {
    const old = el.__feedWas = el.__feedWas || {};
    if (!(name in old)) old[name] = [el.style.getPropertyValue(name), el.style.getPropertyPriority(name)];
    el.style.setProperty(name, value, 'important');
  };
  const undress = () => {
    document.querySelectorAll('*').forEach(el => {
      if (el.__feedWas) {
        Object.entries(el.__feedWas).forEach(([name, [value, how]]) => { if (value) el.style.setProperty(name, value, how); else el.style.removeProperty(name); });
        el.__feedWas = undefined;
      }
      MARKS.forEach(name => { if (el.hasAttribute(name)) el.removeAttribute(name); });
      if (el.classList.contains('feed-story')) el.classList.remove('feed-story', 'feed-loose');
    });
  };
  const worn = JSON.stringify(look);
  if (window.__feedWorn && window.__feedWorn !== worn) undress();
  window.__feedWorn = worn;
  const write = (todo) => {
    todo.forEach(([el, name, value, how]) => { if (name) dress(el, name, value); else el.setAttribute(value, how || ''); });
    pass = { layers: new Set(), buttons: new Set(), grounds: new Map() };
  };
  const fixTree = (root, todo) => {
    read(root, todo);
    if (root.querySelectorAll) root.querySelectorAll('*').forEach(el => read(el, todo));
  };

  let style = document.getElementById('feed-black-style');
  if (!style) {
    style = document.createElement('style');
    style.id = 'feed-black-style';
    document.head.appendChild(style);
  }
  // The shapes that came with version 26. A loose story, on Google News, reaches 8 px further than its box
  const shaped = () => {
    const usual = { cards: 16, outlined: 16, bubbles: 28, glass: 22 }[shape];
    if (!usual) return shape === 'tight' ? `\n.feed-story:not(.feed-loose) { box-shadow: 0 1px 0 ${look.line} !important; margin-bottom: 6px !important; }` : '';
    const round = look.corners < 0 ? usual : look.corners, end = dark ? '#FFFFFF' : '#000000';
    const base = `\n[data-feed-inset] { margin-left: 8px !important; margin-right: 8px !important; max-width: none !important; box-sizing: border-box !important; }
      [data-feed-inset='auto'] { width: auto !important; } [data-feed-inset='part'] { width: calc(100% - 16px) !important; }
      .feed-story { border-radius: ${round}px !important; } .feed-story:not(.feed-loose) { overflow: clip !important; margin-bottom: 10px !important; }`;
    if (shape === 'outlined') return base + `
      .feed-story:not(.feed-loose) { outline: 1px solid ${look.line} !important; outline-offset: -1px !important; }
      .feed-story.feed-loose { outline: 1px solid ${look.line} !important; outline-offset: 7px !important; }`;
    if (shape === 'bubbles') return base + extra.map((color, i) => `
      .feed-story[data-feed-tint="${i}"] { background-color: ${color} !important; }`).join('') + `
      .feed-story.feed-loose { box-shadow: 0 0 0 8px ${extra[0]} !important; }`;
    if (glass) return base + `
      html::before { content: ''; position: fixed; z-index: -1; inset: 0; pointer-events: none; background: ${lights()}; }
      html body { background: transparent !important; background-color: transparent !important; }
      .feed-story { isolation: isolate; background-color: ${css('#FFFFFF', look.pane)} !important; box-shadow: inset 0 0 0 1px ${css(end, dark ? 0.12 : 0.08)}, inset 0 1px 0 ${css('#FFFFFF', dark ? 0.16 : 0.7)} !important; }
      .feed-story.feed-loose { box-shadow: 0 0 0 8px ${css('#FFFFFF', look.pane)} !important; }
      .feed-story::before { content: ''; position: absolute; z-index: -1; inset: -24px; clip-path: inset(24px round ${round}px); pointer-events: none;
        background: var(--feed-pic, none) center / cover no-repeat; opacity: ${look.shine};
        filter: blur(22px) ${dark ? 'saturate(1.7) brightness(.7)' : 'saturate(1.5) contrast(.6) brightness(1.25)'}; }
      .feed-story.feed-loose::before { inset: -32px; }`;
    return base;
  };
  // Soft lights in tones of the accent. The one at the top edge shows below the clock
  const lights = () => [['12% 34%', 0, 1], ['96% 60%', 1, 1], ['28% 96%', 2, 0.8], ['78% -4%', 2, 0.9]].map(([at, i, part]) =>
    `radial-gradient(circle 78vw at ${at}, ${css(extra[i], +(look.glow * part).toFixed(3))}, ${css(extra[i], 0.001)} 100%)`).join(', ');
  // Menus are as round as the stories look. The line around one is an inner shadow, since that always follows the corners.
  // Not every browser bends an outline
  const menuCorner = look.corners < 0 ? 18 : { 0: 0, 8: 14 }[look.corners] ?? Math.min(look.corners, 24);
  const tone = { soft: 'brightness(.78)', grey: 'grayscale(1)' }[look.tone];
  style.textContent = `html, body { background: ${look.page} !important; background-color: ${look.page} !important; }` +
    (look.text ? `\nbody { color: ${look.ink}; } ::placeholder { color: ${look.soft} !important; opacity: 1 !important; }` : '') +
    (recolor ? `\n[data-feed-accent], [data-feed-accent] * { color: ${look.onAccent} !important; fill: ${look.onAccent} !important; }` : '') +
    `\n[data-feed-layer] { outline: 1px solid ${look.line} !important; outline-offset: -1px !important; -webkit-backdrop-filter: none !important; backdrop-filter: none !important; }
      [data-feed-round] { border-radius: ${menuCorner}px !important; } [data-feed-plain] { outline: none !important; box-shadow: none !important; border-color: transparent !important; } [data-feed-layer][data-feed-round] :is([role="menu"], [role="listbox"]) { outline: none !important; box-shadow: none !important; } [data-feed-layer] [data-feed-plain] { border-radius: inherit !important; }
      [data-feed-layer][data-feed-round] { outline: none !important; border-color: transparent !important; box-shadow: inset 0 0 0 1px ${look.line}, 0 3px 14px ${css('#000000', dark ? 0.5 : 0.22)} !important; } [data-feed-round][role="tooltip"] { border-radius: ${look.corners < 0 ? 8 : Math.min(look.corners, 8)}px !important; }
      [data-feed-wide="low"] { border-bottom-left-radius: 0 !important; border-bottom-right-radius: 0 !important; } [data-feed-wide="full"] { border-radius: 0 !important; }` +
    (paints ? `\n[data-feed-layer] :is([role^="menuitem"], [role="option"]):is(:hover, :focus-visible, :active) { background-color: ${css(look.ink, 0.1)} !important; }` : '') +
    // A story with an open menu stands above the next ones and cuts nothing off, and a read story's menu isn't dimmed
    `\n.feed-story[data-feed-open] { z-index: 2 !important; overflow: visible !important; opacity: 1 !important; }` +
    (look.text ? ['before', 'after'].map(at => `\n[data-feed-${at}="page"]::${at} { background-color: ${look.page} !important; }` + [['bar', look.card], ['line', look.line]].map(([how, color]) =>
      `\n[data-feed-${at}="${how}"]::${at} { background-color: ${color} !important; } [data-feed-edge-${at}="${how}"]::${at} { border-color: ${color} !important; }`).join('')).join('') : '') +
    (tone ? `\n.feed-story img { filter: ${tone} !important; }` : '') +
    (filled ? `\n.feed-story { background-color: ${look.card} !important; border-radius: ${look.corners < 0 ? 16 : look.corners}px !important; }
      .feed-story.feed-loose { box-shadow: 0 0 0 8px ${look.card} !important; } .feed-story:not(.feed-loose) { margin-bottom: 10px !important; }` : '') +
    (look.box === 'lines' ? `\n.feed-story { box-shadow: 0 1px 0 ${look.line} !important; }` : '') + shaped();
  if (document.body) { const todo = []; fixTree(document.body, todo); write(todo); }

  // The story's own picture, blurred, shines through its glass
  const shine = (box) => {
    if ((window.__feedOptions || {}).pictures === false) return;
    for (const img of box.querySelectorAll('img')) {
      const from = img.currentSrc || img.src || '';
      if (img.getBoundingClientRect().width < 56 || !(/^https:/.test(from) || /^data:image\//.test(from) && from.length < 90000 && img.naturalWidth > 8)) continue;
      box.__feedPic = true;
      box.style.setProperty('--feed-pic', `url("${from.replace(/["\\\n]/g, encodeURIComponent)}")`);
      return;
    }
  };

  // For each story, once it is known which boxes are stories. Google News keeps space around its
  // stories, so a filled background may reach a little further there.
  window.__feedLookStory = (box, loose) => {
    if (glass && !box.__feedPic) shine(box);
    if (box.classList.contains('feed-story')) return;
    box.classList.add('feed-story');
    if (loose) box.classList.add('feed-loose');
    if (shape === 'bubbles') box.setAttribute('data-feed-tint', loose ? 0 : (window.__feedTint = ((window.__feedTint || 0) + 1) % 3));
    if (glass && window.getComputedStyle(box).position === 'static') dress(box, 'position', 'relative');
    if (boxed) {
      const page = pageColor;
      // On the story itself, since Google's own color there was already changed in the same way
      const own = filled ? css(look.card, 1) : shape === 'bubbles' ? css(extra[+box.getAttribute('data-feed-tint')], 1) : glass ? css('#FFFFFF', look.pane) : null;
      if (own) dress(box, 'background-color', own);
      Array.from(box.querySelectorAll('*')).filter(el => !el.matches(OURS) && !el.closest('[data-feed-layer]') && window.getComputedStyle(el).backgroundColor === page)
        .forEach(el => dress(el, 'background-color', 'transparent'));
    }
    if (look.corners >= 0) {
      const round = [];
      box.querySelectorAll('img').forEach(img => {
        const r = img.getBoundingClientRect();
        if (r.width < 56 || r.height < 56) return; // the source's small logo keeps its shape
        let el = img;
        // What can be seen of the picture is often a smaller box around it
        for (let p = img.parentElement, i = 0; p && p !== box && i < 4; p = p.parentElement, i++) {
          const s = p.getBoundingClientRect();
          if (s.width > r.width + 1 || s.height > r.height + 1 || s.height < 40) break;
          el = p;
        }
        round.push(el);
      });
      round.forEach(el => {
        dress(el, 'border-radius', look.corners + 'px');
        if (el.tagName !== 'IMG') dress(el, 'overflow', 'hidden');
      });
    }
  };

  // Runs before the next paint, so newly loaded stories never show in Google's colors first
  window.__feedBlackFix = (records) => {
    const todo = [];
    records.forEach((rec) => rec.addedNodes.forEach((n) => { if (n.nodeType === 1 && n.isConnected) fixTree(n, todo); }));
    const menus = todo.some(t => t[2] === 'data-feed-layer');
    write(todo);
    if (menus) window.__feedLift();
    // Google sends some of its styles only after what they belong to, so then everything is looked at once more
    const late = [];
    records.forEach((rec) => rec.addedNodes.forEach((n) => { if (/^(STYLE|LINK)$/.test(n.nodeName) && !/^(feed|glass)-/.test(n.id || n.className)) late.push(n); }));
    if (!late.length) return;
    const again = () => {
      clearTimeout(window.__feedAgain);
      window.__feedAgain = setTimeout(() => { const all = []; fixTree(document.body, all); write(all); window.__feedLift(); }, 200);
    };
    again();
    late.forEach(n => { if (n.nodeName === 'LINK') n.addEventListener('load', again, { once: true }); });
  };

  // Which stories have a menu open. Under Glass every story is drawn as a whole, so the next one would cover the menu
  const seen = (el) => {
    const r = el.getBoundingClientRect(), s = window.getComputedStyle(el);
    return r.width > 20 && r.height > 20 && s.visibility !== 'hidden' && s.display !== 'none' && s.opacity !== '0';
  };
  const lift = () => {
    // A menu that only now became one, so it wasn't known when it was added
    const todo = [];
    document.querySelectorAll(ROLES).forEach(el => { if (!el.closest('[data-feed-layer]') && !el.querySelector('[data-feed-layer]') && seen(el)) fixTree(el, todo); });
    write(todo);
    const marks = []; // all is measured first and marked after, so the page lays out once
    // One as wide as the screen has round corners only where it doesn't touch the edge
    document.querySelectorAll('[data-feed-round]').forEach(el => {
      const b = el.getBoundingClientRect(), wide = b.width > 20 && b.height > 20 && b.left <= 1 && b.right >= document.documentElement.clientWidth - 1;
      const how = !wide ? '' : b.bottom >= window.innerHeight - 1 && b.top > 1 ? 'low' : 'full';
      // Anything else that is drawn as large as the menu, whatever Google calls it
      if (b.width > 20 && b.height > 20) el.querySelectorAll('*').forEach(e => {
        const x = e.getBoundingClientRect();
        if ([x.left - b.left, x.right - b.right, x.top - b.top, x.bottom - b.bottom].some(v => Math.abs(v) > 10)) return;
        if (!e.hasAttribute('data-feed-plain')) marks.push([e, 'data-feed-plain', '']);
      });
      if (how !== (el.getAttribute('data-feed-wide') || '')) marks.push([el, 'data-feed-wide', how]);
    });
    marks.forEach(([el, name, value]) => { if (value || name !== 'data-feed-wide') el.setAttribute(name, value); else el.removeAttribute(name); });
    const open = new Set();
    document.querySelectorAll('.feed-story [data-feed-layer]:not([role="tooltip"])').forEach(el => { if (seen(el)) up(el, e => { if (e.classList.contains('feed-story')) open.add(e); return false; }); });
    document.querySelectorAll('.feed-story[data-feed-open]').forEach(el => { if (!open.has(el)) el.removeAttribute('data-feed-open'); });
    open.forEach(el => { if (!el.hasAttribute('data-feed-open')) el.setAttribute('data-feed-open', ''); });
  };
  // At once, and again when Google's animation is over
  window.__feedLift = () => {
    clearTimeout(window.__feedLiftLater);
    lift();
    window.__feedLiftLater = setTimeout(() => { lift(); window.__feedLiftLater = setTimeout(lift, 400); }, 120);
  };
  if (!window.__feedLiftObserver) {
    window.__feedLiftObserver = new MutationObserver(() => window.__feedLift());
    window.__feedLiftObserver.observe(document.documentElement, { subtree: true, attributes: true, attributeFilter: ['aria-expanded', 'aria-hidden', 'open', 'role'] });
    document.addEventListener('click', () => setTimeout(() => window.__feedLift(), 0), true);
  }
  if (!window.__feedBlackObserver) {
    window.__feedBlackObserver = new MutationObserver((records) => window.__feedBlackFix(records));
    window.__feedBlackObserver.observe(document.documentElement, { childList: true, subtree: true });
  }
})();
