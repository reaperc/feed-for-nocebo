(() => {
  const getDesiredTheme = () => (window.__glassDesiredTheme === 'light' ? 'light' : 'dark');

  const ensureDiscoverStyle = () => {
    const desired = getDesiredTheme();
    const isDark = desired === 'dark';
    const look = window.__feedShared.colors(isDark);
    const bg = look.page, btnBg = look.card, btnText = look.ink;
    const btnBorder = window.__feedLook ? look.line : isDark ? '#5F6368' : '#DADCE0';

    let style = document.getElementById('glass-discover-style');
    if (!style) {
      style = document.createElement('style');
      style.id = 'glass-discover-style';
      document.head.appendChild(style);
    }
    const drawn = desired + (look.key || '');
    if (style.dataset.theme === drawn) return;
    style.dataset.theme = drawn;
    style.textContent = `
      :root {
        color-scheme: ${desired} !important;
      }
      html {
        background: ${bg} !important;
        background-color: ${bg} !important;
        margin: 0 !important;
        padding: 0 !important;
        overflow-x: clip !important;
        overflow-y: visible !important;
      }
      body {
        background: ${bg} !important;
        background-color: ${bg} !important;
        margin: 0 !important;
        padding: 0 !important;
        overflow: visible !important;
      }
      /* Only once there are stories: without them, Google's menu and settings must stay reachable */
      html.glass-has-feed :is(footer, #fbar, [role="contentinfo"]),
      html.glass-stories-only :is(header, [role="banner"]) {
        display: none !important;
      }
      /* Subtle bottom refresh button matching Google's native theme */
      #glass-discover-refresh {
        display: flex !important;
        align-items: center !important;
        justify-content: center !important;
        gap: 8px !important;
        width: calc(100vw - 32px) !important;
        max-width: calc(100vw - 32px) !important;
        margin: 14px auto 28px auto !important;
        padding: 13px 16px !important;
        border-radius: 999px !important;
        background: ${btnBg} !important;
        border: 1px solid ${btnBorder} !important;
        color: ${btnText} !important;
        font-family: Roboto, system-ui, sans-serif !important;
        font-size: 14px !important;
        font-weight: 500 !important;
        box-sizing: border-box !important;
        cursor: pointer !important;
      }
      #glass-discover-refresh svg {
        width: 20px !important;
        height: 20px !important;
        flex-shrink: 0 !important;
        fill: ${btnText} !important;
      }
    `;
  };

  const syncGoogleNativeTheme = () => {
    const desired = getDesiredTheme();
    const targetParam = desired === 'dark' ? 'cs=2' : 'cs=1';
    const splEl = document.querySelector('#YUIDDb[data-spl], [data-spl*="/setprefs"][data-spl*="cs="]');
    const splUrl = splEl ? (splEl.getAttribute('data-spl') || '') : '';

    if (splUrl) {
      if (splUrl.includes(targetParam)) {
        if (sessionStorage.getItem('__glassThemeTarget') === desired) {
          return false;
        }
        sessionStorage.setItem('__glassThemeTarget', desired);
        window.__glassReadySent = false;
        console.log(`[GlassDiscover] RELOADING theme=${desired}`);
        location.href = splUrl;
        return true;
      }
      // Google already matches the desired theme — clear guard
      sessionStorage.removeItem('__glassThemeTarget');
      return false;
    }

    // Fallback text check if data-spl is absent
    const wantedOffLabel = desired === 'dark' ? /^Dark theme:\s*off$/i : /^Dark theme:\s*on$/i;
    const toggle = Array.from(document.querySelectorAll('a, button, span, div')).find(el => {
      if (el.children.length > 1) return false;
      return wantedOffLabel.test((el.textContent || '').trim());
    });
    if (toggle && sessionStorage.getItem('__glassThemeTarget') !== desired) {
      sessionStorage.setItem('__glassThemeTarget', desired);
      window.__glassReadySent = false;
      console.log(`[GlassDiscover] RELOADING theme=${desired}`);
      toggle.click();
      return true;
    }
    return false;
  };

  const signalReady = () => {
    if (window.__glassReadySent) return;
    window.__glassReadySent = true;
    if (window.__feedMore) window.__feedMore.check();
    requestAnimationFrame(() => {
      requestAnimationFrame(() => {
        console.log('[GlassDiscover] READY');
      });
    });
  };

  // The list once found stays the list, also while its pictures are hidden or still loading
  const findFeedRoot = () => {
    const known = window.__feedList;
    if (known && known.isConnected && known.children.length > 2) {
      const first = Array.from(known.children).find(c =>
        window.getComputedStyle(c).display !== 'none' && c.getBoundingClientRect().height > 80);
      if (first) {
        return { firstCard: first, feedList: known, totalCards: document.querySelectorAll('[data-tweed-card]').length };
      }
    }
    const found = searchFeedRoot();
    window.__feedList = found.feedList;
    return found;
  };

  const searchFeedRoot = window.__feedShared.findList;

  // ---- full-width stories ----------------------------------------------------------------
  // On wide or finely scaled screens Google keeps each story in a narrow column in the middle.
  // Widen everything that makes up that column, and undo it for any story that then doesn't fit.

  const box = el => el.getBoundingClientRect();
  const set = (el, name, value) => el.style.setProperty(name, value, 'important');

  // The story's three-dot menu: something small in the bottom right corner of its column.
  // Google places it by numbers worked out for the narrow column, so it has to be moved along.
  const findMenu = (card, right) => {
    const c = box(card);
    const near = el => {
      const r = box(el);
      const x = r.left + r.width / 2, y = r.top + r.height / 2;
      return r.width >= 8 && r.width <= 64 && r.height >= 8 && r.height <= 64 &&
        x > right - 70 && x < right && y > c.bottom - 90 && y < c.bottom;
    };
    const small = Array.from(card.querySelectorAll('*')).filter(el =>
      el.tagName !== 'IMG' && !el.closest('.feed-tool') && near(el));
    return small.find(el => !small.includes(el.parentElement)) || null;
  };

  // The same in a story that has been widened or drawn anew already. Its menu is then left where the narrow story had
  // its corner, which can be anywhere on the right half, and even below a story that has become shorter
  const findLeftMenu = (card) => {
    const c = box(card), PRESS = 'button, [role="button"], [aria-haspopup]';
    const small = Array.from(card.querySelectorAll('*')).filter(el => {
      if (el.tagName === 'IMG' || el.closest('.feed-tool, h1, h2, h3, h4, [role="heading"]') || el.querySelector('img') || window.__feedShared.clean(el.textContent)) return false;
      const r = box(el), x = r.left + r.width / 2;
      return r.width >= 8 && r.width <= 64 && r.height >= 8 && r.height <= 64 && x > c.left + c.width * 0.55 && x < c.right;
    });
    const says = el => { const all = [el, ...el.querySelectorAll('*')]; return all.some(e => e.matches('[aria-haspopup]')) ? 2 : all.some(e => e.matches(PRESS)) ? 1 : 0; };
    const low = el => { const r = box(el); return r.top + r.height / 2 > c.bottom - 90; };
    return small.filter(el => !small.includes(el.parentElement)).map(el => ({ el, sure: says(el), r: box(el) })).filter(m => m.sure || low(m.el))
      .sort((a, b) => b.sure - a.sure || (Math.abs(b.r.right - a.r.right) > 4 ? b.r.right - a.r.right : b.r.bottom - a.r.bottom)).map(m => m.el)[0] || null;
  };

  // Every menu has its middle this far from the story's right edge, whatever Google calls it and wherever it put it.
  // The buttons of feed_tools.js stand beside this line
  const EDGE = 24;
  const lineFor = (cards, screen, wide) => {
    const key = `${wide} ${screen}`;
    if (learned.lineFor === key) return;
    if (wide) learned.center = EDGE;
    else {
      // Google's narrow column stays, so its own menus show where the line is
      const all = cards.filter(c => !c.__feedAdded).map(c => { const el = findLeftMenu(c); return el && Math.round(box(c).right - box(el).left - box(el).width / 2); }).filter(Boolean).sort((x, y) => x - y);
      learned.center = all.length ? all[all.length >> 1] : EDGE;
      if (!all.length) return;
    }
    learned.lineFor = key;
    document.documentElement.style.setProperty('--feed-line', learned.center - EDGE + 'px');
  };

  // Moves the menu onto that line, and keeps it as far from the story's bottom edge as it was
  const pinMenu = (card) => {
    const pin = card.__feedPin;
    if (!pin || !pin.el.isConnected) return true;
    const c = box(card), r = box(pin.el);
    if (c.height < 40 || r.width === 0) return true;
    const off = () => { const c = box(card), r = box(pin.el); return [c.right - learned.center - r.left - r.width / 2, c.bottom - pin.bottom - r.bottom]; };
    const [dx, dy] = off();
    if (Math.abs(dx) > 0.6 || Math.abs(dy) > 0.6) {
      pin.x = Math.round(pin.x + dx);
      pin.y = Math.round(pin.y + dy);
      set(pin.el, 'transform', `translate(${pin.x}px, ${pin.y}px)`);
      // Nothing around it may cut it off in its new place
      for (let el = pin.el.parentElement; el && el !== card; el = el.parentElement) {
        if (window.getComputedStyle(el).overflow !== 'visible' && !el.querySelector('img, [role="heading"]')) set(el, 'overflow', 'visible');
      }
    }
    const [x, y] = off();
    return pin.there = Math.abs(x) <= 3 && Math.abs(y) <= 3;
  };
  const clean = window.__feedShared.clean;

  // What worked for one story becomes a style rule for all, so that stories loaded later are
  // already right when they are first drawn and nothing jumps
  const selectorOf = (el, inside) => {
    const names = Array.from(el.classList).filter(c => !c.startsWith('feed-') && !c.startsWith('glass-'));
    const tag = el.tagName.toLowerCase();
    if (names.length) return tag + names.map(c => '.' + CSS.escape(c)).join('');
    // Without a name of its own, it is known by the named box around it
    const outer = !inside && el.parentElement && selectorOf(el.parentElement, true);
    return outer ? `${outer} > ${tag}` : null;
  };
  const learned = window.__feedLearned = window.__feedLearned || { rules: new Set(), menu: null, big: null, small: null };
  const learn = (card, column, padded, tall, ratio) => {
    const add = (els, body) => els.forEach(el => {
      const sel = selectorOf(el);
      if (!sel) return;
      // Only names that mean this and nothing else inside the story
      const others = Array.from(card.querySelectorAll(sel)).filter(x => !els.includes(x));
      if (others.length === 0) learned.rules.add(`[data-feed-list] ${sel}{${body}}`);
    });
    add(column, 'max-width:none!important;width:100%!important;box-sizing:border-box!important;margin-left:0!important;margin-right:0!important');
    add(padded, 'padding-left:0!important;padding-right:0!important');
    if (ratio) add(tall, `height:${(ratio * 100).toFixed(2)}vw!important`);
    let style = document.getElementById('feed-learned-style');
    if (!style) {
      style = document.createElement('style');
      style.id = 'feed-learned-style';
      document.head.appendChild(style);
    }
    const css = Array.from(learned.rules).join('\n');
    if (style.textContent !== css) style.textContent = css;
  };

  // Cards of a feed style stand a little away from the screen's edges. Only once Google's menu and column were
  // measured, since Google places the menu by numbers for a story as wide as the screen
  const inset = (card, screen) => {
    const has = card.hasAttribute('data-feed-inset');
    if (!/^(cards|outlined|bubbles|glass)$/.test((window.__feedLook || {}).shape || '')) { if (has) card.removeAttribute('data-feed-inset'); return; }
    if (has || card.__feedInset === false) return;
    const fits = () => { const r = box(card); return Math.abs(r.left - 8) <= 1 && Math.abs(screen - r.right - 8) <= 1; };
    for (const how of ['auto', 'part']) {
      card.setAttribute('data-feed-inset', how);
      if (fits()) return;
    }
    card.removeAttribute('data-feed-inset');
    card.__feedInset = false;
  };
  const inColumn = (r, screen) => r.height > 0 && r.width > screen * 0.5 && r.width <= screen * 0.93 && Math.abs(r.left - (screen - r.right)) <= 6;

  // Big pictures and the tight list: Google's picture gets another height, and keeps its middle
  const HEIGHT = { big: 0.9, tight: 0.3 };
  const reshape = (card, screen) => {
    const part = HEIGHT[(window.__feedLook || {}).shape];
    if (!part || (window.__feedOptions || {}).pictures === false) return;
    const img = Array.from(card.querySelectorAll('img')).find(i => { const r = box(i); return r.width > screen * 0.5 && r.height > 80; });
    if (!img || img.closest('.feed-fill')) return;
    const was = box(img), to = Math.round(was.width * part), before = box(card).height;
    if (Math.abs(was.height - to) <= 2) return;
    const all = [];
    for (let el = img; el && el !== card; el = el.parentElement) if (Math.abs(box(el).height - was.height) <= 2) all.push(el);
    const saved = all.map(el => el.getAttribute('style'));
    all.forEach(el => {
      set(el, 'height', to + 'px');
      set(el, 'max-height', 'none');
      if (el === img) set(el, 'object-fit', 'cover');
      else { set(el, 'padding-top', '0px'); set(el, 'padding-bottom', '0px'); set(el, 'overflow', 'hidden'); }
    });
    const now = box(img);
    // Everything below the picture has to move along, or it stays as Google made it
    if (Math.abs(now.height - to) <= 2 && Math.abs(now.width - was.width) <= 2 && Math.abs(box(card).height - before - (to - was.height)) <= 3) {
      const last = rule => { learned.rules.delete(rule); learned.rules.add(rule); }; // the last one counts
      all.forEach(el => {
        const sel = selectorOf(el);
        if (sel && !Array.from(card.querySelectorAll(sel)).some(x => !all.includes(x)))
          last(`[data-feed-list] ${sel}{height:${(to / screen * 100).toFixed(2)}vw!important;${el === img ? 'object-fit:cover!important' : 'padding-top:0!important;padding-bottom:0!important;overflow:hidden!important'}}`);
      });
      const style = document.getElementById('feed-learned-style') || document.head.appendChild(Object.assign(document.createElement('style'), { id: 'feed-learned-style' }));
      style.textContent = Array.from(learned.rules).join('\n');
      return;
    }
    all.forEach((el, i) => { if (saved[i] === null) el.removeAttribute('style'); else el.setAttribute('style', saved[i]); });
  };

  const widen = (card, screen) => {
    const pad = card.hasAttribute('data-feed-inset') ? 8 : 0;
    const edge = screen - pad, full = screen - 2 * pad;
    const all = [card, ...card.querySelectorAll('*')].filter(el => !el.closest('.feed-tool'));
    const column = all.filter(el => {
      const r = box(el);
      return r.height > 0 && r.width > screen * 0.5 && r.width <= screen * 0.93 && Math.abs(r.left - (screen - r.right)) <= 6;
    });
    if (column.length === 0) return;
    const padded = [];
    const outer = box(column[0]);
    const pictures = Array.from(card.querySelectorAll('img')).map(img => ({ img, r: box(img) }));
    const big = pictures.find(p => p.r.width > screen * 0.5 && p.r.height > 80);
    const thumb = big ? null : pictures.find(p => p.r.width >= 56 && p.r.height >= 56);
    const menu = card.__feedPin;

    const heights = big ? all.map(el => box(el).height) : [];
    const saved = all.map(el => el.getAttribute('style'));
    const undo = () => {
      all.forEach((el, i) => {
        if (saved[i] === null) el.removeAttribute('style'); else el.setAttribute('style', saved[i]);
      });
      if (menu) { menu.x = 0; menu.y = 0; }
    };

    // Column made by side padding on a full-width element
    all.forEach(el => {
      if (box(el).width < full - 1 || !column.some(c => c.parentElement === el)) return;
      const cs = window.getComputedStyle(el);
      if (parseFloat(cs.paddingLeft) + parseFloat(cs.paddingRight) > screen * 0.1) {
        padded.push(el);
        set(el, 'padding-left', '0px');
        set(el, 'padding-right', '0px');
      }
    });
    column.forEach(el => {
      const cs = window.getComputedStyle(el);
      set(el, 'max-width', 'none');
      set(el, 'width', '100%');
      set(el, 'box-sizing', 'border-box');
      set(el, 'margin-left', '0px');
      set(el, 'margin-right', '0px');
      if (cs.position === 'absolute' || cs.position === 'fixed') { set(el, 'left', '0px'); set(el, 'right', '0px'); }
    });

    let fits = true;
    let tall = [];
    if (big) {
      // Keep the picture's shape where Google gave it a fixed height
      const height = box(big.img).width * big.r.height / big.r.width;
      if (Math.abs(box(big.img).height - height) > 2) {
        all.forEach((el, i) => {
          if (Math.abs(heights[i] - big.r.height) <= 2 && (el === big.img || el.contains(big.img))) {
            set(el, 'height', `${Math.round(height)}px`);
            tall.push(el);
          }
        });
      }
      const after = box(big.img);
      fits = after.width > big.r.width && after.left >= pad - 1 && after.right <= edge + 1 &&
        Math.abs(after.height / after.width - big.r.height / big.r.width) < 0.03;
    } else if (thumb) {
      // The small picture belongs at the right edge
      const gap = outer.right - thumb.r.right;
      let el = thumb.img;
      while (el.parentElement && el.parentElement !== card && box(el.parentElement).width <= thumb.r.width + 8) el = el.parentElement;
      const off = Math.round(edge - gap - box(thumb.img).right);
      if (off > 1) set(el, 'transform', `translateX(${off}px)`);
      const after = box(thumb.img);
      fits = Math.abs(after.right - (edge - gap)) <= 3 && Math.abs(after.width - thumb.r.width) <= 2;
    }
    fits = fits && box(card).right <= edge + 1 && box(column[0]).width >= full - 2 && pinMenu(card);
    if (!fits) undo(); else learn(card, column, padded, tall, big && box(big.img).height / screen);
  };

  const isBig = (card, screen) => Array.from(card.querySelectorAll('img')).some(i => box(i).width > screen * 0.5);

  const hasColumn = (card, screen) => Array.from(card.querySelectorAll('*')).some(el => {
    const r = box(el);
    return r.height > 0 && r.width > screen * 0.5 && r.width <= screen * 0.93 &&
      Math.abs(r.left - (screen - r.right)) <= 6 && !el.closest('.feed-tool');
  });

  // Which of the story's parts is its menu, and how far from the bottom it belongs
  const findPin = (card, screen, wide) => {
    const c = box(card), kind = isBig(card, screen) ? 'big' : 'small';
    const inner = Array.from(card.querySelectorAll('*')).map(box).find(r =>
      r.height > 0 && r.width > screen * 0.5 && r.width <= screen * 0.93 && Math.abs(r.left - (screen - r.right)) <= 6);
    const usual = learned[kind] || learned.big || learned.small;
    let el = findMenu(card, inner ? inner.right : screen);
    if (el && !(wide && usual && learned.rules.size)) {
      card.__feedPin = { el, bottom: c.bottom - box(el).bottom, x: 0, y: 0 };
      return;
    }
    // The learned rules may have widened this story already, so its menu isn't in its corner any more. It belongs
    // where the menus of the stories before it are
    el = learned.menu && card.querySelector(learned.menu) || findLeftMenu(card) || el;
    if (el && usual) card.__feedPin = { el, bottom: usual.middle - box(el).height / 2, x: 0, y: 0, final: true };
  };

  let laterTimer = 0;
  // Returns how many stories on or near the first screen still wait for their picture or menu
  const useFullWidth = (feedList, wide) => {
    const screen = document.documentElement.clientWidth;
    if (!screen) return 0;
    if (!feedList.hasAttribute('data-feed-list')) feedList.setAttribute('data-feed-list', '');
    const now = Date.now();
    const cards = window.__feedShared.storiesIn(feedList);
    let waiting = 0;
    let waitingInView = 0;
    lineFor(cards, screen, wide);
    cards.forEach(card => {
      // Look at a story again only when its content has changed
      const key = screen + ':' + (card.querySelectorAll('*').length - card.querySelectorAll('.feed-tool, .feed-tool *').length);
      if (card.__feedKey === key) return;
      if (box(card).height < 60 || !card.querySelector('a[href], img')) return;
      if (card.__feedSeenKey !== key) { card.__feedSeenKey = key; card.__feedSeen = now; }

      if (card.__feedPin && !card.__feedPin.el.isConnected) card.__feedPin = null;
      if (!card.__feedPin && !card.__feedAdded) findPin(card, screen, wide);
      const loading = Array.from(card.querySelectorAll('img')).some(i => !i.complete && box(i).height < 20);
      if ((loading || (!card.__feedPin && !card.__feedAdded)) && now - card.__feedSeen < 1200) {
        waiting++;
        if (box(card).top < window.innerHeight * 1.5) waitingInView++;
        // Stories after the first few already have their width from the learned rules
        if (loading || learned.rules.size === 0) return;
      } else {
        card.__feedKey = key;
      }
      if (wide && hasColumn(card, screen)) {
        inset(card, screen);
        widen(card, screen);
      } else inset(card, screen);
      if (card.__feedKey === key) reshape(card, screen);
      const pin = card.__feedPin;
      if (pin && !pin.final) {
        learned.menu = learned.menu || selectorOf(pin.el);
        learned[isBig(card, screen) ? 'big' : 'small'] = { bottom: pin.bottom, middle: pin.bottom + box(pin.el).height / 2 };
      }
    });
    cards.forEach(card => {
      // A menu that Google adds late, or under a new name, is looked for again near the screen
      if (!card.__feedPin && !card.__feedAdded && (card.__feedLooked || 0) < 12 && Math.abs(box(card).top) < window.innerHeight * 2) {
        card.__feedLooked = (card.__feedLooked || 0) + 1;
        findPin(card, screen, wide);
      }
      pinMenu(card);
    });
    // One shared timer: a timer per story would multiply with every round
    if (waiting && !laterTimer) {
      laterTimer = setTimeout(() => {
        laterTimer = 0;
        if (window.__glassApplyCleanup) window.__glassApplyCleanup();
      }, 250);
    }
    return waitingInView;
  };

  // What Google draws above the stories, its banner and the search box, gets the corners of the stories. Only what can
  // be seen as a box of its own: most of the time the logo stands on the page's own color, and then there is nothing to round
  const roundTop = (firstCard, feedList, showTop) => {
    const look = window.__feedLook || {}, usual = { cards: 16, outlined: 16, bubbles: 28, glass: 22 }[look.shape] || 16;
    const own = look.corners >= 0 ? look.corners : -1, wide = document.documentElement.clientWidth;
    const inset = !!{ cards: 1, outlined: 1, bubbles: 1, glass: 1 }[look.shape] || own !== 0;
    const was = Array.from(document.querySelectorAll('[data-feed-top]')), now = new Map();
    let count = 0;
    if (!showTop && !was.length) return;
    if (showTop && firstCard) {
      if (window.scrollY > window.innerHeight) return;
      const end = firstCard.getBoundingClientRect().top + window.scrollY + 2;
      const clear = c => !c || c === 'transparent' || /,\s*0\)$/.test(c) && /^rgba/.test(c);
      const page = window.getComputedStyle(document.body).backgroundColor, ground = look.page || '', hexOf = page + ground;
      const hex = /^#/.test(ground) ? `rgb(${[1, 3, 5].map(i => parseInt(ground.slice(i, i + 2), 16)).join(', ')})` : ground;
      // The stories and everything in them are passed over as a whole, since this runs often
      const above = [], walk = at => { for (const el of at.children) if (el !== feedList && el !== firstCard && !el.matches('style, script, link, svg, [data-tweed-card], .feed-tool, [data-feed-added], [data-feed-layer], g-bottom-sheet')) { above.push(el); walk(el); } };
      walk(document.body);
      count = above.length;
      // Measured again only when something up there is new, grew, or moved, and now and then for a color that came late
      const size = el => { const r = el.getBoundingClientRect(); return Math.round(r.width) + 'x' + Math.round(r.height); };
      const sign = [above.length, Math.round(end), own, look.shape, hexOf, ...was.map(size)].join();
      if (window.__feedTopSign === sign && was.length === (window.__feedTopCount || 0) && Date.now() - window.__feedTopAt < 3000) return;
      above.forEach(el => {
        if (/^(INPUT|TEXTAREA)$/.test(el.tagName) || el.contains(firstCard) || el.contains(feedList)) return;
        const r = el.getBoundingClientRect();
        if (r.height < 36 || r.width < wide * 0.6 || r.bottom + window.scrollY > end || r.height > window.innerHeight * 0.5) return;
        const s = window.getComputedStyle(el), c = s.backgroundColor;
        // One that is open over the page is no part of the top any more
        if (s.position === 'fixed' && r.height > 200) return;
        let over = el.parentElement;
        while (over && !now.has(over)) over = over.parentElement;
        const seen = el.tagName === 'IMG' || !clear(c) && (over || c !== page && c !== hex) || /url\(|gradient/.test(s.backgroundImage || '') || !!s.boxShadow && /\d/.test(s.boxShadow);
        if (!seen) return;
        const box = el.querySelector('input:not([type=hidden]), textarea');
        if (over) {
          const o = over.getBoundingClientRect(), same = Math.abs(o.left - r.left) < 3 && Math.abs(o.right - r.right) < 3;
          // Drawn right over the banner or its edge, so it must not stick out of the round corners
          if (same && (Math.abs(o.top - r.top) < 3 && Math.abs(o.bottom - r.bottom) < 3)) return now.set(el, 'same');
          if (same && Math.abs(o.top - r.top) < 3) return now.set(el, 'upper');
          if (same && Math.abs(o.bottom - r.bottom) < 3) return now.set(el, 'lower');
          if (!box || now.get(over) !== 'banner' && now.get(over) !== 'edge') return;
        }
        // Google's search box is round already, so it only follows when Corners is set to something
        if (box && r.height < 90) { if (own >= 0) now.set(el, 'search'); return; }
        if (!inset) return now.set(el, 'banner');
        const edge = r.left <= 1 && r.right >= wide - 1 || el.getAttribute('data-feed-top') === 'edge';
        const loose = /^(static|relative|sticky)?$/.test(s.position || '') && /^(block|flex|grid|flow-root)$/.test(s.display) && !/flex|grid/.test(window.getComputedStyle(el.parentElement).display);
        // One that touches the first story gets the room that stories leave between each other
        if (edge && loose && r.bottom + window.scrollY > end - 8) el.setAttribute('data-feed-top-gap', '');
        now.set(el, edge && loose ? 'edge' : 'banner');
      });
    }
    was.forEach(el => { if (!now.has(el)) el.removeAttribute('data-feed-top'); });
    now.forEach((how, el) => { if (el.getAttribute('data-feed-top') !== how) el.setAttribute('data-feed-top', how); });
    const round = (own < 0 ? usual : own) + 'px', css = !now.size ? '' : `
      [data-feed-top="banner"], [data-feed-top="edge"], [data-feed-top="same"] { border-radius: ${round} !important; }
      [data-feed-top="edge"] { margin-left: 8px !important; margin-right: 8px !important; width: auto !important; max-width: none !important; }
      [data-feed-top="edge"][data-feed-top-gap] { margin-bottom: 10px !important; }
      [data-feed-top="upper"] { border-radius: ${round} ${round} 0 0 !important; } [data-feed-top="lower"] { border-radius: 0 0 ${round} ${round} !important; }
      [data-feed-top="search"] { border-radius: ${own < 0 ? '' : round} !important; }`;
    let style = document.getElementById('feed-top-style');
    if (!style && css) { style = document.createElement('style'); style.id = 'feed-top-style'; document.head.appendChild(style); }
    if (style && style.textContent !== css) style.textContent = css;
    // As it stands now, with its new edges
    window.__feedTopCount = now.size;
    window.__feedTopAt = Date.now();
    window.__feedTopSign = !showTop ? '' : [count, Math.round(firstCard.getBoundingClientRect().top + window.scrollY + 2), own, look.shape, window.getComputedStyle(document.body).backgroundColor + (look.page || ''), ...Array.from(now.keys()).map(el => { const r = el.getBoundingClientRect(); return Math.round(r.width) + 'x' + Math.round(r.height); })].join();
  };

  const applyDiscoverCleanup = () => {
    // 1. Keep Google's built-in theme synced with user preference (cs=2 dark / cs=1 light)
    //    Only before the feed is first shown: later on it would reload the page under the reader
    if (!window.__glassReadySent && syncGoogleNativeTheme()) return;

    ensureDiscoverStyle();

    // 2. Locate the feed list geometrically, hide ONLY the logo/search/tabs above card #1,
    //    and append a matching "Load More Stories" button at the bottom.
    const { firstCard, feedList, totalCards } = findFeedRoot();
    let visibleCount = 0;
    const showTop = (window.__feedOptions || {}).top !== false;
    document.documentElement.classList.toggle('glass-has-feed', !!(firstCard && feedList));
    document.documentElement.classList.toggle('glass-stories-only', !!(firstCard && feedList) && !showTop);

    if (firstCard && feedList) {
      visibleCount = Array.from(feedList.children).filter(c =>
        c.id !== 'glass-discover-refresh' && !c.classList.contains('feed-tool') &&
        window.getComputedStyle(c).display !== 'none' &&
        c.getBoundingClientRect().height > 80
      ).length + feedList.querySelectorAll('[data-feed-hidden]').length;

      const waiting = useFullWidth(feedList, (window.__feedOptions || {}).fullWidth !== false);

      // With Google's logo and search box shown, everything above card #1 stays as Google made it, but for its corners
      try { roundTop(firstCard, feedList, showTop); } catch (e) { console.log('[GlassDiscover] top: ' + e.message); }
      if (!showTop && window.scrollY < window.innerHeight) {
      // Collapse top spacing above card #1 without touching Google's card styles
      let anc = feedList.parentElement;
      while (anc && anc !== document.documentElement) {
        anc.style.setProperty('padding-top', '0px', 'important');
        anc.style.setProperty('margin-top', '0px', 'important');
        anc.style.setProperty('min-height', '0px', 'important');
        anc = anc.parentElement;
      }

      // Hide promo pills/spacers strictly before firstCard inside feedList
      let prevSibling = firstCard.previousElementSibling;
      while (prevSibling) {
        if (!prevSibling.matches('.feed-tool, [data-feed-added]')) prevSibling.style.setProperty('display', 'none', 'important');
        prevSibling = prevSibling.previousElementSibling;
      }

      // Hide Google logo, search bar, and top tabs strictly above the first card
      const cutoffY = firstCard.getBoundingClientRect().top + window.scrollY - 4;
      // All places are read before anything goes: hiding the top moves the stories up, past the line
      Array.from(document.querySelectorAll('body *')).filter(el => {
        if (el.tagName === 'STYLE' || el.tagName === 'SCRIPT' || el.tagName === 'LINK') return false;
        if (el.contains(firstCard) || el.contains(feedList) || feedList.contains(el) || el.closest('[data-tweed-card], .feed-tool, [data-feed-added], g-bottom-sheet')) return false;
        const r = el.getBoundingClientRect();
        return r.height > 0 && r.bottom + window.scrollY <= cutoffY;
      }).forEach(el => el.style.setProperty('display', 'none', 'important'));

      }

      // Google may load more stories by itself at the bottom. Then the button isn't needed.
      const total = window.__feedShared.storiesIn(feedList).filter(c => !c.__feedAdded).length;
      if (window.__glassReadySent) {
        window.__feedFirstCount = window.__feedFirstCount || total;
        if (total >= window.__feedFirstCount + 3) window.__feedGrows = true;
      }
      const pill = document.getElementById('glass-discover-refresh');
      if (pill && window.__feedGrows) pill.remove();
      else if (pill && feedList.lastElementChild !== pill) feedList.appendChild(pill);

      // Add a matching "Load More Stories" pill at the bottom of the feed
      if (visibleCount >= 2 && !pill && !window.__feedGrows) {
        const btn = document.createElement('button');
        btn.id = 'glass-discover-refresh';
        btn.type = 'button';
        const NS = 'http://www.w3.org/2000/svg';
        const icon = document.createElementNS(NS, 'svg');
        icon.setAttribute('viewBox', '0 0 24 24');
        icon.setAttribute('aria-hidden', 'true');
        const path = document.createElementNS(NS, 'path');
        path.setAttribute('d', 'M17.65 6.35A7.95 7.95 0 0 0 12 4a8 8 0 1 0 7.73 10h-2.08A6 6 0 1 1 12 6c1.66 0 3.14.69 4.22 1.78L13 11h7V4l-2.35 2.35z');
        icon.appendChild(path);
        const label = document.createElement('span');
        btn.append(icon, label);
        btn.addEventListener('click', e => {
          e.stopPropagation();
          if (window.__feedMore) window.__feedMore.start(false);
        });
        feedList.appendChild(btn);
        if (window.__feedMore) window.__feedMore.label();
      }
      if (window.__feedMore) window.__feedMore.check();

      // Lift the loading cover once the first stories are in their final shape
      window.__feedFirstRun = window.__feedFirstRun || Date.now();
      if (visibleCount >= 1 && (!waiting || Date.now() - window.__feedFirstRun > 1300)) {
        signalReady();
      }
    }

    console.log(`[GlassDiscover] mode=discover-${getDesiredTheme()} visible=${visibleCount} totalCards=${totalCards} scrollH=${document.body.scrollHeight}`);
  };

  window.__glassApplyCleanup = applyDiscoverCleanup;
  applyDiscoverCleanup();

  if (!window.__glassObserver) {
    let timeout;
    let lastRun = 0;
    const apply = () => {
      lastRun = Date.now();
      if (window.__glassApplyCleanup) window.__glassApplyCleanup();
    };
    const schedule = () => {
      clearTimeout(timeout);
      timeout = setTimeout(apply, 80);
    };
    window.__glassObserver = new MutationObserver((records) => {
      // New stories are handled right here, before they are drawn; the rest can wait a moment
      const added = records.some(rec => rec.type === 'childList' && Array.from(rec.addedNodes).some(n =>
        n.nodeType === 1 && !n.matches('.feed-tool, #glass-discover-refresh, style, script')));
      if (added && Date.now() - lastRun > 60) apply();
      schedule();
    });
    window.__glassObserver.observe(document.body, {
      childList: true,
      subtree: true,
      attributes: true,
      attributeFilter: ['style', 'class']
    });
    document.addEventListener('load', e => {
      // A picture arrived: its story may need another look
      for (let el = e.target; el && el !== document.body; el = el.parentElement) if (el.__feedKey) el.__feedKey = null;
      schedule();
    }, true);
  }
})();
