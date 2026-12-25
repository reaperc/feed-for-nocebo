const {JSDOM}=require('jsdom'),fs=require('fs');const src=fs.readFileSync((process.argv[2]||__dirname+'/../app/src/main/assets/')+'google_settings.js','utf8');
const sw=(t,on)=>`<div role=switch aria-checked=${on}><span>${t}</span><input type=checkbox ${on?'checked':''}></div>`;
(async()=>{for(const [n,h] of [['English off',sw('Spoken answers',true)+sw('Show Discover on home page',false)],['Japanese on',sw('音声回答',true)+sw('ホームページに Discover を表示',true)],['no such switch',sw('Spoken answers',true)],['other tab, no switches','<p>x</p>']]){
 const w=new JSDOM(`<body>${h}</body>`,{runScripts:'outside-only'}).window;const L=[];w.console.log=m=>L.push(m);let sc=0;w.Element.prototype.scrollIntoView=()=>sc++;w.eval(src);
 const d=[...w.document.querySelectorAll('[role=switch]')].find(x=>/Discover/.test(x.textContent));const before=d&&d.getAttribute('aria-checked');await 0;const untouched=!d||d.getAttribute('aria-checked')===before;
 if(n==='English off'){d.setAttribute('aria-checked','true');await new Promise(r=>setTimeout(r,250))}
 console.log(n,L,'scrolled',sc,'untouched',untouched)}
process.exit()})()
