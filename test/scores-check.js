// Soccer scores on My feed: picking leagues, results first, what is next, and what a screen reader hears.
const fs=require('fs');const cut=(f,at)=>fs.readFileSync(__dirname+'/'+f,'utf8').split(at)[0];
const M=new Function('require','__dirname','process','module',cut('my-feed-check.js','\nmodule.exports=')+'\nreturn {open,show,press,site,story};')(require,__dirname,process,{});
let bad=0;const ok=(n,c,x='')=>{if(!c)bad++;console.log((c?'ok   ':'FAIL ')+n,c?'':x)};
const H=36e5,now=Date.now(),all=[['pl','Premier League'],['ucl','Champions League'],['bl1','Bundesliga'],['bl2','2. Bundesliga'],['bl3','3. Liga'],['dfb','DFB Cup'],['ere','Eredivisie']].map(([k,n])=>({k,n}));
const m=(a,b,d,f,x,y)=>({a,b,d:now+d*H,f,r:'Matchday 18',...(x===undefined?{}:{x,y})});
const W=(leagues,o={})=>({sites:[M.site(0)],stories:[M.story(1)],widgets:{order:['scores'],folded:[],town:'',scores:{at:now,failed:false,all,chosen:leagues.map(l=>l.k),leagues,...o}}});
const box=w=>[...w.document.querySelectorAll('#mine-top .box')].find(b=>/Soccer scores/.test(b.textContent)),rows=w=>[...box(w).querySelectorAll('.wrow')],tap=(w,t)=>[...box(w).querySelectorAll('button')].find(b=>b.textContent===t).click();
const looks=JSON.parse(fs.readFileSync(__dirname+'/all-looks.json','utf8'));
(async()=>{
 let w=M.open(W([]));ok('asks for a league first',/Which leagues/.test(box(w).textContent)&&!rows(w).length);w.asked=[];tap(w,'Premier League');ok('the app hears of it',JSON.stringify(w.asked)==='[["league","pl"]]',JSON.stringify(w.asked));ok('still picking, and it shows as picked',[...box(w).querySelectorAll('[aria-pressed="true"]')].map(b=>b.textContent)+''==='Premier League');tap(w,'Done');ok('then it waits',/Loading/.test(box(w).textContent));w.close();
 const pl={k:'pl',n:'Premier League',done:[m('Leeds','Fulham',-1,false,1,1),m('<img src=x onerror=boom()>','Chelsea',-5,true,3,1),m('A','B',-6,true,0,0),m('C','D',-7,true,0,2),m('E','F',-8,true)],next:[m('Everton','Spurs',20,false),m('G','H',44,false)]};
 w=M.open(W([pl]));ok('three results and the next match',rows(w).length===4&&/Coming up/.test(box(w).textContent),rows(w).length+'');ok('which round',/Premier League · Matchday 18/.test(box(w).textContent));ok('a name is only text',!w.document.querySelector('#mine-top img')&&/<img/.test(rows(w)[1].textContent));
 ok('said in full',/3, Chelsea 1/.test(rows(w)[1].getAttribute('aria-label')),rows(w)[1].getAttribute('aria-label'));ok('playing, over, and not begun',/Playing/.test(rows(w)[0].textContent)&&/Full time/.test(rows(w)[1].textContent)&&!/Full time|Playing/.test(rows(w)[3].textContent));ok('the winner stands out',rows(w)[1].querySelectorAll('.row')[0].style.fontWeight==='600'&&rows(w)[1].querySelectorAll('.row')[1].style.fontWeight!=='600');
 tap(w,'Show all 7');ok('all of them',rows(w).length===7);ok('over, but nobody wrote it down yet',!/\d/.test([...rows(w)[4].querySelectorAll('.row')].map(x=>x.textContent).join('')));tap(w,'Show fewer');ok('and back',rows(w).length===4);ok('says where it is from',/OpenLigaDB/.test(box(w).textContent)&&!!box(w).querySelector('a[href="https://www.openligadb.de/"]')&&/a few hours/.test(box(w).textContent));
 tap(w,'Change leagues');ok('leagues can change',/Which leagues/.test(box(w).textContent));w.close();
 w=M.open(W([{...pl,done:[],next:[]},{k:'ucl',n:'Champions League',waits:true}],{failed:true}));ok('a quiet league and one without an answer',/No matches in these weeks/.test(box(w).textContent)&&/Couldn’t get the scores/.test(box(w).textContent));w.close();
 w=M.open(W(all.slice(0,5).map(l=>({...l,waits:true}))));tap(w,'Change leagues');w.asked=[];tap(w,'DFB Cup');ok('five at most',/the most there can be/.test(box(w).textContent)&&!w.asked.length);w.close();
 let n=0;for(const k of Object.keys(looks).filter((_,i)=>i%5===0)){w=M.open(W([pl]),{},looks[k]);if(rows(w).length===4)n++;else ok('style '+k,false);w.close()}ok('in '+n+' styles',n>50);
 console.log(bad?bad+' FAILED':'all passed');process.exit()})();
