// Lights up the part of an article that is being read aloud, and brings it into view. The app itself puts this into its
// own article page, whose rules let nothing on the page run by itself.
(() => {
  if (window.__follow) return 'here';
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
  const fine = !!(window.CSS && CSS.highlights && window.Highlight);
  const light = (name, r) => { if (!fine) return; if (r) { const h = new Highlight(r); h.priority = name === 'word' ? 1 : 0; CSS.highlights.set(name, h); } else CSS.highlights.delete(name); };
  let whole = null; // for a web view that can only light up the paragraph
  const off = () => {
    light('reading', null); light('word', null);
    if (whole) whole.classList.remove('reading');
    whole = null;
  };
  /**
   * b: the number of the block, or -1 for the headline. start: where the part begins in it. text: the part.
   * word: the letters of the part that sound right now, or null. low: how much of the screen the buttons cover.
   * go: whether to bring it into view. Says whether the page moves.
   */
  const show = (b, start, text, word, low, go, smooth) => {
    const el = document.querySelector(`[data-b="${b}"]`);
    if (!el) { off(); return false; }
    const all = words(el).text;
    let from = all.indexOf(text, Math.max(0, start - 2));
    if (from < 0) from = all.indexOf(text);
    const part = from < 0 ? null : range(el, from, from + text.length);
    light('reading', part);
    if (whole && whole !== el) whole.classList.remove('reading');
    whole = fine && part ? null : el;
    if (whole) whole.classList.add('reading');
    const now = part && word && word[1] > word[0] ? range(el, from + word[0], from + word[1]) : null;
    light('word', word && word[2] ? now : null);
    if (!go) return false;
    // A long part can be higher than the screen, so the word tells the place where it's known
    const box = (now || part || el).getBoundingClientRect(), high = innerHeight - low, most = document.documentElement.scrollHeight - innerHeight;
    if (!box.height || box.top >= high * 0.1 && (box.bottom <= high * 0.7 || !now && box.top <= high * 0.35)) return false;
    const to = Math.max(0, Math.min(most, scrollY + box.top - high * 0.28));
    if (Math.abs(to - scrollY) < 4) return false;
    scrollTo({ top: to, behavior: smooth ? 'smooth' : 'auto' });
    return true;
  };
  window.__follow = { show, off };
  return 'new';
})()
