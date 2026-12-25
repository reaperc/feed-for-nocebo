const fs=require('fs'),L=require('./lay.js');const A=process.argv[2]||__dirname+'/../app/src/main/assets/';const shared=fs.readFileSync(A+'feed_shared.js','utf8'),glass=shared+'\n'+fs.readFileSync(A+'glass_theme.js','utf8'),tools=shared+'\n'+fs.readFileSync(A+'feed_tools.js','utf8'),black=fs.readFileSync(A+'black_theme.js','utf8');
let bad=0;const ok=(n,c,x='')=>{if(!c)bad++;console.log((c?'ok   ':'FAIL ')+n,c?'':x)};
const css='.col{position:relative;max-width:374px;margin-left:auto;margin-right:auto}.cap{padding-left:13px;padding-right:13px}.over{position:absolute;top:0;width:374px}.dots{position:absolute;width:24px;height:24px}.card{position:relative;overflow:hidden}.row{display:flex}.thumb{width:84px}.thumb img{width:84px;height:84px}.src{height:30px}.pad{height:18px}.age{height:28px}.logo{width:14px;height:14px}';
const big=(id,title,src,url,extra='')=>{const lines=Math.ceil(title.length*10/348),H=210+18+26*lines+30+18;return `<div class=card id=${id}><div class=col><a href="${url}"><div class=pic><img></div><div class=cap><div class=pad></div><div role=heading data-chars=${title.length}>${title}</div><div class=src><img class=logo><span>${src}</span><span>· 9h</span>${extra}</div><div class=pad></div></div></a></div><div class=over style="left:66px"><div class=dots style="left:340px;top:${H-42}px"><svg></svg></div></div></div>`};
const small=(id,title,src,url)=>{const lines=Math.ceil(title.length*10/264),H=44+Math.max(84,26*lines)+28+18;return `<div class=card id=${id}><div class=col><a href="${url}"><div class=cap><div class=src><span>${src}</span></div><div class=pad style="height:14px"></div><div class=row><div role=heading data-chars=${title.length}>${title}</div><div class=thumb><img></div></div><div class=age><span>3h</span></div><div class=pad></div></div></a></div><div class=over style="left:66px"><div class=dots style="left:340px;top:${H-42}px"></div></div></div>`};
const feed=()=>`<header style="height:48px"></header><main><form style="height:50px;margin-bottom:10px"></form><div id=feed>`+
 big('sam','Telescope takes sharp new pictures of a faraway Galaxy at night','Star News','https://www.google.com/url?q=https://www.stars.example/a')+
 big('muo','Five small habits that keep a busy kitchen tidy through the whole long winter','Tidy Desk','https://www.tidydesk.example/x')+
 small('ever','Pocket Console Review: A New Kind of Handheld for Dedicated Retro Gaming','Pixel Site','https://pixel.example/articles/console')+
 big('ad1','Great shoes for winter','Shoe Shop','https://shoes.example/x','<span>Sponsored</span>')+
 big('ad2','冬のセール','くつ店','https://kutsu.example/x','<span>広告</span>')+
 big('ad3','Buy now','Shop','https://www.googleadservices.com/pagead/aclk?x=1')+
 big('real1','Sponsored posts are taking over your feed, and Ads are next','The Verge','https://www.theverge.com/y')+
 big('real2','Education spending rises in Japan','NHK','https://www3.nhk.or.jp/z')+
 `</div></main>`;
