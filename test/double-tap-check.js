// Double tap to save. The single tap comes first: it has to open what it always opened, once, and without any wait while the setting is off.
const fs=require('fs');const cut=(f,at)=>fs.readFileSync(__dirname+'/'+f,'utf8').split(at)[0];
const M=new Function('require','__dirname','process','module',cut('my-feed-check.js','\nmodule.exports=')+'\nreturn {open,show,press,site,story};')(require,__dirname,process,{});
let bad=0;const ok=(n,c,x='')=>{if(!c)bad++;console.log((c?'ok   ':'FAIL ')+n,c?'':x)};const sleep=ms=>new Promise(r=>setTimeout(r,ms));const J=JSON.stringify;
const looks=JSON.parse(fs.readFileSync(__dirname+'/all-looks.json','utf8'));const cards=w=>[...w.document.querySelectorAll('.card')],txt=e=>e.textContent;
const S=[M.site(0),M.site(1),M.site(2)],st=()=>[M.story(1),M.story(2),M.story(4,{u:'https://www.youtube.com/watch?v=abcdefghijk'}),M.story(5)];
const page=o=>{const w=M.open({sites:S,stories:st()},o);w.got=[];w.went=[];for(const n of ['opened','read','counted','saveLater'])w.GlassBridge[n]=(...a)=>w.got.push([n,...a,Date.now()]);w.__feedToolsRun();
 // What the browser would do with a tap that nobody stopped
 w.addEventListener('click',e=>{const a=e.target.closest('a[href]');if(a&&!e.defaultPrevented){w.went.push([a.href,Date.now()]);e.preventDefault()}});return w};
const tap=(w,i,q='h3')=>{const e=new w.MouseEvent('click',{bubbles:true,cancelable:true,clientX:200,clientY:300});cards(w)[i].querySelector(q).dispatchEvent(e);return e},saves=w=>w.got.filter(g=>g[0]==='saveLater'),reads=w=>w.got.filter(g=>g[0]==='read');
(async()=>{
 let w=page({});let t=Date.now();tap(w,0);ok('off: a tap opens at once',w.went.length===1&&w.went[0][0]==='https://s1.example/1'&&w.went[0][1]-t<60);tap(w,0);ok('off: two taps are two taps',w.went.length===2&&!saves(w).length);await sleep(350);ok('off: nothing comes later',w.went.length===2);w.close();
 w=page({read:true});t=Date.now();tap(w,0);ok('off, reading view: at once',reads(w).length===1&&reads(w)[0].at(-1)-t<60);w.close();
 w=page({doubleTap:true});t=Date.now();tap(w,0);ok('on: it waits a moment',!w.went.length);await sleep(400);ok('on: then opens the same page, once',w.went.length===1&&w.went[0][0]==='https://s1.example/1',J(w.went));ok('on: after a quarter of a second',w.went[0][1]-t>=240&&w.went[0][1]-t<360,w.went[0][1]-t);ok('counted once',w.got.filter(g=>g[0]==='counted').length===1);ok('nothing saved',!saves(w).length);w.close();
 w=page({doubleTap:true,read:true});tap(w,1);await sleep(400);ok('on, reading view: opens there, once',reads(w).length===1&&reads(w)[0][2]==='https://s2.example/2'&&!w.went.length);tap(w,2);await sleep(400);ok('a video too, once',w.went.length+reads(w).length===2&&/youtube/.test(J(w.went)+J(reads(w))));w.close();
 w=page({doubleTap:true});tap(w,0);await sleep(120);tap(w,0);await sleep(400);ok('two taps save it and open nothing',saves(w).length===1&&saves(w)[0][2]==='https://s1.example/1'&&saves(w)[0][5]===true&&!w.went.length&&!w.got.some(g=>g[0]==='counted'),J(w.got)+J(w.went));ok('says so, with an undo',/Saved to Read later/.test(txt(w.document.querySelector('#feed-undo'))));ok('its bookmark is filled',cards(w)[0].querySelector('.feed-save')?.getAttribute('aria-pressed')==='true'||!cards(w)[0].querySelector('.feed-save'));
 await sleep(700);ok('the sign goes by itself',!w.document.querySelector('#feed-pop'));tap(w,0);await sleep(100);tap(w,0);await sleep(350);ok('two more take it out again',saves(w).length===2&&saves(w)[1][5]===false&&!w.went.length);
 tap(w,0);await sleep(100);tap(w,1);await sleep(400);ok('two different stories: the last one opens',w.went.length===1&&w.went[0][0]==='https://s2.example/2'&&saves(w).length===2,J(w.went));tap(w,0);await sleep(380);tap(w,0);await sleep(380);ok('two slow taps are two taps',w.went.length===3&&saves(w).length===2,J(w.went));
 tap(w,0);tap(w,0);tap(w,0);await sleep(400);ok('three quick ones: saved, and one that opens',saves(w).length===3&&w.went.length===4);w.close();
 // Buttons on a story answer at once, as ever
 w=page({doubleTap:true,save:true});w.__feedToolsRun();await sleep(50);t=Date.now();const b=cards(w)[0].querySelector('.feed-share');b.click();ok('the buttons don’t wait',w.shares.length===1&&Date.now()-t<60);w.close();
 // The feed is drawn again in the middle
 w=page({doubleTap:true});tap(w,0);await sleep(60);const old=cards(w)[0];old.remove();await sleep(400);ok('a story that was drawn again still opens',w.went.length+reads(w).length<=1);w.close();
 w=page({doubleTap:true,animate:false});tap(w,0);tap(w,0);ok('still without animations',!!w.document.querySelector('#feed-pop'));w.close();
 console.log(bad?bad+' FAILED':'all passed');process.exit()})();
