// One card for the same story from several sites, and what stands on top in the morning and at night.
const M=require('./my-feed-check.js'),{open,show,story,site,sky,press,sleep}=M;
let bad=0;const ok=(n,c,x='')=>{if(!c)bad++;console.log((c?'ok   ':'FAIL ')+n,c?'':x)};
const cards=w=>[...w.document.querySelectorAll('.card')].filter(c=>c.style.display!=='none'),text=w=>w.document.body.textContent,same=c=>c.querySelector('.same'),line=c=>same(c)&&same(c).querySelector('button'),rows=c=>[...c.querySelectorAll('.same a')];
const S=[0,1,2,3].map(n=>site(n)),st=(i,k,n,o={})=>story(i,{u:`https://s${n}.example/${i}`,s:'Site '+n,id:'i'+n,t:'Headline number '+i+' about something',...(k===undefined?{}:{k}),...o});
const all=[st(1,0,1),st(2,undefined,2),st(3,0,2),st(4,1,3),st(5,0,3),st(6,1,1),st(7,undefined,0)];
(async()=>{
 const O={share:true,hideButton:true,save:true,hidden:[],later:[],goneKeys:[],seenKeys:[],seen:'dim',undoLabel:'Undo',storySwipe:'both'};
 let w=open({sites:S,stories:all},O);w.got=[];for(const n of ['opened','read','counted','hideStory','saveLater'])w.GlassBridge[n]=(...a)=>w.got.push([n,...a]);w.__feedToolsRun();
 ok('four cards for seven stories',cards(w).length===4,cards(w).length);
 ok('says where else',line(cards(w)[0]).textContent==='Also on Site 2 and Site 3'&&line(cards(w)[2]).textContent==='Also on Site 1',line(cards(w)[0]).textContent);
 ok('a single story has no line',!same(cards(w)[1])&&!same(cards(w)[3]));ok('closed at first',rows(cards(w)[0]).length===0&&line(cards(w)[0]).getAttribute('aria-expanded')==='false');
 line(cards(w)[0]).click();ok('opens with the others',rows(cards(w)[0]).map(a=>a.href).join()==='https://s2.example/3,https://s3.example/5'&&/Headline number 3.*Site 2 · 3h ago/.test(rows(cards(w)[0])[0].textContent),same(cards(w)[0]).textContent);
 await sleep(300);const b=cards(w)[0].querySelectorAll('.feed-tool');ok('still one story for the buttons',b.length===3&&cards(w)[0].querySelectorAll('.feed-save').length===1);
 const a=rows(cards(w)[0])[1];a.addEventListener('click',e=>e.preventDefault());a.click();ok('a tap inside counts for that one',w.got.some(g=>g[0]==='counted'&&g[2]==='Site 3')&&w.got.filter(g=>g[0]==='opened').length===1,JSON.stringify(w.got));
 await sleep(700);ok('only that one is dimmed',a.hasAttribute('data-feed-read')&&!cards(w)[0].hasAttribute('data-feed-read')&&!rows(cards(w)[0])[0].hasAttribute('data-feed-read'));
 line(cards(w)[0]).click();ok('closes',rows(cards(w)[0]).length===0);line(cards(w)[0]).click();ok('still dimmed the next time',rows(cards(w)[0])[1].hasAttribute('data-feed-read'));
 // Hiding the site of the card
 cards(w)[0].querySelector('.feed-hide').click();await sleep(400);
 ok('the others stay when a site is hidden',cards(w).length===4&&cards(w)[0].__link==='https://s2.example/3'&&line(cards(w)[0]).textContent==='Also on Site 3',cards(w).map(c=>c.__link).join());
 ok('and leaves the other cards it is in',cards(w).some(c=>c.__link==='https://s3.example/4'&&!same(c)));
 press(w,'Undo');await sleep(400);ok('undo brings it back as it was',cards(w).length===4&&cards(w)[0].__link==='https://s1.example/1'&&line(cards(w)[0]).textContent==='Also on Site 2 and Site 3'&&line(cards(w)[2]).textContent==='Also on Site 1',cards(w).map(c=>c.textContent).join('|'));
 ok('ask again gives the same',(show(w,{sites:S,stories:all}),cards(w).length===4));w.close();
 // Swiping it away takes the whole card
 w=open({sites:S,stories:all},O);w.gone=[];w.GlassBridge.hideStory=(n,on)=>w.gone.push([n,on]);w.GlassBridge.swiped=()=>{};w.GlassBridge.tick=()=>{};w.__feedToolsRun();const r=cards(w)[0].getBoundingClientRect();
 w.__feedSwipe.start(60,r.top+60);for(let d=0;d<=300;d+=20)w.__feedSwipe.move(d);w.__feedSwipe.end(true);await sleep(900);
 ok('a swipe hides all of it',cards(w).length===3&&w.gone.length===3&&w.gone.every(g=>g[1]),cards(w).length+' '+JSON.stringify(w.gone));press(w,'Undo');await sleep(400);ok('and undo brings all back',cards(w).length===4&&line(cards(w)[0]).textContent==='Also on Site 2 and Site 3'&&w.gone.filter(g=>!g[1]).length===3);w.close();
 // Hidden from the start
 w=open({sites:S,stories:all},{...O,hidden:['site:Site 1']});await sleep(300);ok('a hidden site never hides the others',cards(w).map(c=>c.__link).join()==='https://s2.example/2,https://s2.example/3,https://s3.example/4,https://s0.example/7',cards(w).map(c=>c.__link).join());w.close();
 w=open({sites:S,stories:[st(1,0,1),st(3,0,2,{t:'Secret word here'}),st(5,0,3)]},{...O,hidden:['secret']});await sleep(300);ok('a hidden word only hides its own',cards(w).length===1&&line(cards(w)[0]).textContent==='Also on Site 3',cards(w).map(c=>c.textContent).join('|'));w.close();
 // Views
 w=open({sites:S.map((s,i)=>({...s,group:i===3?'Tech':''})),stories:all},O);press(w,'Tech');ok('a group shows its own story first',cards(w).map(c=>c.__link).join()==='https://s3.example/4,https://s3.example/5'&&!cards(w).some(same));press(w,'All');ok('and all of them again',cards(w).length===4);
 press(w,'My sites (4)');[...w.document.querySelectorAll('.site button')].find(b=>/Site 1/.test(b.textContent)).click();ok('one site alone keeps every story',cards(w).length===2&&!cards(w).some(same),cards(w).length);w.close();
 // Many, a click-trap in a name, a picture with words over it
 w=open({sites:S,stories:[0,1,2,3,4].map(n=>st(n+1,0,n,{s:n===1?'<b>x</b>':'Site '+n,i:'https://p.example/a.jpg'}))},O,{dark:true,shape:'big',page:'#000000',card:'#141414',line:'#2c2d30',ink:'#e8eaed',soft:'#9aa0a6',accent:'#8ab4f8',onAccent:'#000000',extra:[],corners:-1});
 ok('names one and counts the rest',line(cards(w)[0]).textContent==='Also on <b>x</b> and 3 more sites'&&!same(cards(w)[0]).querySelector('b'));ok('words over the picture stay in their box',cards(w)[0].classList.contains('poster')&&cards(w)[0].querySelector('.face h3')&&!cards(w)[0].querySelector('.face .same'));w.close();
 // The morning and the night
 w=open({sites:S,stories:all,weather:sky(),lead:'news',mode:'Morning'},O);ok('says why the order is another',/Morning: news and weather first/.test(text(w)));ok('the next hours stand open, not the week',w.document.querySelectorAll('.hours').length===1&&w.document.querySelectorAll('.day').length===0);
 w.document.querySelector('[aria-expanded]').click();ok('a tap opens the week',w.document.querySelectorAll('.day').length>=6);press(w,'Change');ok('Change leads to the settings',JSON.stringify(w.asked.pop())==='["modes",""]');
 show(w,{sites:S,stories:all,weather:sky(),lead:'',mode:''});ok('and it is gone after',w.document.getElementById('mine-lead').style.display==='none');w.close();
 w=open({sites:S,stories:all,lead:'fun',mode:'Night'},O);ok('at night too',/Night: comics and videos first/.test(text(w)));w.close();
 w=open({sites:[],stories:[],lead:'fun',mode:'Night'},O);ok('nothing to say on an empty page',!/Night:/.test(w.document.getElementById('mine-lead').textContent)||w.document.getElementById('mine-lead').style.display==='none');w.close();
 console.log(bad?bad+' FAILED':'all passed');process.exit(bad?1:0)})();
