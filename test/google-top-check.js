// Google's banner and search box above the stories follow Corners, in every look, and nothing else there changes.
const fs=require('fs'),L=require('./lay.js');const A=process.argv[2]||__dirname+'/../app/src/main/assets/',rd=f=>fs.readFileSync(A+f,'utf8'),ALL=JSON.parse(fs.readFileSync(__dirname+'/all-looks.json'));
let bad=0;const ok=(n,c,x='')=>{if(!c)bad++;console.log((c?'ok   ':'FAIL ')+n,c?'':x)};
const {JSDOM}=require('jsdom');
const open=(l,o={},inner)=>{const dark=l.dark,card=dark?'#303134':'#f1f3f4';
 const top=inner||`<div id="banner" style="background-color:${card}"><div id="fill" style="background-color:${card}"><div id="logo">Google</div></div><form id="search" style="background-color:${dark?'#3c4043':'#e8eaed'};border-radius:26px"><input id="q"></form></div>`;
 const w=new JSDOM(`<body style="background-color:${dark?'#202124':'#ffffff'}"><main>${top}<div id="feed">${[0,1,2,3].map(i=>`<div data-tweed-card class="card" id="c${i}"><img class="big">story ${i}</div>`).join('')}</div></main></body>`,{runScripts:'outside-only',pretendToBeVisual:true}).window;
 w.L=[];w.console.log=m=>w.L.push(m);w.scrollTo=()=>{};Object.defineProperty(w.document.documentElement,'clientWidth',{value:400});
 const P={banner:[0,0,400,160],fill:[0,0,400,160],logo:[20,160,80,40],search:[90,16,368,48],q:[90,60,280,48],flat:[0,0,400,160],doodle:[10,20,360,120],small:[10,0,100,40],low:[150,0,400,40]};
 w.Element.prototype.getBoundingClientRect=function(){const R=(t,h,wd=400,x=0)=>({top:t,bottom:t+h,height:h,width:wd,left:x,right:x+wd});const m=/^c(\d)$/.exec(this.id);if(m)return R(200+300*m[1],280);if(this.className==='big')return R(200+300*this.parentElement.id[1],180,380,10);const p=P[this.id];if(p)return R(p[0],p[3],p[2],p[1]);if(this.id==='feed')return R(200,1200);if(/^(STYLE|SCRIPT)$/.test(this.tagName))return R(0,0,0);return R(0,1500)};
 w.P=P;w.eval(`window.__feedBlack=${dark};window.__feedLook=${JSON.stringify(l)};\n`+rd('black_theme.js'));w.eval(`window.__glassDesiredTheme='${dark?'dark':'light'}';window.__feedOptions=${JSON.stringify({top:true,...o})};\n`+rd('feed_shared.js')+rd('glass_theme.js'));return w};
const $=(w,i)=>w.document.getElementById(i),rad=(w,i)=>w.getComputedStyle($(w,i)).borderRadius,USUAL={cards:16,outlined:16,bubbles:28,glass:22};
const off=[];let n=0;const shapes=new Set();
for(const [k,l0] of Object.entries(ALL))for(const c of [-1,0,8,24]){const l={...l0,corners:c},w=open(l),plain=l.card.toLowerCase()===l.page.toLowerCase(),want=(c<0?USUAL[l.shape]||16:c)+'px',g=(i,x)=>{const v=rad(w,i).replace(/^0$/,'0px');if(v!==x)off.push(`${k} corners ${c}: ${i} ${v}, not ${x}`)};n++;shapes.add(l.shape||'plain');
 // The high contrast looks paint it in the page's own color, so there is no box to round
 if(plain){if($(w,'banner').hasAttribute('data-feed-top'))off.push(k+' marked');w.close();continue}
 g('banner',want);g('fill',want);g('search',c<0?'26px':want);if($(w,'logo').hasAttribute('data-feed-top'))off.push(k+' the logo');const top=w.L.find(x=>/top:/.test(x));if(top)off.push(k+' '+top);
 const m=w.getComputedStyle($(w,'banner')).marginLeft,ins=!!USUAL[l.shape]||c!==0;if((m==='8px')!==ins)off.push(`${k} corners ${c}: margin ${m}`);w.close();}
ok(`the banner and the search box have the stories' corners, in ${n} mixes (${[...shapes].join(', ')})`,!off.length,off.length+' of them: '+off.slice(0,4).join(' / '));
let w=open({...ALL['amoled-0'],corners:24},{},'<div id="flat"><div id="logo">Google</div></div><div id="small" style="background-color:#303134">x</div>');ok('a top without a color of its own, and something small, stay as they are',!w.document.querySelector('[data-feed-top]')&&!w.document.getElementById('feed-top-style'));w.close();
w=open({...ALL['amoled-0'],corners:24},{},'<img id="doodle">');ok('a wide picture is rounded too',rad(w,'doodle')==='24px'&&$(w,'doodle').getAttribute('data-feed-top')==='banner');w.close();
w=open({...ALL['amoled-0'],corners:24},{top:false});ok('with the top hidden nothing is marked',!w.document.querySelector('[data-feed-top]'));w.close();
w=open({...ALL['amoled-0'],corners:24});ok('stories are no part of it',!w.document.querySelector('#feed [data-feed-top]'));w.__glassApplyCleanup();w.__glassApplyCleanup();ok('a second look changes nothing',$(w,'banner').getAttribute('data-feed-top')==='edge'&&w.document.querySelectorAll('#feed-top-style').length===1);
// Right on top of the first story, without any space
w.P.banner=[0,0,400,200];w.P.fill=[0,0,400,200];w.__glassApplyCleanup();ok('a banner that touches the first story counts too',$(w,'banner').getAttribute('data-feed-top')==='edge'&&$(w,'fill').getAttribute('data-feed-top')==='same');
// The search box grows to the whole screen while someone types
w.P.banner=[0,0,400,800];w.P.fill=[0,0,400,800];w.P.search=[0,0,400,800];w.__glassApplyCleanup();ok('once the search opens over the page, it has its own shape again',!$(w,'banner').hasAttribute('data-feed-top')&&!$(w,'search').hasAttribute('data-feed-top'),$(w,'banner').outerHTML.slice(0,200));w.close();
console.log(bad?bad+' FAILED':'all passed');process.exit(bad?1:0);
