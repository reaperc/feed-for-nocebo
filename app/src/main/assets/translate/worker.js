// Runs the translator away from the page, so that nothing waits for it. The page hands over every byte that it needs,
// and it has no way to ask for more.
let engine = null, service = null;
const loaded = {};

const start = ({ script, wasm }) => new Promise((done, fail) => {
  const names = { int8_prepare_a: 'int8PrepareAFallback', int8_prepare_b: 'int8PrepareBFallback', int8_prepare_b_from_transposed: 'int8PrepareBFromTransposedFallback', int8_prepare_b_from_quantized_transposed: 'int8PrepareBFromQuantizedTransposedFallback', int8_prepare_bias: 'int8PrepareBiasFallback', int8_multiply_and_add_bias: 'int8MultiplyAndAddBiasFallback', int8_select_columns_of_b: 'int8SelectColumnsOfBFallback' };
  self.Module = {
    instantiateWasm: (info, ready) => {
      const math = {};
      Object.keys(names).forEach(n => { math[n] = (...a) => self.Module.asm[names[n]](...a); });
      WebAssembly.instantiate(wasm, { ...info, wasm_gemm: math }).then(x => ready(x.instance), fail);
      return {};
    },
    onRuntimeInitialized: () => {
      engine = self.Module;
      service = new engine.BlockingService({ cacheSize: 0 });
      done();
    },
    onAbort: why => fail(new Error('abort ' + why))
  };
  importScripts(script);
});

const memory = (bytes, step) => {
  const from = new Int8Array(bytes), to = new engine.AlignedMemory(from.byteLength, step);
  to.getByteArrayView().set(from);
  return to;
};
const load = ({ pair, model, list, words, words2 }) => {
  const all = new engine.AlignedMemoryList();
  [words, words2].filter(Boolean).forEach(w => all.push_back(memory(w, 64)));
  const says = { 'beam-size': 1, normalize: '1.0', 'word-penalty': 0, 'cpu-threads': 0, 'gemm-precision': 'int8shiftAlphaAll', 'skip-cost': true, alignment: 'soft', quiet: true, 'quiet-translation': true, 'max-length-break': 128, 'mini-batch-words': 1024, workspace: 128, 'max-length-factor': '2.0' };
  loaded[pair] = new engine.TranslationModel(Object.keys(says).map(k => `${k}: ${says[k]}\n`).join(''), memory(model, 256), memory(list, 64), all, null);
};

// Pieces of HTML that the page wrote itself, through one language or two
const translate = ({ pairs, texts }) => {
  const input = new engine.VectorString(), how = new engine.VectorResponseOptions();
  texts.forEach(t => { input.push_back(t); how.push_back({ alignment: false, html: true, qualityScores: false }); });
  const by = pairs.map(p => loaded[p]);
  const out = by.length > 1 ? service.translateViaPivoting(by[0], by[1], input, how) : service.translate(by[0], input, how);
  const back = texts.map((_, i) => out.get(i).getTranslatedText());
  [input, how, out].forEach(x => x.delete());
  return back;
};

self.onmessage = async ({ data: { id, what, value } }) => {
  try {
    self.postMessage({ id, value: await { start, load, translate }[what](value) });
  } catch (e) {
    self.postMessage({ id, error: String(e && e.message || e) });
  }
};
