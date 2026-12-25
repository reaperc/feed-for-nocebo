const {JSDOM}=require('jsdom'),fs=require('fs');const A=process.argv[2]||__dirname+'/../app/src/main/assets/';
const S='<div id=top><img id=logo></div><form id=search><input id=q></form>';
for(const [n,cards] of [['cards marked by Google',i=>`<div data-tweed-card class=card id=c${i}><img class=big>story</div>`],['unmarked cards',i=>`<div class=card id=c${i}><img class=big>story</div>`],['no cards',null],['logo of the day',0]]){
 const w=new JSDOM(`<body><header>h</header><main>${S}<div id=feed>${cards===0?'<div class=card id=c0><img class=big></div>':cards?[0,1,2,3].map(cards).join(''):''}</div></main><footer>f</footer></body>`,{runScripts:'outside-only',pretendToBeVisual:true}).window;const L=[];w.console.log=m=>L.push(m);w.scrollTo=()=>{};
 w.Element.prototype.getBoundingClientRect=function(){const R=(t,h,wd=400)=>({top:t,bottom:t+h,height:h,width:wd});const m=/^c(\d)$/.exec(this.id);if(m)return R(200+300*m[1],280);if(this.className==='big'){const k=+this.parentElement.id[1];return R(200+300*k,180,380)}if(this.id==='top'||this.id==='logo')return R(0,60,100);if(this.id==='search'||this.id==='q')return R(80,60);if(this.id==='feed')return R(200,1200);return R(0,1500)};
 w.eval('window.__feedBlack=true;\n'+fs.readFileSync(A+'black_theme.js','utf8'));w.eval("window.__glassDesiredTheme='dark';window.__feedOptions={top:false};\n"+fs.readFileSync(A+'feed_shared.js','utf8')+fs.readFileSync(A+'glass_theme.js','utf8'));
 const shown=e=>e&&w.getComputedStyle(e).display!=='none';const $=i=>w.document.getElementById(i);
 console.log(n,'| stories shown:',[0,1,2,3].filter(i=>shown($('c'+i))).length,'| search bar shown:',shown($('search')),'| Google menu shown:',shown(w.document.querySelector('header')),'|',L.find(x=>/visible/.test(x)));w.close()}
process.exit()
