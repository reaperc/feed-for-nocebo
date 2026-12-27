// Holding a widget on My feed and moving it: only after a rest, and never in the way of anything else.
const M=require('./my-feed-check.js'),{open,show,story,site,sky,press,sleep}=M;
let bad=0;const ok=(n,c,x='')=>{if(!c)bad++;console.log((c?'ok   ':'FAIL ')+n,c?'':x)};
const S=[0,1,2].map(n=>site(n)),st=[1,2,3].map(i=>story(i)),NOTE=[{id:'a',text:'Buy milk',done:false}];
const wd=(order,o={})=>({order,folded:[],town:'Springfield',h24:false,notes:NOTE,clocks:[{name:'London',zone:'Europe/London'}],word:{failed:true},...o});
// A page has no layout here, so each widget gets a height: 100, or what [high] says. One with nothing in it has none
const lay=(w,high={})=>{const T=w.document.querySelector('#mine-top'),P=w.HTMLElement.prototype,H=h=>h.textContent?high[Object.keys(high).find(k=>h.textContent.startsWith(k))]||100:0,Y=h=>{let y=0;for(const s of T.children){if(s===h)break;y+=H(s)}return y},S0=()=>w.document.documentElement.scrollTop;
 Object.defineProperty(P,'offsetHeight',{configurable:true,get(){return this.parentNode===T?H(this):0}});Object.defineProperty(P,'offsetTop',{configurable:true,get(){return this.parentNode===T?Y(this):0}});
 P.getBoundingClientRect=function(){let y=0;if(this.parentNode===T){const m=/translateY\((-?[\d.e-]+)px/.exec(this.style.transform);y=Y(this)+(m?+m[1]:0)-S0()}return{top:y,bottom:y+(this.parentNode===T?H(this):0),height:0,left:0,right:0,width:0}};
 w.slid=[];P.animate=function(f,o){const a={cancel(){a.oncancel&&a.oncancel()},onfinish:null};w.slid.push([this,f[0].transform,a]);if(o.duration)setTimeout(()=>a.onfinish&&a.onfinish(),o.duration);return a};w.held=0;w.ticks=0;w.GlassBridge.widgetHeld=()=>w.held++;w.GlassBridge.tick=()=>w.ticks++;return w};
const names=w=>[...w.document.querySelectorAll('.whost')].filter(h=>h.isConnected&&h.textContent).map(h=>h.textContent.replace(/^\W+/,'').slice(0,5)).join(' ');
const host=(w,t)=>[...w.document.querySelectorAll('.whost')].find(h=>h.textContent.replace(/^\W+/,'').startsWith(t));
const touch=(w,type,el,x,y,o={})=>{const e=new w.Event(type,{bubbles:true,cancelable:o.stuck?false:true});e.touches=type==='touchend'||type==='touchcancel'?[]:Array.from({length:o.fingers||1},()=>({clientX:x,clientY:y}));el.dispatchEvent(e);return e};
const orders=w=>w.asked.filter(a=>a[0]==='widget_order').map(a=>a[1]);
const ALL=['weather','counts','recap','notes','clocks','word'],mk=(o={},high,wo,order=ALL)=>lay(open({sites:S,stories:st,weather:sky(),counts:[],widgets:wd(order,wo)},o),high);
(async()=>{
 let w=mk(),n=host(w,'Notes'),t=n.querySelector('.wname');ok('to begin with',names(w)==='Sprin Notes World Word ',names(w));
 // what stays as it was
 touch(w,'touchstart',t,50,150);await sleep(200);let e=touch(w,'touchend',t,50,150);await sleep(350);ok('a tap is a tap',!e.defaultPrevented&&w.held===0);t.click();ok('and folds',w.asked.at(-1).join()==='fold,notes');t=host(w,'Notes').querySelector('.wname');t.click();t=host(w,'Notes').querySelector('.wname');
 touch(w,'touchstart',t,50,150);e=touch(w,'touchmove',t,50,120);await sleep(500);ok('a scroll is a scroll',!e.defaultPrevented&&w.held===0);touch(w,'touchend',t,50,120);
 touch(w,'touchstart',t,250,150);touch(w,'touchmove',t,200,150);await sleep(500);ok('so is a swipe',w.held===0);touch(w,'touchend',t,200,150);
 touch(w,'touchstart',t,50,150);w.dispatchEvent(new w.Event('scroll'));await sleep(500);ok('a page still in motion',w.held===0);touch(w,'touchend',t,50,150);
 touch(w,'touchstart',t,50,150);touch(w,'touchstart',t,50,150,{fingers:2});await sleep(500);ok('two fingers',w.held===0);touch(w,'touchend',t,50,150);
 const i=n.querySelector('input');touch(w,'touchstart',i,50,150);await sleep(500);ok('a hold in the text box is for the text',w.held===0);touch(w,'touchend',i,50,150);let m=new w.Event('contextmenu',{bubbles:true,cancelable:true});i.dispatchEvent(m);ok('with its own menu',!m.defaultPrevented);m=new w.Event('contextmenu',{bubbles:true,cancelable:true});t.dispatchEvent(m);ok('elsewhere none',m.defaultPrevented);
 i.value='half a note';i.focus();touch(w,'touchstart',t,50,150);await sleep(500);ok('nothing moves while something is written',w.held===0&&i.value==='half a note');touch(w,'touchend',t,50,150);i.value='';i.blur();
 // down past one, and back
 touch(w,'touchstart',t,50,150);await sleep(480);ok('after a rest it is in the hand',w.held===1&&n.classList.contains('mine-held')&&w.document.documentElement.classList.contains('mine-moving'));
 e=touch(w,'touchmove',t,50,190);await sleep(40);ok('it follows the finger, and the page stays',e.defaultPrevented&&/translateY\(40px\)/.test(n.style.transform)&&names(w)==='Sprin Notes World Word ',n.style.transform);
 touch(w,'touchmove',t,50,205);await sleep(40);ok('past the middle they trade places',names(w)==='Sprin World Notes Word '&&w.ticks===1&&/translateY\(-45px\)/.test(n.style.transform),names(w)+n.style.transform);ok('the other one slides there',w.slid.some(([h,f])=>h===host(w,'World')&&/translateY\(100px\)/.test(f)));
 touch(w,'touchmove',t,50,196);await sleep(40);ok('back past the middle, back',names(w)==='Sprin Notes World Word ');touch(w,'touchmove',t,50,310);await sleep(40);ok('past two at once',names(w)==='Sprin World Word  Notes',names(w));
 // what the app sends meanwhile
 w.eval(`window.__mine.widgets(${JSON.stringify(wd(ALL,{notes:[...NOTE,{id:'b',text:'Call home',done:false}]}))})`);show(w,{sites:S,stories:st,weather:sky({town:'Shelbyville'}),counts:[],widgets:wd(ALL,{notes:[...NOTE,{id:'b',text:'Call home',done:false}]})});ok('news waits until it is let go',names(w)==='Sprin World Word  Notes'&&!/Call home/.test(n.textContent),names(w));
 e=touch(w,'touchend',t,50,310);ok('let go: no tap, and the order goes to the app',e.defaultPrevented&&orders(w).join('|')==='weather,counts,recap,clocks,word,notes',orders(w).join('|'));ok('then the news',/Call home/.test(host(w,'Notes').textContent)&&names(w)==='Shelb World Word  Notes',names(w));const c=w.asked.length;host(w,'Notes').querySelector('.wname').click();ok('a late tap does nothing',w.asked.length===c);
 w.eval(`window.__mine.widgets(${JSON.stringify(wd(ALL))})`);ok('an older order from the app does not undo it',names(w)==='Shelb World Word  Notes',names(w));await sleep(300);ok('at rest nothing is left over',!w.document.querySelector('.mine-held,.mine-moving')&&![...w.document.querySelectorAll('.whost')].some(h=>h.style.transform||h.style.zIndex));
 w.eval(`window.__mine.widgets(${JSON.stringify(wd(['notes','clocks']))})`);ok('one turned off does go',names(w)==='Notes World',names(w));w.close();
 // up, with the weather
 w=mk();n=host(w,'World');t=n.querySelector('.wname');touch(w,'touchstart',t,50,250);await sleep(480);touch(w,'touchmove',t,50,40);await sleep(40);ok('up to the top, above the weather',names(w)==='World Sprin Notes Word ',names(w));touch(w,'touchcancel',t);ok('a touch that is taken away puts it back',names(w)==='Sprin Notes World Word '&&!orders(w).length&&!n.style.transform,names(w));
 n=host(w,'Sprin');t=n.querySelector('button');await sleep(350);touch(w,'touchstart',t,50,50);await sleep(480);touch(w,'touchmove',t,50,120);await sleep(40);touch(w,'touchend',t,50,120);ok('the weather moves too',orders(w).join()==='notes,weather,counts,recap,clocks,word'&&names(w)==='Notes Sprin World Word ',orders(w).join());
 // let go in the same place
 await sleep(350);t=host(w,'World').querySelector('.wname');touch(w,'touchstart',t,50,250);await sleep(480);touch(w,'touchend',t,50,250);ok('let go where it was: nothing to keep',orders(w).length===1&&!w.document.querySelector('.mine-held'));w.close();
 // countdowns, tall ones, and the edges of the screen
 w=lay(open({sites:S,stories:st,weather:sky(),counts:[{id:'x',name:'Holiday',date:'2027-03-01'}],widgets:wd(ALL)},{}),{World:400});n=w.document.querySelector('.wait').closest('.whost');t=n.querySelector('.wait');Object.defineProperty(w.document.documentElement,'scrollHeight',{value:5000,configurable:true});
 touch(w,'touchstart',t,50,150);await sleep(480);touch(w,'touchmove',t,50,260);await sleep(40);ok('a countdown',n.classList.contains('mine-held')&&names(w).indexOf('Notes')<names(w).search(/\d/),names(w));touch(w,'touchmove',t,50,380);await sleep(40);ok('a tall one takes its half',/Notes \d\S* World/.test(names(w)),names(w));
 touch(w,'touchmove',t,50,790);await sleep(250);const y=w.document.documentElement.scrollTop;ok('near the end the page goes along, only while there is something below',/World.*Word/.test(names(w))&&y>=0,y);touch(w,'touchend',t,50,790);await sleep(250);
 w.document.documentElement.scrollTop=300;await sleep(150);touch(w,'touchstart',t,50,300);await sleep(480);await sleep(100);ok('it does not run off by itself',w.document.documentElement.scrollTop===300);touch(w,'touchmove',t,50,20);await sleep(250);ok('near the top it goes up',w.document.documentElement.scrollTop<260,w.document.documentElement.scrollTop);touch(w,'touchmove',t,50,400);await sleep(40);const z=w.document.documentElement.scrollTop;await sleep(100);ok('and stops away from it',w.document.documentElement.scrollTop===z);touch(w,'touchmove',t,50,400,{stuck:true});ok('a page that scrolls anyway ends it',!w.document.querySelector('.mine-held'));w.close();
 // going down with many
 w=mk({},{},{},ALL);w.document.documentElement.scrollTop=0;n=host(w,'Notes');t=n.querySelector('.wname');Object.defineProperty(w,'innerHeight',{value:240,configurable:true});touch(w,'touchstart',t,50,130);await sleep(480);touch(w,'touchmove',t,50,235);await sleep(60);const y1=w.document.documentElement.scrollTop;await sleep(500);ok('down, until it is the last',w.document.documentElement.scrollTop>0&&/ Notes$/.test(names(w)),y1+' '+names(w));touch(w,'touchend',t,50,235);w.close();
 // the switches
 w=mk({hold:false});t=host(w,'Notes').querySelector('.wname');touch(w,'touchstart',t,50,150);await sleep(500);m=new w.Event('contextmenu',{bubbles:true,cancelable:true});t.dispatchEvent(m);ok('turned off',w.held===0&&!m.defaultPrevented&&![...w.document.querySelectorAll('style')].some(s=>/\.whost\{/.test(s.textContent)));w.close();
 w=mk({animate:false});n=host(w,'Notes');t=n.querySelector('.wname');touch(w,'touchstart',t,50,150);await sleep(480);touch(w,'touchmove',t,50,210);await sleep(40);touch(w,'touchend',t,50,210);ok('without animations it still moves',orders(w).join()==='weather,counts,recap,clocks,notes,word'&&!w.slid.length&&!w.document.querySelector('.mine-held,.mine-soft,.mine-moving'));w.close();
 w=mk({},{},{},['notes']);t=host(w,'Notes').querySelector('.wname');touch(w,'touchstart',t,50,50);await sleep(500);ok('a single one stays',w.held===0);w.close();
 w=lay(open({sites:S,stories:st,weather:sky()}));t=w.document.querySelector('.whost button');touch(w,'touchstart',t,50,50);await sleep(500);ok('without news of widgets nothing',w.held===0);w.close();
 // a card that waits for its town
 w=mk({},{},{sun:{town:''}},[...ALL,'sun']);press(w,'Pick a town');t=host(w,'Notes').querySelector('.wname');touch(w,'touchstart',t,50,150);await sleep(500);ok('not while a town is picked',w.held===0);w.close();
 console.log(bad?bad+' failed':'all passed');process.exit(bad?1:0);
})().catch(e=>{console.log('FAIL',e.stack.slice(0,900));process.exit(1)});
