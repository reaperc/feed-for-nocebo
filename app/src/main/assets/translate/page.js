// The page that translates, which nobody sees. It gets the article's text from the app, and everything else from the
// app's own files. Its rules leave it no way to the internet.
(() => {
  const FLAGS = [['b', 1], ['i', 2], ['code', 4]];
  const told = (turn, what, value) => window.Translating.said(turn, what, JSON.stringify(value === undefined ? null : value));
  let worker = null, next = 0, turn = 0, has = '';
  const waits = {};
  const call = (what, value, give) => new Promise((ok, no) => {
    const id = ++next;
    waits[id] = { ok, no };
    worker.postMessage({ id, what, value }, give || []);
  });
  const file = async path => {
    const r = await fetch(path);
    if (!r.ok) throw new Error('missing ' + path);
    return r.arrayBuffer();
  };
  const script = async path => URL.createObjectURL(new Blob([await file(path)], { type: 'text/javascript' }));

  const begin = async () => {
    worker = new Worker(await script('/translate/worker.js'));
    worker.onmessage = ({ data }) => {
      const w = waits[data.id];
      delete waits[data.id];
      if (w) data.error === undefined ? w.ok(data.value) : w.no(new Error(data.error));
    };
    worker.onerror = e => { Object.keys(waits).forEach(k => { waits[k].no(new Error(e.message || 'worker')); delete waits[k]; }); };
    const wasm = await file('/translate/engine.wasm');
    await call('start', { script: await script('/translate/engine.js'), wasm }, [wasm]);
  };
  const end = () => {
    if (worker) worker.terminate();
    worker = null;
    has = '';
  };
  const load = async pairs => {
    for (const [pair, names] of Object.entries(pairs)) {
      const value = { pair };
      for (const n of names) value[n] = await file(`/translate/${pair}/${n}`);
      await call('load', value, names.map(n => value[n]));
    }
  };

  // ---- text with its bold parts and links, to HTML and back -----------------------------------

  const safe = s => s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
  const html = runs => runs.map(([text, flags, href], i) => {
    let t = safe(text).replace(/\n/g, '<br>');
    FLAGS.forEach(([tag, bit]) => { if (flags & bit) t = `<${tag}>${t}</${tag}>`; });
    return href ? `<a href="${i}">${t}</a>` : t;
  }).join('');
  const runsOf = (text, links) => {
    const out = [];
    const walk = (node, flags, href) => node.childNodes.forEach(n => {
      if (n.nodeType === 3 || n.nodeName === 'BR') {
        const t = n.nodeType === 3 ? n.data : '\n', last = out[out.length - 1];
        if (last && last[1] === flags && last[2] === href) last[0] += t;
        else if (t) out.push([t, flags, href]);
      } else if (n.nodeType === 1) {
        const f = FLAGS.find(([tag]) => tag.toUpperCase() === n.nodeName);
        walk(n, flags | (f ? f[1] : 0), n.nodeName === 'A' ? (links[+n.getAttribute('href')] || [])[2] || href : href);
      }
    });
    walk(new DOMParser().parseFromString(text, 'text/html').body, 0, '');
    return out;
  };
  // Japanese and Chinese have no spaces between sentences, so the translator would take a whole paragraph for one
  const sentences = runs => {
    const out = [[]];
    runs.forEach(([text, flags, href]) => {
      (text.match(/[^。！？!?\n]*[。！？!?\n]+[」』）)”"]*|[^。！？!?\n]+$/g) || [text]).forEach(part => {
        out[out.length - 1].push([part, flags, href || '']);
        if (/[。！？!?\n][」』）)”"]*$/.test(part)) out.push([]);
      });
    });
    // What stands in quotation marks isn't over at its last sentence
    return out.filter(s => s.some(r => r[0].trim()));
  };
  const joined = (parts, space) => {
    const out = [];
    parts.forEach((runs, i) => {
      if (i && space && out.length && !/\s$/.test(out[out.length - 1][0])) out.push([' ', 0, '']);
      // The translator leaves a space between a link and the full stop after it
      runs.forEach(([t, flags, href], j) => out.push([j ? t.replace(/^ +(?=[.,;](\s|$))/, '') : t, flags, href]));
    });
    // One run for what looks the same
    return out.reduce((all, r) => {
      const last = all[all.length - 1];
      if (last && last[1] === r[1] && last[2] === r[2]) last[0] += r[0]; else all.push([...r]);
      return all;
    }, []);
  };

  // [parts]: [number, runs]. Tells each few as they are done, from the top
  const go = async (now, { pairs, from, to, parts }) => {
    turn = now;
    try {
      const names = Object.keys(pairs);
      if (has !== names.join()) {
        // A new start for other languages: the ones before would stay in the phone's memory
        end();
        await begin();
        await load(pairs);
        has = names.join();
      }
      const cut = /^(ja|zh)/.test(from), space = !/^(ja|zh|th)/.test(to);
      const list = parts.map(([n, runs]) => ({ n, texts: cut ? sentences(runs) : [runs] })).filter(p => p.texts.length);
      let done = 0;
      while (list.length) {
        if (turn !== now) return;
        const some = [];
        let size = 0;
        while (list.length && size < (cut ? 220 : 500)) { const p = list.shift(); some.push(p); size += p.texts.flat().reduce((a, r) => a + r[0].length, 0); }
        const said = await call('translate', { pairs: names, texts: some.flatMap(p => p.texts.map(html)) });
        if (turn !== now) return;
        let at = 0;
        const back = some.map(p => [p.n, joined(p.texts.map(t => runsOf(said[at++], t)), space)]);
        done += some.length;
        told(now, 'part', { back, done, all: done + list.length });
      }
      told(now, 'done');
    } catch (e) {
      end();
      if (turn === now) told(now, 'fault', String(e && e.message || e).slice(0, 200));
    }
  };
  window.__translate = { go, stop: () => { turn = 0; } };
  told(0, 'ready');
})();
