// Finds the word under a finger, lets the finger pick more, and shows the lines that the person marked. The app itself
// puts this into its own article page, whose rules let nothing on the page run by itself.
(() => {
  if (window.__marks) return 'here';
  const { words, range } = window.__words;
  const blocks = () => [...document.querySelectorAll('[data-b]')];
  const fine = !!(window.CSS && CSS.highlights && window.Highlight);
  // Without spaces between words only the web view itself knows where one ends
  const DENSE = /[\u3040-\u30ff\u3400-\u9fff\u0e00-\u0e7f]/, WORD = /[\p{L}\p{N}\p{M}]+(?:['\u2019][\p{L}\p{N}\p{M}]+)*/gu;
  const cut = (text, how) => {
    if (window.Intl && Intl.Segmenter && (how === 'sentence' || DENSE.test(text))) {
      return [...new Intl.Segmenter(document.documentElement.lang || undefined, { granularity: how }).segment(text)]
        .filter(s => how === 'sentence' || s.isWordLike).map(s => [s.index, s.index + s.segment.length]);
    }
    return [...text.matchAll(how === 'sentence' ? /[^.!?]+(?:[.!?]+["\u201d\u2019)]*\s*|$)/g : WORD)].map(m => [m.index, m.index + m[0].length]);
  };
  const kept = new WeakMap();
  const wordsIn = el => { if (!kept.has(el)) kept.set(el, cut(words(el).text, 'word')); return kept.get(el); };

  /** The block and the letter there, or null. near: only where the finger really is on the text. */
  const letterAt = (x, y) => {
    const r = document.caretRangeFromPoint ? document.caretRangeFromPoint(x, y) : null;
    if (!r) return null;
    const node = r.startContainer, el = (node.nodeType === 3 ? node.parentElement : node).closest('[data-b]');
    if (!el || node.nodeType !== 3) return null;
    const { at } = words(el);
    let best = -1;
    for (let i = 0; i < at.length; i++) if (at[i][0] === node && at[i][1] <= r.startOffset) best = i;
    return best < 0 ? null : { el, i: best };
  };
  const touches = (r, x, y, by) => { const all = r ? [...r.getClientRects()] : []; return !all.length || all.some(b => x >= b.left - by && x <= b.right + by && y >= b.top - by && y <= b.bottom + by); };
  /** The word at that letter. Where two meet, the one that the finger is on. */
  const nearestWord = (el, i, x, y) => {
    const near = wordsIn(el).map(([a, z]) => [a, z, i < a ? a - i : i > z ? i - z : 0]).sort((p, q) => p[2] - q[2]).slice(0, 3);
    return near.find(([a, z, d]) => d < 2 && touches(range(el, a, z), x, y, 0)) || near[0] || null;
  };

  let pick = null; // { from, to }: each { el, a, z }. The finger began at from
  const parts = () => {
    if (!pick) return [];
    const all = blocks(), one = all.indexOf(pick.from.el), two = all.indexOf(pick.to.el);
    const back = two < one || two === one && pick.to.a < pick.from.a, first = back ? pick.to : pick.from, last = back ? pick.from : pick.to;
    return all.slice(Math.min(one, two), Math.max(one, two) + 1).map(el => {
      const text = words(el).text.trimEnd();
      return { el, f: el === first.el ? first.a : 0, t: el === last.el ? last.z : text.length };
    }).filter(p => p.t > p.f);
  };
  const textOf = p => words(p.el).text.slice(p.f, p.t);
  const paint = (name, ranges, rank) => {
    if (!fine) return;
    if (!ranges.length) { CSS.highlights.delete(name); return; }
    const h = new Highlight(...ranges);
    h.priority = rank;
    CSS.highlights.set(name, h);
  };
  const show = () => {
    const all = parts();
    paint('pick', all.map(p => range(p.el, p.f, p.t)).filter(Boolean), 3);
    if (!fine) blocks().forEach(b => b.classList.toggle('picked', all.some(p => p.el === b)));
  };
  const told = () => {
    const all = parts(), q = all.map(textOf).join('\n');
    return { q, n: all.reduce((n, p) => n + wordsIn(p.el).filter(([a, z]) => a >= p.f && z <= p.t).length, 0) };
  };

  // ---- what was marked --------------------------------------------------------------------

  let marks = []; // [{ id, at: [{ el, f, t }] }]
  const find = p => {
    const el = document.querySelector(`[data-b="${Number(p.b)}"]`), look = e => {
      const all = words(e).text, there = all.startsWith(p.q, p.f) ? p.f : all.indexOf(p.q);
      return there < 0 ? null : { el: e, f: there, t: there + p.q.length };
    };
    // The site may have changed the article since: then the same words somewhere else in it
    return el && look(el) || blocks().map(look).find(Boolean) || null;
  };
  const draw = list => {
    marks = list.map(m => ({ id: m.id, at: m.p.map(find).filter(Boolean) })).filter(m => m.at.length);
    paint('mark', marks.flatMap(m => m.at.map(p => range(p.el, p.f, p.t))).filter(Boolean), 1);
    if (!fine) blocks().forEach(b => b.classList.toggle('marked', marks.some(m => m.at.some(p => p.el === b))));
    return marks.length;
  };
  const markAt = (x, y) => (marks.find(m => m.at.some(p => { const r = range(p.el, p.f, p.t); return r && [...r.getClientRects()].some(b => x >= b.left - 2 && x <= b.right + 2 && y >= b.top - 3 && y <= b.bottom + 3); })) || {}).id || '';

  window.__marks = {
    /** A finger rests here. Says which word that is, or gives nothing where there is none. */
    hold: (x, y) => {
      const there = letterAt(x, y), w = there && nearestWord(there.el, there.i, x, y);
      if (!w || !touches(range(there.el, w[0], w[1]), x, y, 14)) { pick = null; show(); return null; }
      pick = { from: { el: there.el, a: w[0], z: w[1] }, to: { el: there.el, a: w[0], z: w[1] } };
      show();
      const all = words(there.el).text, before = all.slice(0, w[0]).trimEnd();
      return { ...told(), w: all.slice(w[0], w[1]), start: !before || /[.!?:\u201c"(\u2018]$/.test(before), id: markAt(x, y) };
    },
    drag: (x, y) => {
      if (!pick) return null;
      const there = letterAt(x, y), w = there && nearestWord(there.el, there.i, x, y);
      if (w && blocks().slice(...[pick.from.el, there.el].map(e => blocks().indexOf(e)).sort((a, b) => a - b)).length < 12) { pick.to = { el: there.el, a: w[0], z: w[1] }; show(); }
      return told();
    },
    /** From the word to its whole sentence. */
    sentence: () => {
      if (!pick) return null;
      const { el, a } = pick.from, all = words(el).text, s = cut(all, 'sentence').find(([f, t]) => a >= f && a < t);
      if (s) { const t = s[0] + all.slice(s[0], s[1]).trimEnd().length; pick = { from: { el, a: s[0], z: t }, to: { el, a: s[0], z: t } }; show(); }
      return told();
    },
    /** What is picked, for the app to keep. */
    take: () => parts().map(p => ({ b: Number(p.el.dataset.b), f: p.f, q: textOf(p) })),
    clear: () => { pick = null; show(); },
    draw,
    /** The mark under a tap, but not on a link, which opens. */
    at: (x, y) => { const on = document.elementFromPoint ? document.elementFromPoint(x, y) : null; return on && on.closest && on.closest('a[href]') ? '' : markAt(x, y); },
    goTo: (id, low, smooth) => {
      const m = marks.find(x => x.id === id), r = m && range(m.at[0].el, m.at[0].f, m.at[0].t);
      if (!r) return false;
      const most = document.documentElement.scrollHeight - innerHeight, to = Math.max(0, Math.min(most, scrollY + r.getBoundingClientRect().top - (innerHeight - low) * 0.3));
      if (Math.abs(to - scrollY) > 3) scrollTo({ top: to, behavior: smooth ? 'smooth' : 'auto' });
      return true;
    },
    /** Moves the page a little when what is picked lies below the card. low: how much of the screen that covers. */
    clearOf: (low, smooth) => {
      const all = parts(), last = all.length && range(all[all.length - 1].el, all[all.length - 1].f, all[all.length - 1].t), box = last && last.getBoundingClientRect();
      const by = box ? box.bottom - (innerHeight - low - 16) : 0;
      if (by > 0) scrollBy({ top: Math.min(by, Math.max(0, box.top - 90)), behavior: smooth ? 'smooth' : 'auto' });
      return by > 0;
    }
  };
  return 'new';
})()
