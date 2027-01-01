// Learn my interests: the page tells the headlines of Discover's own stories, each once, and only while it's on.
const fs=require('fs');const head=fs.readFileSync(__dirname+'/more-stories-check.js','utf8').split('\n(async()=>{')[0];
const {open,S,R,till,sleep}=new Function('require','__dirname','process',head+'\nreturn {open,S,R,till,sleep};')(require,__dirname,process);
let bad=0;const ok=(n,c,x='')=>{if(!c)bad++;console.log((c?'ok   ':'FAIL ')+n,c?'':x)};
const mine=Array.from({length:20},(_,i)=>({t:'My story '+i,u:'https://m'+i+'.example/a',i:'https://p.example/'+i+'.jpg',s:'Site M'+i,d:Date.now()-i*36e5,dated:true}));
const start=o=>{const w=open(R(12),Array.from({length:20},(_,i)=>[0,1,2,3,4].map(k=>100+i*5+k)),{tall:800,opts:{metered:false,mix:5,...o}});w.told=[];w.opened46=[];w.GlassBridge.headlinesSeen=x=>w.told.push(...JSON.parse(x));w.GlassBridge.learnFrom=t=>w.opened46.push(t);w.GlassBridge.mixStories=()=>setTimeout(()=>w.eval(`window.__feedMore.mix(${JSON.stringify(mine)})`),20);w.GlassBridge.opened=()=>0;w.GlassBridge.counted=()=>0;return w};
(async()=>{
 let w=start({learn:true});await till(()=>w.told.length>=12);await till(()=>w.document.querySelector('.feed-fill'));await sleep(1600);
 ok('tells Discover\'s headlines',w.told.length>=12&&w.told.every(t=>typeof t==='string'&&t.length>2),w.told+'');ok('each once',new Set(w.told).size===w.told.length);ok('not those from My feed',!w.told.some(t=>/My story/.test(t)),w.told+'');
 const n=w.told.length;w.__feedToolsRun();await sleep(1500);ok('not again',w.told.length===n);
 const s=S(w)[0],a=s.querySelector('a[href]');a.addEventListener('click',e=>e.preventDefault());a.click();ok('an opened story is told by its title',w.opened46.length===1&&w.opened46[0].length>2,JSON.stringify(w.opened46));w.close();
 w=start({learn:false});await sleep(2500);const b=S(w)[0].querySelector('a[href]');b.addEventListener('click',e=>e.preventDefault());b.click();ok('off: nothing is told',!w.told.length&&!w.opened46.length);w.close();
 console.log(bad?bad+' FAILED':'all passed');process.exit()})();
