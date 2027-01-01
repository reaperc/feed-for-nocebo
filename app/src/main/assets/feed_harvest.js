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
  const big = i => i.getBoundingClientRect().width > 50, lacks = i => !S.hasPicture(i) && !S.laterAddress(i);
  const pictures = s => Array.from(s.box.querySelectorAll('img')), blank = s => pictures(s).some(i => big(i) && lacks(i));
  // Counted from the end of the scrolling, which is when Google starts on the last ones. The app gives up after 12 seconds
  h.there = h.there || now;
  if (now - h.there < 3000 && performance.now() < 10000 && stories.some(s => pictures(s).some(i => lacks(i) && (big(i) || i.getAttribute('src'))))) return null;
  // A story still without its picture would stay so for good. It waits for another time, unless hardly any would be left
  const whole = stories.filter(s => !blank(s)), ready = whole.length >= 3 ? whole : stories;

  // Google's three-dot menu, in the lower right corner of its column, can't work on a copy
  const menuOf = (box) => {
    const c = box.getBoundingClientRect(), screen = document.documentElement.clientWidth, all = Array.from(box.querySelectorAll('*'));
    const column = all.map(el => el.getBoundingClientRect()).find(r => r.height > 0 && r.width > screen * 0.5 && r.width <= screen * 0.93 && Math.abs(r.left - (screen - r.right)) <= 6);
    const right = column ? column.right : c.right;
    const small = all.filter(el => {
      const r = el.getBoundingClientRect(), x = r.left + r.width / 2, y = r.top + r.height / 2;
      return r.width >= 8 && r.width <= 64 && r.height >= 8 && r.height <= 64 && x > right - 70 && x < right && y > c.bottom - 90 && y < c.bottom &&
        el.tagName !== 'IMG' && !el.querySelector('img') && !S.clean(el.textContent);
    });
    return small.filter(el => !small.includes(el.parentElement));
  };

  const out = ready.map(({ box, link }) => {
    const copy = box.cloneNode(true);
    const from = Array.from(box.querySelectorAll('img')), to = Array.from(copy.querySelectorAll('img'));
    from.forEach((img, i) => {
      const src = S.hasPicture(img) ? img.currentSrc || img.src : S.laterAddress(img) || img.src;
      if (src) to[i].setAttribute('src', src);
      // An empty picture can have a white background, which looks like a dot
      if (lacks(img) && img.getAttribute('src')) to[i].style.visibility = 'hidden';
      Array.from(to[i].attributes).map(a => a.name).filter(n => /^(srcset|loading|onload|onerror|data-(.*[-_])?src(set)?)$/.test(n)).forEach(n => to[i].removeAttribute(n));
    });
    const each = Array.from(box.querySelectorAll('*')), copies = Array.from(copy.querySelectorAll('*'));
    menuOf(box).forEach(el => copies[each.indexOf(el)].remove());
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
