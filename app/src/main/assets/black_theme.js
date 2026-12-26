(() => {
  // The colors of the chosen look on Google's pages. Google draws them in a few greys and one blue,
  // so each of those becomes the matching color of the look. The usual look is AMOLED black, which
  // only turns the dark greys into pure black.
  if (!document.head) return;
  const look = window.__feedLook || (window.__feedBlack ? { key: 'amoled', dark: true, page: '#000000', card: '#141414' } : null);
  if (!look) return;

  const rgb = (hex) => [1, 3, 5].map(i => parseInt(hex.slice(i, i + 2), 16));
  const css = (hex, a) => { const [r, g, b] = rgb(hex); return a < 1 ? `rgba(${r}, ${g}, ${b}, ${a})` : `rgb(${r}, ${g}, ${b})`; };
  const COLOR = /rgba?\(\s*(\d+),\s*(\d+),\s*(\d+)(?:,\s*([\d.]+))?\s*\)/;
  const COLORS = new RegExp(COLOR.source, 'g');
  const parse = (value) => { const m = COLOR.exec(value || ''); return m ? [+m[1], +m[2], +m[3], m[4] === undefined ? 1 : +m[4]] : null; };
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

  // Everything is read first and written after, so the page lays out once and not for each element
  const read = (el, todo) => {
    if (el.nodeType !== 1 || el.matches(OURS)) return;
    const cs = window.getComputedStyle(el);
    const set = (name, value) => todo.push([el, name, value]);
    const bg = cs.backgroundColor || '';
    const c = parse(bg);
    let button = false;
    if (recolor && c && c[3] === 1 && blue(c[0], c[1], c[2]) && !mine.has(c.slice(0, 3).join())) {
      set('background-color', css(look.accent, 1));
      button = true;
      todo.push([el]);
    } else {
      const now = swap(bg);
      if (glass && now === pageColor && !floats(el)) set('background-color', 'transparent');
      else if (now !== bg) set('background-color', boxed && now === pageColor && el.closest('.feed-story') ? 'transparent' : now);
    }
    const img = cs.backgroundImage || '';
    if (img.includes('gradient(')) {
      const now = swap(img);
      if (now !== img) set('background-image', now);
    }
    if (look.text) {
      for (const side of ['top', 'bottom']) {
        if (parseFloat(cs[`border${side === 'top' ? 'Top' : 'Bottom'}Width`]) > 0) {
          const b = parse(cs[`border${side === 'top' ? 'Top' : 'Bottom'}Color`]);
          if (b && b[3] > 0 && Math.max(b[0], b[1], b[2]) - Math.min(b[0], b[1], b[2]) <= 14 && !mine.has(b.slice(0, 3).join())) set(`border-${side}-color`, css(look.line, 1));
        }
      }
    }
    if (button) return;
    if (recolor && /^(path|svg|circle|rect|polygon)$/i.test(el.tagName)) {
      const to = front(cs.fill);
      if (to) set('fill', to);
    }
    if ((recolor || look.font) && speaks(el) && !el.closest('[data-feed-accent]')) {
      const to = recolor && front(cs.color);
      if (to) set('color', to);
      if (look.font && !/icon|symbol/i.test(cs.fontFamily || '')) set('font-family', look.font);
    }
  };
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
      if (el.hasAttribute('data-feed-accent')) el.removeAttribute('data-feed-accent');
      if (el.classList.contains('feed-story')) el.classList.remove('feed-story', 'feed-loose');
    });
  };
  const worn = JSON.stringify(look);
  if (window.__feedWorn && window.__feedWorn !== worn) undress();
  window.__feedWorn = worn;
  const write = (todo) => todo.forEach(([el, name, value]) => {
    if (name) dress(el, name, value); else el.setAttribute('data-feed-accent', '');
  });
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
  const tone = { soft: 'brightness(.78)', grey: 'grayscale(1)' }[look.tone];
  style.textContent = `html, body { background: ${look.page} !important; background-color: ${look.page} !important; }` +
    (look.text ? `\nbody { color: ${look.ink}; } ::placeholder { color: ${look.soft} !important; opacity: 1 !important; }` : '') +
    (recolor ? `\n[data-feed-accent], [data-feed-accent] * { color: ${look.onAccent} !important; fill: ${look.onAccent} !important; }` : '') +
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
      Array.from(box.querySelectorAll('*')).filter(el => !el.matches(OURS) && window.getComputedStyle(el).backgroundColor === page)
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
    write(todo);
  };
  if (!window.__feedBlackObserver) {
    window.__feedBlackObserver = new MutationObserver((records) => window.__feedBlackFix(records));
    window.__feedBlackObserver.observe(document.documentElement, { childList: true, subtree: true });
  }
})();
