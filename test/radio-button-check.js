// The My radio button on My feed and Read later, and the Briefing button beside it on My feed.
const fs=require('fs'),L=require('./lay.js'),M=require('./my-feed-check.js'),{open,show,story,site}=M;const A=process.argv[2]||__dirname+'/../app/src/main/assets/',rd=f=>fs.readFileSync(A+f,'utf8');
let bad=0;const ok=(n,c,x='')=>{if(!c)bad++;console.log((c?'ok   ':'FAIL ')+n,c?'':x)};
const S=[0,1,2].map(n=>site(n)),st=[1,2,3].map(i=>story(i));const find=w=>[...w.document.querySelectorAll('button')].find(b=>/^(My radio)$/.test(b.getAttribute('aria-label')||b.textContent));
const with_=(w,d)=>{w.n=0;w.GlassBridge.radio=()=>w.n++;show(w,d);return w};
let w=with_(open(null,{radio:true}),{sites:S,stories:st});ok('a button on My feed',!!find(w));find(w).click();ok('starts it, once a tap',w.n===1&&!w.asked.length);w.close();
w=with_(open(null,{radio:true}),{sites:[],stories:[]});ok('not before there is a site',!find(w));w.close();
w=with_(open(null,{radio:false}),{sites:S,stories:st});ok('off in the settings: gone',!find(w));w.close();
const brief=w=>[...w.document.querySelectorAll('button')].find(b=>/^Briefing/.test(b.textContent)),says=(d,o)=>{const x=open(null,o);x.said=0;x.GlassBridge.briefing=()=>x.said++;show(x,d);return x};
w=says({sites:S,stories:st},{briefing:true});ok('the briefing has a button too',!!brief(w));brief(w).click();ok('one tap, one briefing',w.said===1);w.close();
w=says({sites:[],stories:[]},{briefing:true});ok('not while there is nothing to tell',!brief(w));w.close();
w=says({sites:S,stories:st},{briefing:false});ok('off in the settings: gone',!brief(w));w.close();
const later=(o,saved)=>{const w=L.page('article{display:block;height:300px}','',412,'https://my-feed.invalid/later');w.n=0;w.GlassBridge={radio:()=>w.n++,readLater(){},myFeed(){},share(){},setHidden(){},saveLater(){},read(){},setBarRoom(){},setTyping(){}};w.eval(`window.__feedBlack=true;window.__feedOptions=${JSON.stringify(o)};\n${rd('feed_shared.js')}\n${rd('feed_search.js')}\n${rd('read_later.js')}`);w.eval(`window.__later.show(${JSON.stringify(saved)})`);return w};
const one=[{t:'Saved',u:'https://a.example/1',s:'A',i:'',d:Date.now(),opened:false}];
w=later({radio:true},one);const b=find(w);ok('and on Read later',!!b,w.document.body.textContent);if(b){b.click();ok('that starts it too',w.n===1)}
if(b){const all=[...b.parentElement.children].filter(e=>e.offsetParent!==null&&!e.hidden).map(e=>L.box(w,e));console.log('     row',JSON.stringify(all))}w.close();
w=later({radio:false},one);ok('off: gone there too',!find(w));w.close();
process.exitCode=bad?1:0;setTimeout(()=>process.exit(bad?1:0),50);
