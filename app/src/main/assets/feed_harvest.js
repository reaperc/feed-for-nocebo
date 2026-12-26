// Runs in the hidden copy of the page, asked about 10 times a second until it answers: scrolls through
// it so that Google fills in the pictures' addresses, then hands over the stories as text.
((knownStyles) => {
  const S = window.__feedShared;
  const h = window.__feedHarvest = window.__feedHarvest || { began: Date.now(), step: 0 };
  const now = Date.now();
  const list = S.findList().feedList;
  if (!list) return null;
  const stories = S.storiesIn(list).map(box => ({ box, link: S.linkIn(box) })).filter(s => s.link);
  if (stories.length < 2) return null;
  h.found = h.found || now;

  const box = S.scrollerOf(list);
  const end = box.scrollHeight - window.innerHeight;
  if (box.scrollTop < end - 4 && h.step < 14) {
    h.step++;
    box.scrollTop = Math.min(end, h.step * window.innerHeight * 0.8);
    return null;
  }
  // The address is enough: the visible page loads the picture itself, long before it is reached
  const real = i => /^https:/.test(i.currentSrc || i.src) || /^data:/.test(i.src) && i.src.length > 300 || i.complete && i.naturalWidth > 1;
  const empty = stories.some(s => Array.from(s.box.querySelectorAll('img')).some(i => !real(i) && i.getBoundingClientRect().width > 50));
  if (empty && now - h.found < 2500) return null;

  const out = stories.map(({ box, link }) => {
    const copy = box.cloneNode(true);
    const from = Array.from(box.querySelectorAll('img')), to = Array.from(copy.querySelectorAll('img'));
    from.forEach((img, i) => {
      const src = img.currentSrc || img.src;
      if (src) to[i].setAttribute('src', src);
      ['srcset', 'loading', 'data-src', 'onload', 'onerror'].forEach(n => to[i].removeAttribute(n));
    });
    // Whole addresses, so that a link still works on a page that isn't Google's
    const links = [box, ...box.querySelectorAll('a[href]')].filter(a => a.matches('a[href]')), same = [copy, ...copy.querySelectorAll('a[href]')].filter(a => a.matches('a[href]'));
    links.forEach((a, i) => same[i].setAttribute('href', a.href));
    copy.querySelectorAll('script, iframe, style, noscript').forEach(el => el.remove());
    [copy, ...copy.querySelectorAll('*')].forEach(el => {
      // Google's scripts don't know the copy, so its hooks for them go; plain links keep working
      Array.from(el.attributes).forEach(at => {
        if (/^(id|jsaction|jscontroller|jsdata|jsmodel|jsowner|jsshadow|ping|on\w+)$/.test(at.name)) el.removeAttribute(at.name);
      });
    });
    return { html: copy.outerHTML, url: link.url.href, k: S.storyKey(link.url.href) };
  });
  const styles = {}, ids = [];
  let size = 0;
  Array.from(document.querySelectorAll('style')).map(x => x.textContent).filter(Boolean).forEach(t => {
    const id = S.styleKey(t);
    ids.push(id);
    if (!knownStyles.includes(id) && (size += t.length) < 600000) styles[id] = t;
  });
  // The boxes around the stories, by their names only: some of Google's styles count on them
  const names = el => Object.fromEntries(Array.from(el.attributes).filter(a => /^(class|dir|lang|role|data-[\w-]+)$/.test(a.name) && a.value.length < 200).map(a => [a.name, a.value]));
  const around = [];
  for (let el = list; el && el !== document.body && around.length < 30; el = el.parentElement) around.unshift({ t: el.tagName.toLowerCase(), a: names(el) });
  const cs = getComputedStyle(list);
  const frame = { html: names(document.documentElement), body: names(document.body), around, font: { 'font-family': cs.fontFamily, 'font-size': cs.fontSize, 'line-height': cs.lineHeight, color: cs.color } };
  return { stories: out, ids, styles, frame };
})
