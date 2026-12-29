// The words of an article as the app counts them, and where each letter stands on the page. For follow.js and marks.js,
// which the app puts into its own article page together with this.
(() => {
  if (window.__words) return;
  // The same white space that the app takes as one, so that both count the same letters
  const WS = /[ \t\n\x0B\f\r]/;
  const known = new WeakMap();
  /** The block's words as the app reads them, with the place of each letter on the page. */
  const words = el => {
    if (known.has(el)) return known.get(el);
    let text = '';
    const at = [];
    const put = (c, node, i) => {
      if (WS.test(c)) { if (!text || text.endsWith(' ')) return; c = ' '; }
      text += c;
      at.push([node, i]);
    };
    const go = n => n.childNodes.forEach(k => {
      if (k.nodeType === 3) for (let i = 0; i < k.nodeValue.length; i++) put(k.nodeValue[i], k, i);
      else if (k.nodeName === 'BR') put(' ', k, -1);
      else go(k);
    });
    go(el);
    const all = { text, at };
    known.set(el, all);
    return all;
  };
  const range = (el, from, to) => {
    const { at } = words(el), one = at[from], last = at[to - 1];
    if (!one || !last) return null;
    const r = document.createRange();
    if (one[1] < 0) r.setStartBefore(one[0]); else r.setStart(one[0], one[1]);
    if (last[1] < 0) r.setEndAfter(last[0]); else r.setEnd(last[0], last[1] + 1);
    return r;
  };
  window.__words = { words, range };
})();
