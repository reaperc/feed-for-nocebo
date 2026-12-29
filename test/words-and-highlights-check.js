// Holding a word, picking more, and the marked lines, on the page that the app builds (REAL_BODY in FeedTest.java).
const fs=require('fs'),{JSDOM}=require('jsdom');const A=process.argv[2]||__dirname+'/../app/src/main/assets/',rd=f=>fs.readFileSync(A+f,'utf8'),SCRIPT=rd('article_words.js')+'\n;'+rd('marks.js');
const T=fs.readFileSync(__dirname+'/FeedTest.java','utf8');const BODY=JSON.parse(/REAL_BODY=("(?:[^"\\]|\\.)*")/.exec(T)[1]);
let bad=0;const ok=(n,c,x='')=>{if(!c)bad++;console.log((c?'ok   ':'FAIL ')+n,c?'':x)};
// Letters are 10 wide and 20 high, 40 to a line, and each block begins 200 below the one before
const page=(body,{fine=true,lang='en',seg=true}={})=>{const w=new JSDOM(`<!doctype html><html lang="${lang}">${body}</html>`,{runScripts:'outside-only',pretendToBeVisual:true}).window,d=w.document;w.scrollY=0;w.innerHeight=900;w.moves=[];
 const all=[...d.querySelectorAll('[data-b]')],nodes=el=>{const o=[],k=d.createTreeWalker(el,4);while(k.nextNode())o.push(k.currentNode);return o};
 const letters=el=>nodes(el).flatMap(n=>[...n.data].map((c,i)=>[n,i]));const box=(i,k)=>{const l=(k%40)*10,t=i*200+Math.floor(k/40)*20-w.scrollY;return{left:l,right:l+10,top:t,bottom:t+20}};
 d.caretRangeFromPoint=(x,y)=>{const i=Math.floor((y+w.scrollY)/200),el=all[i];if(!el)return null;const L=letters(el);let k=Math.floor(((y+w.scrollY)%200)/20)*40+Math.min(40,Math.round(x/10));const end=k>=L.length;k=Math.min(k,L.length-1);if(k<0)return null;const r=d.createRange();r.setStart(L[k][0],L[k][1]+(end?1:0));r.collapse(true);return r};
 w.Range.prototype.getClientRects=function(){const el=(this.startContainer.parentElement).closest('[data-b]'),i=all.indexOf(el),L=letters(el);const a=L.findIndex(([n,o])=>n===this.startContainer&&o===this.startOffset);let z=L.findIndex(([n,o])=>n===this.endContainer&&o===this.endOffset-1);const rows=new Map();for(let k=a;k<=z;k++){const b=box(i,k),r=rows.get(b.top);if(r)r.right=b.right;else rows.set(b.top,b)}return [...rows.values()]};
 w.Range.prototype.getBoundingClientRect=function(){const r=this.getClientRects();return{left:0,right:400,top:r[0].top,bottom:r[r.length-1].bottom,height:r[r.length-1].bottom-r[0].top}};
 Object.defineProperty(d.documentElement,'scrollHeight',{value:all.length*200+700});w.scrollTo=o=>{w.moves.push(o);w.scrollY=o.top};w.scrollBy=o=>{w.moves.push(o);w.scrollY+=o.top};d.elementFromPoint=(x,y)=>{const r=d.caretRangeFromPoint(x,y);return r?r.startContainer.parentElement:null};
 w.eval(fine?'window.CSS={highlights:new Map()};window.Highlight=class{constructor(...r){this.r=r}}':'window.CSS={}');if(!seg)w.eval('delete Intl.Segmenter');w.lit=n=>{const h=w.CSS.highlights&&w.CSS.highlights.get(n);return h?h.r.map(String).join('|'):null};
 w.at=(i,word,nth=0)=>{const t=letters(all[i]).map(([n,o])=>n.data[o]).join('');let k=-1;for(let j=0;j<=nth;j++)k=t.indexOf(word,k+1);if(k<0)throw Error(word+' isn\'t in '+t);k+=Math.floor(word.length/2);const b=box(i,k);return[b.left+4,b.top+10]};w.text=i=>letters(all[i]).map(([n,o])=>n.data[o]).join('');return w};
