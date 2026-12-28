// Runs reader.js the way the app does: inside the very words that Reader.kt puts around it. A check that
// writes its own words around the script can pass while every article on the phone comes back empty.
const fs=require('fs'),path=require('path'),{JSDOM}=require('jsdom');const A=process.argv[2]||__dirname+'/../app/src/main/assets/';const src=fs.readFileSync(A+'reader.js','utf8');
let bad=0;const ok=(n,c,x='')=>{if(!c)bad++;console.log((c?'ok   ':'FAIL ')+n,c?'':x)};
const code=path.join(A,'../java/com/custom/glassdiscover'),kt=fs.readFileSync(path.join(code,'read/Reader.kt'),'utf8');
const words=(kt.match(/evaluateJavascript\(\s*"((?:[^"\\]|\\.)*)"/)||[])[1];
ok('the words around the script are in Reader.kt',!!words&&words.includes('$script'));
const inKotlin=s=>s.replace(/\\(.)/g,(_,c)=>({n:'\n',t:'\t'}[c]||c));
const run=(html,address,of=src)=>{const w=new JSDOM('<!doctype html><title>.</title>',{url:'https://my-feed.invalid/parser',runScripts:'outside-only'}).window;
  const given={html:JSON.stringify(html),address:JSON.stringify(address)};
  const whole=inKotlin(words).replace(/\$\{JSONObject\.quote\((\w+)\)\}|\$(\w+)/g,(m,n,k)=>n?given[n]:k==='script'?of:(kt.match(new RegExp(`const val ${k} = "([^"]*)"`))||[,m])[1]);
  let answer;try{answer=w.eval(whole)}catch(e){return {broke:String(e)}}
  if(typeof answer!=='string')return {nothing:String(answer)};
  try{return JSON.parse(answer)}catch(_){return {nothing:JSON.stringify(answer)}}};
const p=i=>`<p>Part ${i} of the story says that the harbor was quiet, the boats were in, and nobody expected what came next.</p>`;
const page=b=>`<html lang="en"><head><title>A new light</title></head><body>${b}</body></html>`;
let a=run(page('<article><h1>A new light</h1>'+[1,2,3,4,5,6,7,8].map(p).join('')+'</article>'),'https://news.example/a');
ok('an article comes back',Array.isArray(a.blocks)&&a.blocks.length===8&&a.title==='A new light',JSON.stringify(a).slice(0,200));
a=run(page('<article>'+[1,2,3,4,5,6,7,8].map(i=>p(i).replace('harbor',"harbor's \"old\" \\ light\u2028 </script> `${x}` // /* ")).join('')+'</article>'),"https://news.example/a?b='\"&c=1");
ok('whatever letters the page has',Array.isArray(a.blocks)&&a.blocks[7].r[0][0].includes('light `${x}` // /*'),JSON.stringify(a).slice(0,200));
a=run(page('<p>Hello.</p>'),'https://news.example/');ok('a page without one says why',a.why==='short',JSON.stringify(a));
a=run(page('<article>'+[1,2,3,4,5,6,7,8].map(p).join('')+'</article><script type="application/ld+json">{"isAccessibleForFree":false}</script>'),'https://news.example/');ok('and so does one for subscribers',a.why==='subscribers',JSON.stringify(a));
// However the script file begins and ends
const at='https://news.example/a',body=page([1,2,3,4,5,6,7,8].map(p).join(''));
for(const [n,s] of [['with a comment before it','// one\n// two\n'+src],['with empty lines before it','\n\n'+src],['with a comment after it',src.trimEnd()+' // the end']])ok('a script '+n,Array.isArray(run(body,at,s).blocks),JSON.stringify(run(body,at,s)).slice(0,120));
a=run(body,at,'(() => { null.x })');ok('a fault in the script is told apart from a page without an article',/^the script failed \(TypeError\)$/.test(a.why||''),JSON.stringify(a));
// The page and the article that the app's own tests go on with, through the screen, Listen, saved text and My radio
const tests=__dirname+'/FeedTest.java',said=fs.existsSync(tests)?fs.readFileSync(tests,'utf8'):'',of=n=>{const m=said.match(new RegExp(n+'=("(?:[^"\\\\]|\\\\.)*")'));return m&&JSON.parse(m[1])};
a=run(of('REAL_PAGE')||'',of('REAL_AT')||'');ok('the article in the app\'s tests is what the script really gives',JSON.stringify(a)===of('REAL_ARTICLE'),JSON.stringify(a).slice(0,200));
// The same mistake anywhere else: a script file straight after a word that a line break ends
const files=d=>fs.readdirSync(d,{withFileTypes:true}).flatMap(f=>f.isDirectory()?files(path.join(d,f.name)):f.name.endsWith('.kt')?[path.join(d,f.name)]:[]);
const same=files(code).filter(f=>/\b(return|throw|yield)[ \t]+\$\{?\w*(script|harvest|shared|kind)/i.test(fs.readFileSync(f,'utf8'))).map(f=>path.basename(f));
ok('no script is pasted straight after a return',!same.length,same.join());
console.log(bad?bad+' FAILED':'all passed');process.exit(bad?1:0);
