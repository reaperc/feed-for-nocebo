// Blocked sources: what the feed tells the app about who is in it, blocking by address and by name on every tab, and Return to top.
const fs=require('fs'),L=require('./lay.js');const A=process.argv[2]||__dirname+'/../app/src/main/assets/',rd=f=>fs.readFileSync(A+f,'utf8');
let bad=0;const ok=(n,c,x='')=>{if(!c)bad++;console.log((c?'ok   ':'FAIL ')+n,c?'':x)};const sleep=ms=>new Promise(r=>setTimeout(r,ms));const till=async(f,ms=4000)=>{for(const t=Date.now();Date.now()-t<ms;){try{if(f())return true}catch(_){}await sleep(15)}return false};
const base={save:true,later:[]},now=Date.now();
const page=(url,body,scripts,o,css='')=>{const w=L.page('article{display:block;height:300px}'+css,body,412,url);Object.defineProperty(w,'innerHeight',{value:800});w.got=[];const b=n=>(...a)=>w.got.push([n,...a]);w.GlassBridge={myFeed:b('myFeed'),setHidden:b('hide'),sourcesSeen:b('seen'),boxScrolledTo:b('box'),setBarRoom(){},setTyping(){}};
 w.eval(`window.__feedBlack=true;window.__feedOptions=${JSON.stringify({...base,...o})};\n${scripts.map(rd).join('\n')}`);return w};
const seen=w=>w.got.filter(g=>g[0]==='seen').flatMap(g=>JSON.parse(g[1])).map(x=>x.join('|')).sort().join(', ');
// Google News: a name and never an address
const art=(id,t,s)=>`<article id=${id}><div><span>${s}</span><button>More</button></div><h4><a href="./read/${id}?hl=en">${t}</a></h4><time>2 hours ago</time></article>`;
const NEWS=`<main>${art('n1','Moon over the harbor tonight','Fox News')}${art('n2','Bakery wins a big prize','The Daily Comet')}${art('n3','Trains run late again','BBC')}${art('n4','A quiet day at sea','Fox')}</main>`;
const news=o=>page('https://news.google.com/home',NEWS,['feed_shared.js','news_enhance.js','feed_tools.js'],o);
const left=w=>[...w.document.querySelectorAll('article')].filter(a=>w.getComputedStyle(a).display!=='none').map(a=>a.id).join(' ');
// My feed: a name and an address
const S=[{id:'a',title:'Star News',host:'stars.example',count:2,newest:now},{id:'b',title:'Alpha',host:'alpha.example',count:1,newest:now},{id:'y',title:'Comet Channel',host:'youtube.com',count:1,newest:now}];
const st=(n,s,u,id)=>({t:'Story number '+n,u,i:'',d:now-n*1e6,s,id});const LIST=[st(1,'Star News','https://www.stars.example/1','a'),st(2,'Alpha','https://alpha.example/2','b'),st(3,'Comet Channel','https://www.youtube.com/watch?v=3','y')];
const mine=o=>{const w=page('https://my-feed.invalid/','',['feed_shared.js','feed_search.js','my_feed.js','feed_tools.js'],o);w.eval(`window.__mine.show(${JSON.stringify({weather:null,first:true,sites:S,stories:LIST})})`);return w};
const titles=w=>[...w.document.querySelectorAll('.card h3')].filter(h=>w.getComputedStyle(h.closest('.card')).display!=='none').map(h=>h.textContent.slice(-1)).join(' ');
(async()=>{
 let w=news({});ok('News: every story is there',left(w)==='n1 n2 n3 n4',left(w));ok('News tells the names, without an address',await till(()=>w.got.some(g=>g[0]==='seen'))&&seen(w)==='BBC|, Fox News|, Fox|, The Daily Comet|',seen(w));
 const n=w.got.length;w.eval(rd('feed_tools.js'));await sleep(1000);ok('each only once',w.got.filter(g=>g[0]==='seen').length===1&&w.got.length===n,JSON.stringify(w.got));w.close();
 w=news({hidden:['foxnews.com']});ok('News: a site is known by its name',left(w)==='n2 n3 n4',left(w));ok('and a blocked one is still told, so that it can be found',await till(()=>/Fox News/.test(seen(w))),seen(w));w.close();
 w=news({hidden:['bbc.co.uk']});ok('News: also with co.uk',left(w)==='n1 n2 n4',left(w));w.close();
 w=news({hidden:['news.fox.com','site:the daily comet']});ok('News: a part of a site is not the site, and a name is the whole name',left(w)==='n1 n3 n4',left(w));w.close();
 w=mine({});await till(()=>titles(w)==='1 2 3');ok('My feed: every story is there',titles(w)==='1 2 3',titles(w));ok('My feed tells names and addresses, and YouTube as YouTube',await till(()=>seen(w)==='Alpha|alpha.example, Comet Channel|youtube.com, Star News|stars.example'),seen(w));w.close();
 w=mine({hidden:['stars.example','site:Star News']});await till(()=>titles(w)==='2 3');ok('My feed: blocked',titles(w)==='2 3',titles(w));ok('and still told',await till(()=>/Star News\|stars\.example/.test(seen(w))),seen(w));w.close();
 w=mine({hidden:['https://m.stars.example/some/page?x=1']});await till(()=>titles(w)==='2 3');ok('an address with everything around it',titles(w)==='2 3',titles(w));w.close();
 w=mine({hidden:['alphaexample.com','youtube.example']});await sleep(200);ok('where there is an address, the name does not count',titles(w)==='1 2 3',titles(w));w.close();
 w=page('https://my-feed.invalid/later','',['feed_shared.js','feed_search.js','read_later.js','feed_tools.js'],{});await sleep(1000);ok('Read later tells nothing',!w.got.some(g=>g[0]==='seen'));w.close();
 // Return to top
 w=mine({});const p=w.document.scrollingElement||w.document.documentElement,ways=[];p.scrollTo=o=>{ways.push([p.scrollTop,o.top,o.behavior]);p.scrollTop=0};
 p.scrollTop=9000;w.__feedGoTop(true);ok('a long way is cut short, the rest is smooth',JSON.stringify(ways)==='[[1600,0,"smooth"]]'&&p.scrollTop===0,JSON.stringify(ways));
 p.scrollTop=9000;w.__feedGoTop(false);ok('without animations: at once',ways.length===1&&p.scrollTop===0);w.__feedGoTop(true);ok('at the top there is nothing to do',ways.length===1);w.close();
 w=page('https://news.google.com/home',`<div id=box>${NEWS}</div>`,['feed_shared.js','news_enhance.js','feed_tools.js'],{});const box=w.document.getElementById('box');Object.defineProperty(box,'clientHeight',{value:800});Object.defineProperty(box,'scrollHeight',{value:9000});box.scrollTop=5000;box.dispatchEvent(new w.Event('scroll'));
 ok('a page in a box of its own tells the app where it is',JSON.stringify(w.got.filter(g=>g[0]==='box'))==='[["box",5000]]',JSON.stringify(w.got));w.__feedGoTop(false);ok('and goes to its top',box.scrollTop===0);w.close();
 console.log(bad?bad+' FAILED':'all ok');process.exit(bad?1:0)})();
