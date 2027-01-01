// Takes an article out of a page that the app has fetched. The page is only parsed here, in a document that
// never runs scripts, loads anything, or is shown. What comes out is plain data: text, links and picture addresses.
((html, address) => {
  const doc = new DOMParser().parseFromString(html, 'text/html');
  const all = (q, of) => Array.from((of || doc).querySelectorAll(q));
  const clean = t => (t || '').replace(/[\s\u00a0\u200b\ufeff]+/g, ' ').trim();
  const meta = (...names) => { for (const n of names) { const m = doc.querySelector(`meta[property="${n}"], meta[name="${n}"]`), v = m && clean(m.getAttribute('content')); if (v) return v; } return ''; };
  let base = address;
  try { const b = doc.querySelector('base[href]'); if (b) base = new URL(b.getAttribute('href'), address).href; } catch (_) {}
  const web = u => { try { const x = new URL(u, base); return /^https?:$/.test(x.protocol) ? x.href : ''; } catch (_) { return ''; } };

  // ---- not for everyone -------------------------------------------------------------------
  // A site that says its article is for subscribers gets its way, also when the text came along. But what it says about
  // the newspaper as a whole, or about the other stories on the page, isn't about this article.
  const tier = meta('article:content_tier').toLowerCase(), labels = [];
  let known = 0;
  const same = u => { try { const x = new URL(u, address); return x.hostname.replace(/^(www|m|amp)\./, '') + x.pathname.replace(/\/+$/, ''); } catch (_) { return ''; } };
  const here = new Set([address, (doc.querySelector('link[rel="canonical"]') || document.createElement('a')).getAttribute('href') || address, meta('og:url') || address].map(same));
  const typeOf = x => [].concat(x['@type'] || []).map(String);
  const OTHERS = /^(isPartOf|hasPart|itemListElement|citation|mentions|about|publisher|author|creator|isBasedOn|relatedLink|significantLink|comment|offers|potentialAction|breadcrumb|workExample|subjectOf|video|audio|image)$/;
  const walk = (x, deep) => {
    if (!x || typeof x !== 'object' || deep > 6 || known++ > 4000) return;
    if (Array.isArray(x)) { x.forEach(y => walk(y, deep + 1)); return; }
    const says = /^(true|false)$/i.exec(String(x.isAccessibleForFree)), parts = [].concat(x.hasPart || []).filter(p => p && /^false$/i.test(String(p.isAccessibleForFree)));
    const type = typeOf(x), article = type.some(t => /(Article|BlogPosting|Report|Review)$/.test(t));
    if (says || parts.length || article) {
      const at = [x.url, x['@id'], typeof x.mainEntityOfPage === 'object' && x.mainEntityOfPage ? x.mainEntityOfPage['@id'] || x.mainEntityOfPage.url : x.mainEntityOfPage].filter(u => typeof u === 'string' && /^(https?:|\/)/.test(u)).map(same);
      labels.push({ free: says ? /true/i.test(says[0]) : null, parts, article, here: at.some(u => here.has(u)), away: at.length > 0 });
    }
    Object.entries(x).forEach(([k, y]) => { if (!OTHERS.test(k)) walk(y, deep + 1); });
  };
  all('script[type="application/ld+json"]').forEach(s => { try { walk(JSON.parse(s.textContent), 0); } catch (_) {} });
  // What is said about this very article. Where the page doesn't tell which one that is, everything it says counts
  const some = f => { const l = labels.filter(f); return l.length ? l : null; };
  const mine = some(l => l.here && (l.free !== null || l.parts.length)) || (some(l => l.here || l.article && !l.away) ? labels.filter(l => !l.away) : labels);
  const says = mine.filter(l => l.free !== null), free = says.length > 0 && says.every(l => l.free) || !says.length && !mine.some(l => l.parts.length) && tier === 'free';
  // A part for subscribers, named by where it stands. Many sites leave that in every page, also in those without such a part
  const there = p => [].concat(p.cssSelector || []).some(q => { try { return all(String(q)).some(e => clean(e.textContent).length > 40); } catch (_) { return true; } });
  let locked = tier === 'locked' || tier === 'metered' && !free || says.some(l => !l.free) || mine.some(l => l.parts.some(p => !free || there(p)));
  const body = doc.querySelector('[itemprop="articleBody"]');
  if (all('[itemprop="isAccessibleForFree"]').some(e => {
    const box = e.closest('[itemscope]');
    return /^false$/i.test(clean(e.getAttribute('content') || e.textContent)) && !(body && box && !box.contains(body) && !body.contains(box));
  })) locked = true;
  if (locked) return JSON.stringify({ why: 'subscribers' });
  const WALL = '[class*="paywall" i], [id*="paywall" i], [class*="regwall" i], [class*="subscriber-only" i], [class*="subscribers-only" i]';
  // An empty box waits for a wall that may never come, and "no-paywall" says the opposite
  const walled = !free && all(WALL).some(e => e !== doc.body && !/^(HTML|SCRIPT|STYLE|TEMPLATE|LINK|META)$/.test(e.tagName) && !/(^|[-_\s])(no|non|without|free)[-_]?paywall|paywall[-_]?(free|none|off|disabled)/i.test(e.className + ' ' + e.id) && (clean(e.textContent) || e.querySelector('iframe, form')));

  const title = meta('og:title', 'twitter:title') || clean((doc.querySelector('h1') || {}).textContent) || clean(doc.title);
  const byline = [meta('author', 'article:author', 'parsely-author'), clean((doc.querySelector('[rel="author"], [itemprop="author"] [itemprop="name"]') || {}).textContent)].find(x => x && !/^https?:/.test(x) && x.length < 90) || '';
  const time = doc.querySelector('time[datetime]');
  const when = Date.parse(meta('article:published_time', 'datePublished', 'date') || (time && time.getAttribute('datetime')) || '') || 0;
  const site = meta('og:site_name');
  const lead = web(meta('og:image:secure_url', 'og:image', 'twitter:image') || 'about:');
  const keep = !/\bnoarchive\b|^\s*none\s*$/i.test(meta('robots'));

  // ---- away with what isn't the article ------------------------------------------------------
  // A heading over a player that won't be in the article. Its box holds the heading and the player, and no other words
  const PLAYER = 'iframe, video, object, embed, [class*="video" i], [id*="video" i], [class*="player" i], [id*="player" i]';
  const LABEL = /^((latest|featured|recommended|related|trending) videos?|advertisement|advertisements|article continues (below|after)[^.!?]{0,30})$/i, BRAND = /^[Vv]ideos? (by|from) [A-Z0-9][^.,!?:]{1,40}$|^VIDEOS? (BY|FROM) [^.,!?:]{2,40}$/;
  const label = t => LABEL.test(t) || BRAND.test(t);
  const said = e => { let t = ''; const go = n => n.childNodes.forEach(k => { if (k.nodeType === 3) t += k.nodeValue + ' '; else if (k.nodeType === 1 && !/^(SCRIPT|STYLE|NOSCRIPT|TEMPLATE|IFRAME|VIDEO|OBJECT|BUTTON|SVG)$/i.test(k.nodeName)) go(k); }); go(e); return clean(t); };
  const orphans = new Set(all('h1, h2, h3, h4, h5, h6').filter(h => {
    const t = said(h);
    if (!t || t.length > 90) return false;
    if (label(t)) return true;
    for (let b = h.parentElement; b && b !== doc.body; b = b.parentElement) {
      if (b.textContent.length > 20000 || said(b) !== t) return false;
      if (all(PLAYER, b).some(e => !e.contains(h)) && !b.querySelector('img')) return true;
    }
    return false;
  }));
  all('script, style, template, svg, canvas, form, button, input, select, textarea, iframe, object, embed, audio, video, nav, aside, footer, dialog, [hidden], [aria-hidden="true"], [role="navigation"], [role="complementary"], [role="dialog"], [role="banner"]').forEach(e => e.remove());
  all('[style]').forEach(e => { if (/display\s*:\s*none|visibility\s*:\s*hidden/i.test(e.getAttribute('style'))) e.remove(); });
  const size = e => clean(e.textContent).length;
  const whole = size(doc.body) || 1;
  const JUNK = /(^|[-_ ])(comments?|disqus|related|recirc\w*|recommended|share|sharing|social|newsletter|signup|subscribe|promo\w*|advert\w*|ads?|adslot|sponsor\w*|breadcrumbs?|cookies?|consent|popup|modal|outbrain|taboola|widget|sidebar|toolbar|pagination|author-bio|read-more|most-popular|trending)([-_ ]|$)/i;
  all('div, section, ul, ol, p, header, figure, span, a').forEach(e => {
    if (e.isConnected && JUNK.test(e.className + ' ' + e.id) && size(e) < whole * 0.35) e.remove();
  });

  // ---- which box holds the article -----------------------------------------------------------
  const own = e => clean(Array.from(e.childNodes).filter(n => n.nodeType === 3).map(n => n.nodeValue).join(' ')).length;
  const linked = e => all('a', e).reduce((n, a) => n + size(a), 0) / (size(e) || 1);
  const scores = new Map();
  all('p, pre, blockquote, div').forEach(e => {
    if (e.tagName === 'DIV' && own(e) < 80) return;
    const n = size(e);
    if (n < 25 || linked(e) > 0.6) return;
    const worth = 1 + (clean(e.textContent).match(/[,、。，]/g) || []).length * 0.5 + Math.min(n / 100, 4);
    let up = e.tagName === 'DIV' ? e : e.parentElement;
    for (const part of [1, 0.6, 0.3]) {
      if (!up || up === doc.documentElement) break;
      scores.set(up, (scores.get(up) || 0) + worth * part);
      up = up.parentElement;
    }
  });
  let root = null, best = 0;
  scores.forEach((s, e) => { const v = s * (1 - linked(e)); if (v > best) { best = v; root = e; } });
  if (!root) return JSON.stringify({ why: walled ? 'subscribers' : 'short' });
  // An article in several sections: take the box around them, but no lists of links beside them
  const listed = e => size(e) > 60 && linked(e) > 0.5;
  const other = new Set();
  for (let i = 0; i < 4 && root.parentElement && root.parentElement !== doc.documentElement && root.tagName !== 'ARTICLE' && root.tagName !== 'BODY'; i++) {
    const p = root.parentElement;
    if (size(p) > size(root) * 1.3 && linked(p) < 0.3) { Array.from(p.children).forEach(k => { if (k !== root && listed(k)) other.add(k); }); root = p; } else break;
  }
  // Some sites put every section, or every paragraph, in boxes of its own that hold nothing else. Then the box found
  // above is only a part, and the other parts stand beside it: boxes of the same kind, with plain paragraphs in them.
  const kindOf = e => new Set(e.className.toLowerCase().replace(/\d+/g, '').split(/\s+/).filter(Boolean));
  const alike = (a, b) => {
    if (a.tagName !== b.tagName) return false;
    if (/\d/.test(a.id) && a.id.replace(/\d+/g, '#') === b.id.replace(/\d+/g, '#')) return true;
    const x = kindOf(a), y = kindOf(b), both = [...x].filter(n => y.has(n)).length;
    return x.size + y.size === 0 || both > Math.max(x.size, y.size) / 2;
  };
  const told = e => (e.tagName === 'P' ? [e] : all('p', e)).some(x => size(x) >= 25 && linked(x) < 0.3);
  const spoken = e => told(e) || (e.tagName === 'DIV' ? [e] : []).concat(all('div', e)).some(x => own(x) >= 40 && linked(x) < 0.3);
  const SHOWS = 'p, h1, h2, h3, h4, figure, img, ul, ol, pre, blockquote, table';
  // A headline that is a link leads to another story
  const teaser = e => all('h2, h3, h4', e).some(h => linked(h) > 0.8);
  const widen = (from, loose) => {
    const part = all('p', from).length ? told : spoken;
    let c = from, found = from;
    for (let i = 0; i < 12; i++) {
      const p = c.parentElement;
      // A box with a headline of its own is a whole story, and the ones beside it are other stories
      if (!p || p === doc.documentElement || /^(ARTICLE|MAIN|BODY)$/.test(c.tagName) || c.querySelector('h1, article')) break;
      if (size(p) > size(c)) {
        const beside = Array.from(p.children), same = beside.filter(k => k !== c && (loose ? k.tagName === c.tagName : alike(k, c)) && part(k) && !listed(k) && !teaser(k) && !k.querySelector('h1, article'));
        if (same.length) {
          const last = Math.max(beside.indexOf(c), ...same.map(k => beside.indexOf(k)));
          beside.forEach((k, n) => { if (k !== c && !same.includes(k) && (n > last || listed(k) || !(k.matches(SHOWS) || k.querySelector(SHOWS)))) other.add(k); });
          found = p;
        } else if (size(p) > size(c) * (size(c) < 1200 ? 1.3 : 1.02)) break; // around a short part there may be a caption
      }
      c = p;
    }
    return found;
  };
  const marked = all('[itemprop="articleBody"]').sort((a, b) => size(b) - size(a))[0];
  if (marked && size(marked) > size(root) * 0.5) { root = marked; other.clear(); }
  else {
    // The largest box can also be a few words about the writer below a story of short parts. Then the story itself goes first
    if (!told(root)) {
      const known = [...other], near = widen(root);
      other.clear();
      known.forEach(k => other.add(k));
      if (all('p', near).filter(told).length > 2) {
        best = 0;
        scores.forEach((s, e) => { const v = s * (1 - linked(e)); if (v > best && near.contains(e) && e !== near && told(e)) { best = v; root = e; } });
      }
    }
    root = widen(root);
  }
  // Still too little for an article: then their names don't have to match either
  if (root !== marked && size(root) < (/[\u3040-\u30ff\u3400-\u9fff\uac00-\ud7af]/.test(root.textContent) ? 200 : 500)) root = widen(root, true);

  // ---- its text, links and pictures ----------------------------------------------------------
  const blocks = [], pictures = new Set();
  let run = [], kind = 'p', chars = 0;
  const flush = () => {
    let r = run;
    run = [];
    if (kind !== 'pre') {
      r = r.map(x => [x[0].replace(/[^\S\n]+/g, ' ').replace(/ *\n */g, '\n'), x[1], x[2]]).filter(x => x[0]);
      while (r.length && !r[0][0].trim()) r.shift();
      while (r.length && !r[r.length - 1][0].trim()) r.pop();
      if (r.length) { r[0][0] = r[0][0].trimStart(); r[r.length - 1][0] = r[r.length - 1][0].trimEnd(); }
    }
    const text = r.map(x => x[0]).join('');
    if (!text.trim() || blocks.length > 700 || chars > 250000) return;
    chars += text.length;
    blocks.push({ k: kind, r });
  };
  const largest = set => (set || '').split(/,\s+/).map(x => x.trim().split(/\s+/)).filter(x => x[0]).map(x => [x[0], parseFloat(x[1]) || 1]).filter(x => x[1] <= 1700).sort((a, b) => b[1] - a[1]).map(x => x[0])[0];
  const pictureOf = img => {
    if (+img.getAttribute('width') && +img.getAttribute('width') < 120) return '';
    const from = ['data-src', 'data-lazy-src', 'data-original', 'data-image'].map(n => img.getAttribute(n)).find(Boolean) || largest(img.getAttribute('data-srcset') || img.getAttribute('srcset')) || img.getAttribute('src') || '';
    return /^data:/.test(from) ? '' : web(from);
  };
  const picture = (img, words) => {
    const u = pictureOf(img);
    if (!u) return;
    const key = u.replace(/[?#].*$/, '');
    if (pictures.has(key) || pictures.size > 60) return;
    pictures.add(key);
    flush();
    const block = { k: 'img', u: u.replace(/^http:/, 'https:'), c: clean(words).slice(0, 400), a: clean(img.getAttribute('alt')).slice(0, 300) };
    // The room it will take, so that nothing jumps when it comes
    const w = Math.round(+img.getAttribute('width')), h = Math.round(+img.getAttribute('height'));
    if (w > 0 && h > 0 && w < 20000 && h < 20000 && w / h > 0.2 && w / h < 8) { block.w = w; block.h = h; }
    blocks.push(block);
  };
  const BOX = /^(P|DIV|SECTION|ARTICLE|MAIN|HEADER|UL|OL|DL|DT|DD|TABLE|TBODY|THEAD|TR|HR|ADDRESS|DETAILS|SUMMARY|FIGCAPTION|C-WIZ)$/;
  const go = (node, flags, href, deep) => {
    if (deep > 200) return;
    for (const n of node.childNodes) {
      if (n.nodeType === 3) { if (n.nodeValue) run.push([n.nodeValue, flags, href]); continue; }
      if (n.nodeType !== 1 || other.has(n)) continue;
      const t = n.tagName;
      if (t === 'BR') { run.push(['\n', flags, href]); continue; }
      if (t === 'IMG') { picture(n, ''); continue; }
      if (t === 'FIGURE') {
        const imgs = all('img', n), cap = n.querySelector('figcaption');
        if (imgs.length) { flush(); imgs.forEach((i, k) => picture(i, k === imgs.length - 1 && cap ? cap.textContent : '')); continue; }
      }
      const inside = (k) => { flush(); const was = kind; kind = k; go(n, flags, href, deep + 1); flush(); kind = was; };
      if (/^H[1-6]$/.test(t)) { if (!orphans.has(n)) inside('h'); }
      else if (t === 'LI') inside('li');
      else if (t === 'BLOCKQUOTE') inside('q');
      else if (t === 'PRE') inside('pre');
      else if (t === 'TD' || t === 'TH') { go(n, flags, href, deep + 1); run.push(['  ', flags, '']); }
      else if (BOX.test(t)) inside(kind);
      else if (t === 'A') go(n, flags, /^#/.test(n.getAttribute('href') || '#') ? href : web(n.getAttribute('href')), deep + 1);
      else go(n, flags | (/^(B|STRONG)$/.test(t) ? 1 : /^(I|EM|CITE)$/.test(t) ? 2 : /^(CODE|KBD|SAMP|TT)$/.test(t) ? 4 : 0), href, deep + 1);
    }
  };
  go(root, 0, '', 0);
  flush();

  const words = b => (b.r || []).map(x => x[0]).join('');
  const plain = t => clean(t).toLowerCase();
  let out = blocks.filter((b, i) => {
    if (b.k === 'h' && i < 4 && plain(words(b)) === plain(title)) return false;
    // "Read also: …" lines that only lead to other articles
    const linkText = (b.r || []).filter(x => x[2]).map(x => x[0]).join('');
    return !(b.k !== 'img' && b.k !== 'h' && linkText.length > words(b).length * 0.6 && words(b).length < 160 && /^(read|see|also|related|more|next|watch|関連|あわせて)\b/i.test(words(b)));
  });
  // Labels that aren't headings on every site
  out = out.filter(b => !(b.k === 'p' && label(clean(words(b)))));
  while (out.length && out[out.length - 1].k === 'h') out.pop();
  const text = out.reduce((n, b) => n + (b.k === 'p' || b.k === 'li' || b.k === 'q' ? words(b).length : 0), 0);
  const cjk = /[\u3040-\u30ff\u3400-\u9fff\uac00-\ud7af]/.test(out.map(words).join('').slice(0, 2000));
  if (walled && text < (cjk ? 900 : 1800)) return JSON.stringify({ why: 'subscribers' });
  if (text < (cjk ? 200 : 500)) return JSON.stringify({ why: 'short' });
  if (lead && !out.slice(0, 3).some(b => b.k === 'img') && !pictures.has(lead.replace(/[?#].*$/, ''))) out.unshift({ k: 'img', u: lead.replace(/^http:/, 'https:'), c: '', a: '' });
  const html0 = doc.documentElement;
  return JSON.stringify({ title: title.slice(0, 300), by: byline, site: site.slice(0, 80), when, keep, lang: /^[a-zA-Z-]{2,20}$/.test(html0.lang) ? html0.lang : '', rtl: (html0.dir || doc.body.dir || '').toLowerCase() === 'rtl', blocks: out });
})
