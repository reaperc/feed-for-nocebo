// Runs in the hidden copy of the page, asked again and again until it answers: scrolls through it
// so that pictures load, then hands over the stories as text. It changes nothing on the page.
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
  const real = i => i.complete && i.naturalWidth > 1;
  const empty = stories.some(s => Array.from(s.box.querySelectorAll('img')).some(i => !real(i) && i.getBoundingClientRect().width > 50));
  if (empty && now - h.found < 6000) return null;

  const out = stories.map(({ box, link }) => {
    const copy = box.cloneNode(true);
    const from = Array.from(box.querySelectorAll('img')), to = Array.from(copy.querySelectorAll('img'));
    from.forEach((img, i) => {
      const src = img.currentSrc || img.src;
      if (src) to[i].setAttribute('src', src);
      ['srcset', 'loading', 'data-src', 'onload', 'onerror'].forEach(n => to[i].removeAttribute(n));
    });
    copy.querySelectorAll('script, iframe, style, noscript').forEach(el => el.remove());
    [copy, ...copy.querySelectorAll('*')].forEach(el => {
      // Google's scripts don't know the copy, so its hooks for them go; plain links keep working
      Array.from(el.attributes).forEach(at => {
        if (/^(id|jsaction|jscontroller|jsdata|jsmodel|jsowner|jsshadow|ping|on\w+)$/.test(at.name)) el.removeAttribute(at.name);
      });
    });
    return { html: copy.outerHTML, url: link.url.href };
  });
  const styles = Array.from(document.querySelectorAll('style')).map(s => s.textContent)
    .filter(t => t && !knownStyles.includes(S.styleKey(t)));
  let size = 0;
  return { stories: out, styles: styles.filter(t => (size += t.length) < 600000) };
})
