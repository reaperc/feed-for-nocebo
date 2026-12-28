// The story before and after the one in the reading view, as the open page of the feed has them.
const fs=require('fs'),L=require('./lay.js');const A=process.argv[2]||__dirname+'/../app/src/main/assets/',rd=f=>fs.readFileSync(A+f,'utf8');
let bad=0;const ok=(n,c,x='')=>{if(!c)bad++;console.log((c?'ok   ':'FAIL ')+n,c?'':x)};const sleep=ms=>new Promise(r=>setTimeout(r,ms));
const now=Date.now(),went=[];
const page=(url,body,scripts,o)=>{const w=L.page('article{display:block;height:300px}',body,412,url);Object.defineProperty(w,'innerHeight',{value:800});w.got=[];const b=n=>(...a)=>w.got.push([n,...a]);w.GlassBridge={myFeed:b('myFeed'),share:b('share'),setHidden:b('hide'),saveLater:b('save'),read:b('read'),readLater:b('later'),opened:b('opened'),counted:b('counted'),search:b('search'),setBarRoom(){},setTyping(){}};
 w.Element.prototype.scrollIntoView=function(o){went.push([this,o&&o.block])};
 w.eval(`window.__feedBlack=true;window.__feedOptions=${JSON.stringify({seen:'dim',seenKeys:[],save:true,later:[],...o})};\n${scripts.map(rd).join('\n')}`);return w};
const beside=(w,from,step,go=false)=>{const a=w.eval(`window.__feedBeside(${JSON.stringify(from)},${step},${go})`);return a?JSON.parse(a):null};
const st=(n,o={})=>({t:'Story number '+n,u:`https://a.example/${n}?utm=x`,i:'',d:now-n*1e6,s:'Site A',id:'a',...o});
(async()=>{
 const MINE=['feed_shared.js','feed_search.js','my_feed.js','feed_tools.js'],S=[{id:'a',title:'Site A',host:'a.example',count:2,newest:now-36e5}];
 const mine=(list,o)=>{const w=page('https://my-feed.invalid/','',MINE,o);w.eval(`window.__mine.show(${JSON.stringify({weather:null,first:true,sites:S,stories:list})})`);return w};
 let w=mine([st(1),st(2),st(3,{u:'https://www.youtube.com/watch?v=abc'}),st(4,{a:'https://a.example/4.mp3'}),st(5,{w:true,i:'https://a.example/5.png'}),st(6)]);await sleep(150);
 let n=beside(w,st(1).u,1);ok('the next one',n&&n.t==='Story number 2'&&n.u===st(2).u&&n.s==='Site A',JSON.stringify(n));ok('the one before',beside(w,st(2).u,-1).t==='Story number 1');
 ok('looking changes nothing',!w.got.some(g=>/opened|counted/.test(g[0]))&&!went.length&&!w.document.querySelector('[data-feed-read]'));
 n=beside(w,st(2).u,1);ok('past videos, episodes, and comics',n&&n.t==='Story number 6',JSON.stringify(n));ok('and back the same way',beside(w,st(6).u,-1).t==='Story number 2');
 ok('nothing before the first',beside(w,st(1).u,-1)===null);ok('nothing after the last',beside(w,st(6).u,1)===null);ok('the same story under another address',beside(w,'https://www.a.example/1',1).t==='Story number 2');ok('a story that isn’t here',beside(w,'https://b.example/9',1)===null);
 n=beside(w,st(1).u,1,true);ok('going there: counts as opened, once',n.t==='Story number 2'&&w.got.filter(g=>g[0]==='opened').length===1&&w.got.filter(g=>g[0]==='counted').length===1,JSON.stringify(w.got));
 ok('dims it, and the feed goes along',went.length===1&&went[0][0].hasAttribute('data-feed-read')&&/number 2/.test(went[0][0].textContent)&&went[0][1]==='center');
 went.length=0;ok('at the end the feed goes down for more',beside(w,st(6).u,1,true)===null&&went.length===1&&/number 6/.test(went[0][0].textContent));w.close();
 w=mine([1,2,3].map(i=>st(i)),{hidden:['number 2']});await sleep(150);ok('hidden stories are passed over',beside(w,st(1).u,1).t==='Story number 3');w.close();
 w=mine([st(1,{same:[st(7,{u:'https://b.example/7',s:'Site B'})]}),st(2)]);await sleep(150);n=beside(w,'https://b.example/7',1);ok('from a site on the same card',n===null||n.t==='Story number 2',JSON.stringify(n));w.close();
 // Read later
 w=page('https://my-feed.invalid/later','',['feed_shared.js','feed_search.js','read_later.js','feed_tools.js'],{read:true});w.eval(`window.__later.show(${JSON.stringify([1,2,3].map(i=>({t:'Saved '+i,u:'https://a.example/'+i,s:'A',i:''})))})`);await sleep(150);
 ok('Read later',beside(w,'https://a.example/2',1).t==='Saved 3'&&beside(w,'https://a.example/2',-1).t==='Saved 1');w.close();
 // Google News, whose links only lead to the article
 const art=i=>`<article><a href="./read/CBMi${i}?hl=en">News story number ${i} with a long headline</a><div>Paper ${i}</div><button>More</button></article>`;
 w=page('https://news.google.com/home',`<main>${[1,2,3].map(art).join('')}</main>`,['feed_shared.js','feed_tools.js'],{read:true});await sleep(150);
 const a=w.document.querySelectorAll('article a')[1];a.dispatchEvent(new w.MouseEvent('click',{bubbles:true,cancelable:true}));const opened=w.got.filter(g=>g[0]==='read').pop();ok('a tap on News opens the reading view',!!opened,JSON.stringify(w.got));
 ok('News: found again by the address it was opened with',opened&&beside(w,opened[2],1).t.includes('number 3')&&beside(w,opened[2],-1).t.includes('number 1')&&/^https:\/\/news\.google\.com\/read\/CBMi3/.test(beside(w,opened[2],1).u),opened&&opened[2]);w.close();
 console.log(bad?bad+' FAILED':'all passed');process.exit(bad?1:0);
})();