const start=(o={},W=505)=>{const w=L.page(css,feed(),W);const calls=w.calls=[];w.GlassBridge={share:(...a)=>calls.push(['share',...a]),setHidden:(...a)=>calls.push(['setHidden',...a])};w.go=(o)=>{w.eval(`window.__feedBlack=true;\n`+black);w.eval(`window.__glassDesiredTheme='dark';window.__feedOptions=${JSON.stringify(o)};\n${glass}\n${tools}`)};w.go(o);return w};
const vis=w=>[...w.document.querySelectorAll('.card')].filter(c=>w.getComputedStyle(c).display!=='none').map(c=>c.id).join(' ');
const dots=(w,id)=>{const c=L.box(w,'#'+id),d=L.box(w,`#${id} .dots`);return [c[2]-d[2],c[3]-d[3]]};
const cl=(w,id,k)=>w.document.querySelector(`#${id} .feed-${k}`);
(async()=>{
 let w=start();
 ok('labelled ads go, headlines about ads stay',vis(w)==='sam muo ever real1 real2',vis(w));
 for(const id of ['sam','muo','ever']){const d=dots(w,id);ok(`${id}: menu back in the corner`,d[0]>=8&&d[0]<=14&&Math.abs(d[1]-18)<=2,JSON.stringify(d))}
 ok('big picture fills the screen, same shape',JSON.stringify(L.box(w,'#sam .pic img').filter((_,i)=>i%2===0))==='[0,505]'&&Math.abs((b=>b[3]-b[1])(L.box(w,'#sam .pic img'))-284)<=1);
 ok('small-picture story fills the screen',L.box(w,'#ever .col')[0]===0&&L.box(w,'#ever .col')[2]===505,L.box(w,'#ever .col'));ok('its picture sits at the right edge',505-L.box(w,'#ever .thumb img')[2]===13,L.box(w,'#ever .thumb img'));
 const s=L.box(w,cl(w,'ever','share')),h=L.box(w,cl(w,'ever','hide')),m=L.box(w,'#ever .dots');ok('buttons sit left of the menu, apart',s[2]<=m[0]&&h[2]<=s[0]&&s[2]-s[0]===40,JSON.stringify([h,s,m]));
 const before=w.document.body.innerHTML;w.go({});ok('running again changes nothing',before===w.document.body.innerHTML);
 cl(w,'sam','share').click();ok('share gives title and real link',JSON.stringify(w.calls[0])==='["share","Telescope takes sharp new pictures of a faraway Galaxy at night","https://www.stars.example/a"]',JSON.stringify(w.calls));
 let opened=0;w.document.querySelector('#ever a').addEventListener('click',()=>opened++);cl(w,'ever','hide').click();ok('hide this site',vis(w)==='sam muo real1 real2'&&JSON.stringify(w.calls.slice(1))==='[["setHidden","pixel.example",true],["setHidden","site:Pixel Site",true]]'&&!opened,vis(w)+JSON.stringify(w.calls));
 ok('undo bar names the site',/Pixel Site/.test(w.document.querySelector('#feed-undo').textContent));w.document.querySelector('#feed-undo button').click();ok('undo brings it back',vis(w)==='sam muo ever real1 real2'&&w.calls.slice(-1)[0][2]===false);
 ok('counts for diagnostics',w.logs.some(l=>/stories=8 shared=5 hidden=0 ads=3/.test(l)),w.logs.filter(l=>/stories/.test(l)));w.close();
 w=start({hideAds:false});ok('ads can be shown',vis(w).includes('ad1 ad2 ad3'));w.close();
 w=start({small:false});await new Promise(r=>setTimeout(r,300));ok('small-picture stories can be hidden',vis(w)==='sam muo real1 real2',vis(w));w.go({small:false});ok('and stay hidden',vis(w)==='sam muo real1 real2');w.go({small:true});ok('and come back',vis(w).includes('ever'));w.close();
 w=start({hidden:['cat','theverge.com','テレビ','galaxy']});ok('words are whole words, sites match',vis(w)==='muo ever real2',vis(w));w.close();
 w=start({hidden:['pixel.example']});ok('site by address',!vis(w).includes('ever'));w.close();w=start({hidden:['nhk.or.jp']});ok('site covers its subdomains',!vis(w).includes('real2'));w.close();
 w=start({hidden:['site:tidy desk']});ok('site by name',!vis(w).includes('muo'));w.close();
 w=start({share:false,hideButton:false});ok('buttons can be off',!w.document.querySelector('.feed-share,.feed-hide'));w.close();
 w=start({pictures:false});w.go({pictures:false});const p=w.document.querySelector('#sam .pic');ok('pictures can be hidden, logo stays, menu follows',w.getComputedStyle(p).display==='none'&&w.getComputedStyle(w.document.querySelector('#sam .logo')).display!=='none'&&Math.abs(dots(w,'sam')[1]-18)<=2,JSON.stringify(dots(w,'sam')));w.close();
 w=start({fullWidth:false});ok('full width can be off, menu untouched',L.box(w,'#sam .pic img')[0]===66&&!w.document.querySelector('#sam .dots').style.transform);w.close();
 w=start({top:false});if(process.env.D)console.log(L.box(w,'form'),L.box(w,'#sam'),w.logs,w.document.querySelector('main').outerHTML.slice(0,300));ok('stories only',w.getComputedStyle(w.document.querySelector('form')).display==='none'&&vis(w).startsWith('sam'));w.close();
 w=start({},360);ok('narrow phone is left alone',L.box(w,'#sam .pic img')[2]===360&&vis(w)==='sam muo ever real1 real2');w.close();
 // Google News, shaped like the real page read on December 25
 const item=(id,src,t)=>`<div class=st id=${id}><a href="./read/${id}"></a><div class=hd><span>${src}</span><div><button aria-label="More options - ${t}" style="width:24px;height:24px;display:block"></button><div role=tooltip>More options</div></div></div><a href="./read/${id}" aria-label="${t} - ${src} - 1 hour ago">${t}</a><div><time>1 hour ago</time></div></div>`;
 const news=(o)=>{const w=L.page('.hd{display:flex}.st{height:90px}',`<main><div class=grp id=g1><h4><a href="./stories/1">Heavy rain threatens Northeast</a></h4>${item('n1','CNN','Winter storm wallops the Northeast')}${item('n2','NBC New York','Flash flood warnings extended')}<a href="./stories/1">See more</a></div><div class=grp id=g2><h4><a href="./stories/2">Cuba talks</a></h4>${item('n3','The Hill','Panetta quotes CNN on Cuba')}</div></main>`,505,'https://news.google.com/home');w.GlassBridge={calls:[],share(...a){this.calls.push(a)},setHidden(...a){this.calls.push(a)}};w.go=o=>w.eval(`window.__feedOptions=${JSON.stringify(o)};\n${tools}`);w.go(o);return w};
 const nv=w=>['g1','n1','n2','g2','n3'].filter(i=>w.getComputedStyle(w.document.getElementById(i)).display!=='none').join(' ');
 w=news({});ok('News: nothing hidden, a button on each',nv(w)==='g1 n1 n2 g2 n3'&&w.document.querySelectorAll('.feed-share').length===3,nv(w));w.document.querySelector('#n1 .feed-share').click();ok('News: share',JSON.stringify(w.GlassBridge.calls[0])==='["Winter storm wallops the Northeast","https://news.google.com/read/n1"]',JSON.stringify(w.GlassBridge.calls));
 w.document.querySelector('#n1 .feed-hide').click();ok('News: hiding CNN keeps a story that only mentions CNN',nv(w)==='g1 n2 g2 n3',nv(w));w.close();
 w=news({hidden:['cuba']});ok('News: a whole group goes when its heading matches',nv(w).startsWith('g1 n1 n2')&&!nv(w).includes('g2'),nv(w));w.close();
 w=news({hidden:['flood','storm']});ok('News: a group with nothing left goes too',!nv(w).split(' ').includes('g1')&&nv(w).includes('g2'),nv(w));w.close();
 console.log(bad?bad+' FAILED':'all passed');process.exit()})();
