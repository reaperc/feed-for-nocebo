// A tiny layout engine (block, simple flex rows, absolute boxes, translate), enough to check the
// page scripts on made-up pages shaped like Google's pages.
const {JSDOM}=require('jsdom'),fs=require('fs');const px=v=>parseFloat(v)||0;
exports.esc=1;exports.page=(css,body,W=505,url='https://www.google.com/?hl=en')=>{
 const dom=new JSDOM(`<head><style>div,main,body,header,form,footer,article,figure{display:block}img,span.b{display:block}${css}</style></head><body>${body}</body>`,{runScripts:'outside-only',pretendToBeVisual:true,url});const w=dom.window;w.logs=[];w.CSS={escape:s=>s};w.console.log=m=>w.logs.push(m);w.scrollTo=()=>{};
 Object.defineProperty(w.document.documentElement,'clientWidth',{value:W});Object.defineProperty(w.HTMLImageElement.prototype,'complete',{value:true});
 let map,dirty=true;const cs=e=>w.getComputedStyle(e);
 const lay=()=>{map=new Map();const shift=(e,dx,dy)=>{const b=map.get(e);if(b){b.l+=dx;b.t+=dy}for(const k of e.children)shift(k,dx,dy)};
  const go=(e,x,y,avail)=>{const c=cs(e);if(c.display==='none'){map.set(e,{l:x,t:y,w:0,h:0});return 0}
   let wd=c.width.endsWith('%')?avail*px(c.width)/100:c.width.endsWith('px')?px(c.width):avail-px(c.marginLeft)-px(c.marginRight);if(c.maxWidth.endsWith('px'))wd=Math.min(wd,px(c.maxWidth));
   const auto=c.marginLeft==='auto'&&c.marginRight==='auto',l=x+(auto?(avail-wd)/2:px(c.marginLeft)),pl=px(c.paddingLeft),pr=px(c.paddingRight);let h=0;const kids=[...e.children],abs=kids.filter(k=>/absolute|fixed/.test(cs(k).position)),flow=kids.filter(k=>!abs.includes(k));
   if(c.display==='flex'){const fixed=flow.map(k=>cs(k).width.endsWith('px')?px(cs(k).width):null),rest=wd-pl-pr-fixed.reduce((a,b)=>a+(b||0),0);let cx=l+pl;flow.forEach((k,i)=>{const kw=fixed[i]??rest;h=Math.max(h,go(k,cx,y,kw));cx+=kw})}
   else for(const k of flow)h+=go(k,l+pl,y+h,wd-pl-pr)+px(cs(k).marginBottom);
   if(c.height.endsWith('px'))h=px(c.height);else if(c.height.endsWith('vw'))h=W*px(c.height)/100;else if(e.dataset.chars)h=26*Math.ceil(e.dataset.chars*10/(wd-pl-pr));else if(e.tagName==='IMG'&&!h)h=wd*9/16;
   map.set(e,{l,t:y,w:wd,h});for(const k of abs){const kc=cs(k),page=e===w.document.body||kc.position==='fixed';go(k,(page?0:l)+px(kc.left),(page?(kc.position==='fixed'?w.document.documentElement.scrollTop:0):y)+px(kc.top)+px(kc.marginTop),page?W:wd)}
   const m=/translate(X)?\((-?[\d.]+)px(?:, *(-?[\d.]+)px)?\)/.exec(e.style.transform);if(m)shift(e,+m[2],+(m[3]||0));return h};go(w.document.body,0,px(cs(w.document.documentElement).paddingTop),W)};
 w.Element.prototype.getBoundingClientRect=function(){lay();const b=map.get(this)||{l:0,t:0,w:0,h:0};return{left:b.l,top:b.t,right:b.l+b.w,bottom:b.t+b.h,width:b.w,height:b.h}};
 return w};
exports.box=(w,q)=>{const r=(typeof q==='string'?w.document.querySelector(q):q).getBoundingClientRect();return [r.left,r.top,r.right,r.bottom].map(Math.round)};
