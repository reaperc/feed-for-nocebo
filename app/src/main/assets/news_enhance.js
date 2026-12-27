(() => {
  const reportHorizontalZones = (scrolling) => {
    try {
      if (!window.GlassBridge || typeof window.GlassBridge.setHorizontalZones !== 'function') return;
      const dpr = window.devicePixelRatio || 1;
      const zones = [];
      if (!scrolling || !window.__feedSideways) {
        window.__feedSideways = Array.from(document.querySelectorAll('div, nav, ul, section, c-wiz')).filter((el) =>
          /^(auto|scroll|overlay)$/.test(window.getComputedStyle(el).overflowX));
      }
      window.__feedSideways.forEach((el) => {
        if (el.scrollWidth <= el.clientWidth + 4) return;
        // Skip only if already scrolled all the way to the right edge
        if (el.scrollLeft + el.clientWidth >= el.scrollWidth - 4) return;
        const r = el.getBoundingClientRect();
        if (r.height < 24 || r.width < 100 || r.bottom <= 0 || r.top >= window.innerHeight) return;
        zones.push([Math.round(r.top * dpr), Math.round(r.bottom * dpr)]);
      });
      window.GlassBridge.setHorizontalZones(JSON.stringify(zones));
    } catch (_) {}
  };

  const hideChrome = () => {
    // 1. Hide top Google News header bar (hamburger, logo, search, 9-dot grid, profile)
    document.querySelectorAll('header, [role="banner"]').forEach((el) => {
      el.style.setProperty('display', 'none', 'important');
    });

    // Snap the fixed category tabs bar (For you | Headlines | Local...) cleanly to top: 0
    document.querySelectorAll('div, nav, c-wiz').forEach((el) => {
      const cs = window.getComputedStyle(el);
      if (cs.position !== 'fixed') return;
      const topVal = parseFloat(cs.top);
      if (!Number.isNaN(topVal) && topVal >= 48 && topVal <= 68 && el.getBoundingClientRect().height < 80) {
        el.style.setProperty('top', '0px', 'important');
      }
    });

    // Collapse the 56px reserved header offset on body / root wrapper so stories sit flush under tabs
    if (document.body) {
      let style = document.getElementById('glass-news-chrome-style');
      if (!style) {
        style = document.createElement('style');
        style.id = 'glass-news-chrome-style';
        style.textContent = `
          header, [role="banner"], c-wiz.l1yCcb {
            display: none !important;
          }
          body > div[style*="margin-top"], body > div:first-of-type {
            margin-top: 0px !important;
          }
          .gb_qd, .gb_Rd, .gb_8d {
            display: none !important;
          }
          main {
            margin-top: -56px !important;
          }
        `;
        document.head.appendChild(style);
      }
    }

    // 2. Hide fixed bottom nav bar (Home | Following) with geometric fallback
    const known = document.querySelectorAll('c-wiz.l1yCcb');
    known.forEach((el) => {
      el.style.setProperty('display', 'none', 'important');
    });

    if (known.length === 0) {
      document.querySelectorAll('c-wiz, nav, div').forEach((el) => {
        const cs = window.getComputedStyle(el);
        if (cs.position !== 'fixed') return;
        // A short message or a small menu at the bottom is no navigation
        if (el.matches('[role], [aria-live], [aria-modal]') && !el.matches('[role="navigation"], [role="tablist"]') || el.querySelector('[role="menu"], [role="dialog"], [role="alert"], [role="status"], [aria-live]')) return;
        const bottomVal = parseFloat(cs.bottom);
        if (Number.isNaN(bottomVal) || Math.abs(bottomVal) > 4) return;
        const r = el.getBoundingClientRect();
        if (r.width < window.innerWidth * 0.85 || r.height < 40 || r.height > 125) return;
        const txt = (el.innerText || '').trim();
        if (txt.length > 0 && txt.length < 40 && el.querySelectorAll('a, button, [role="tab"]').length >= 2) {
          el.style.setProperty('display', 'none', 'important');
        }
      });
    }

    if (document.body) {
      const pb = parseFloat(window.getComputedStyle(document.body).paddingBottom) || 0;
      if (pb > 24) {
        document.body.style.setProperty('padding-bottom', '12px', 'important');
      }
    }
  };

  const run = () => {
    // Looking through the whole page is slow in a long feed, so not on every scroll
    const now = Date.now();
    if (now - (window.__feedChromeAt || 0) > 700) {
      window.__feedChromeAt = now;
      hideChrome();
    }
    reportHorizontalZones();
    // Tell the app it can lift the loading cover
    if (!window.__feedReadySent) {
      window.__feedReadySent = true;
      requestAnimationFrame(() => requestAnimationFrame(() => console.log('[GlassDiscover] READY')));
    }
  };

  run();
  if (!window.__glassNewsObserver && document.body) {
    let t;
    const schedule = () => {
      clearTimeout(t);
      t = setTimeout(run, 100);
    };
    window.__glassNewsObserver = new MutationObserver(schedule);
    window.__glassNewsObserver.observe(document.body, { childList: true, subtree: true });
    let s;
    window.addEventListener('scroll', () => {
      clearTimeout(s);
      s = setTimeout(() => {
        reportHorizontalZones(true);
        if (Date.now() - (window.__feedChromeAt || 0) > 3000) schedule();
      }, 120);
    }, { passive: true, capture: true });
    window.addEventListener('resize', schedule, { passive: true });
  }
})();