// The app's two steps: ask, and put the scripts in when the page doesn't know them yet
const app=(w,c)=>{let a=w.eval(`window.__marks ? window.__marks.${c} : 'none'`);if(a==='none')a=w.eval(SCRIPT+'\n;window.__marks.'+c);return a};const hold=(w,p)=>app(w,`hold(${p[0]}, ${p[1]})`),drag=(w,p)=>app(w,`drag(${p[0]}, ${p[1]})`);
(()=>{
 let w=page(BODY),h=hold(w,w.at(1,'harbor'));ok('the held word is found',h&&h.w==='harbor'&&h.q==='harbor'&&h.n===1&&h.start===false&&h.id==='',JSON.stringify(h));ok('and lights up',w.lit('pick')==='harbor',w.lit('pick'));
 h=hold(w,w.at(1,'The'));ok('knows the start of a sentence',h.w==='The'&&h.start===true);
 {const all=w.text(1),miss=[];for(const m of all.matchAll(/[\w']+/g))for(let k=m.index;k<m.index+m[0].length;k++){const p=[(k%40)*10+5,200+Math.floor(k/40)*20+10],g=hold(w,p);if(!g||g.w!==m[0])miss.push([m[0],k,g&&g.w])}ok('every letter of every word gives that word',!miss.length,JSON.stringify(miss.slice(0,5)))}
 h=hold(w,w.at(2,'keeper'));ok('inside a link',h.w==='keeper',JSON.stringify(h));h=hold(w,w.at(2,'It'));ok('after a quotation mark',h.w==='It'&&h.start===true,JSON.stringify(h));ok('beside the text there is no word',hold(w,[395,190])===null&&w.lit('pick')===null);
 hold(w,w.at(1,'tower'));let g=drag(w,w.at(1,'light'));ok('dragging picks more',g.q==='tower at the harbor gets a new light'&&g.n===8,JSON.stringify(g));g=drag(w,w.at(1,'old'));ok('and the other way',g.q==='old tower'&&g.n===2,JSON.stringify(g));g=drag(w,w.at(1,'tower'));ok('back to one word',g.q==='tower'&&g.n===1);
 g=drag(w,w.at(2,'keeper'));ok('over two paragraphs, link and all',g.q===w.text(1).slice(w.text(1).indexOf('tower'))+'\n'+w.text(2).slice(0,w.text(2).indexOf('keeper')+6),JSON.stringify(g));const took=app(w,'take()');ok('kept as two parts with their places',JSON.stringify(took.map(p=>[p.b,p.f]))==='[[1,8],[2,0]]'&&took.map(p=>p.q).join('\n')===g.q,JSON.stringify(took));
 g=drag(w,[20,5000]);ok('a finger off the page changes nothing',g.q===took.map(p=>p.q).join('\n'));app(w,'clear()');ok('cleared',w.lit('pick')===null&&app(w,'take()').length===0);
 for(const seg of [true,false]){w=page(BODY,{seg});hold(w,w.at(2,'lamp'));g=app(w,'sentence()');ok('the whole sentence'+(seg?'':', in an old web view'),g.q==='The old lamp goes to the museum.',JSON.stringify(g))}
 // marks
 w=page(BODY);const M=[{id:'m1',p:[{b:1,f:4,q:'old tower'}]},{id:'m2',p:[{b:2,f:0,q:w.text(2)},{b:3,f:0,q:'What stays'}]},{id:'m3',p:[{b:4,f:999,q:'foggy days'}]},{id:'m4',p:[{b:77,f:0,q:'brighter than before'}]},{id:'m5',p:[{b:1,f:0,q:'not there any more'}]}];
 ok('draws what it finds',app(w,`draw(${JSON.stringify(M)})`)===4);ok('at the right words, also where the article has changed',w.lit('mark')===['old tower',w.text(2),'What stays','foggy days','brighter than before'].join('|'),w.lit('mark'));
 const at=p=>app(w,`at(${p[0]}, ${p[1]})`);ok('a tap finds its mark',at(w.at(1,'tower'))==='m1'&&at(w.at(4,'foggy'))==='m3'&&at(w.at(1,'winter'))===''&&at(w.at(2,'museum'))==='m2');ok('but a link stays a link',at(w.at(2,'keeper'))==='');ok('a held word knows its mark',hold(w,w.at(1,'tower')).id==='m1');
 ok('goes to a mark',app(w,"goTo('m4', 60, false)")===true&&w.moves.length===1&&w.moves[0].behavior==='auto'&&Math.abs(6*200-w.scrollY-(900-60)*.3)<140,JSON.stringify(w.moves));ok('and to none that is gone',app(w,"goTo('m5', 60, false)")===false&&app(w,"goTo('x', 60, false)")===false);
 app(w,'draw([])');ok('no marks left',w.lit('mark')===null);
 // the card covers the lower part
 w=page(BODY);hold(w,w.at(4,'horn'));ok('the page makes room for the card',app(w,'clearOf(400, true)')===true&&w.moves[0].behavior==='smooth'&&w.at(4,'horn')[1]<500,JSON.stringify(w.moves));w=page(BODY);hold(w,w.at(0,'light'));ok('and stays where that isn\'t needed',app(w,'clearOf(300, true)')===false&&!w.moves.length);
 // no highlights in the web view: the whole block is shown
 w=page(BODY,{fine:false});hold(w,w.at(1,'tower'));app(w,`draw(${JSON.stringify(M.slice(0,1))})`);const b1=w.document.querySelector('[data-b="1"]');ok('an old web view marks the paragraph',b1.classList.contains('picked')&&b1.classList.contains('marked'));app(w,'clear()');app(w,'draw([])');ok('and lets go of it',!b1.className.trim());
 // no spaces between words
 w=page('<body><p data-b="0">今日はとても天気がいいです。明日は雨が降るでしょう。</p></body>',{lang:'ja'});h=hold(w,w.at(0,'天気'));ok('a word without spaces around it',h.w==='天気',JSON.stringify(h));g=app(w,'sentence()');ok('and its sentence',g.q==='今日はとても天気がいいです。',JSON.stringify(g));
 w=page('<body><p data-b="0">Sie sagte: „Übergrößenträger“ und l\u2019été d\'Ana.</p></body>',{lang:'de'});ok('letters with marks on them',hold(w,w.at(0,'größen')).w==='Übergrößenträger'&&hold(w,w.at(0,'été')).w==='l\u2019été',JSON.stringify(hold(w,w.at(0,'été'))));
 // both scripts share the words of the page
 w=page(BODY);w.eval(rd('article_words.js')+'\n;'+rd('follow.js'));hold(w,w.at(1,'tower'));ok('beside the voice that lights up its part',!!w.__follow&&!!w.__marks);
 console.log(bad?bad+' FAILED':'all passed');process.exit(bad?1:0)})();
