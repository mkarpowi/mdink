/* The page. Java holds the document (App); here it is shown, and one piece at a time is open for writing. */
var W=window,D=document,R=D.documentElement,B=D.body,P=$('p'),doc=null,html={},els={},ed=null,writing=false,
 heads=[],list=null,tab='files',kind='',size=21,wide=55,face='serif',theme='auto',resting=0,typing=0,watch=null,lastY=0,hits=[],hit=-1,mathSeen={};
var PLAN={hand:[[24,50],[21,55],[17,70]],desk:[[30,70],[26,80],[21,80]]},ALL=121;
function $(i){return D.getElementById(i)}
function call(){var a=[].slice.call(arguments),f=a.shift(),r=App[f].apply(App,a);return r?JSON.parse(r):null}
function make(tag,c,text){var e=D.createElement(tag);if(c)e.className=c;if(text!=null)e.textContent=text;return e}
function each(l,f){for(var i=0;i<l.length;i++)f(l[i],i)}
function on2(i,f){$(i).addEventListener('click',f)}
function has(c){return B.classList.contains(c)}
function flag(c,on){B.classList[on?'add':'remove'](c)}
W.onerror=function(m,u,l,c){m=m+' at '+String(u||'').replace(/.*\//,'')+':'+l+':'+c;App.oops(m);say('Something went wrong in Inkwell: '+m,null,true)}; // never in silence

// ---- a line at the bottom, now and then with something to choose
var sayT=0;
function say(text,acts,stay){
 var s=$('say');W.clearTimeout(sayT);s.innerHTML='';s.hidden=!text;if(!text)return;s.appendChild(make('span','',text));
 each(acts||[],function(a){var b=make('button','',a[0]);b.addEventListener('click',function(){say('');a[1]()});s.appendChild(b)});
 if(!stay)sayT=W.setTimeout(function(){s.hidden=true},acts?9000:4000)}

// ---- formulas and code are set when they come near the screen
function load(src,then,fail){var s=D.createElement('script');s.src=src;s.onload=then;s.onerror=fail;D.head.appendChild(s)}
function need(what){ // 0 not asked for, 1 on its way, 2 here, 3 not to be had
 if(need[what])return need[what]===2;need[what]=1;
 function here(){need[what]=2;if(what==='math'&&need.dia===2)redraw();each(D.querySelectorAll(what==='math'?'.tx:not(.k)':'pre[data-lang]:not(.k)'),near)}
 function none(){need[what]=3;if(what==='math')flag('nomath',true);App.oops(what+' could not be loaded')}
 if(what==='math'){var l=D.createElement('link');l.rel='stylesheet';l.href='/katex/katex.min.css';D.head.appendChild(l);load('/katex/katex.min.js',here,none)}
 else if(what==='dia')load('/diagram.js',function(){ // the letters have to be there before they are measured
  if(D.fonts&&D.fonts.load)W.Promise.all(['','700 ','italic ','italic 700 '].map(function(s){return D.fonts.load(s+'16px B')})).then(here,here);else here()},none);
 else load('/highlight.min.js',here,none);
 return false}
function tex(s,d){
 var k=(d?'d':'i')+s;if(mathSeen[k])return mathSeen[k];
 try{return mathSeen[k]=W.katex.renderToString(s,{displayMode:d,strict:false,trust:false,throwOnError:true,output:'htmlAndMathml',maxExpand:500})}
 catch(e){var b=make('span','bad',s);b.title=String(e.message||e);return b.outerHTML||s}}
function set(e){
 if(e.classList.contains('k'))return;
 if(e.classList.contains('tx')){if(!need('math'))return;e.innerHTML=tex(e.textContent,e.classList.contains('d'))}
 else if(e.getAttribute('data-lang')==='mermaid'){if(!need('dia'))return;figure(e)}
 else{if(!need('code'))return;var c=e.firstChild,l=e.getAttribute('data-lang');if(W.hljs.getLanguage(l))c.innerHTML=W.hljs.highlight(c.textContent,{language:l,ignoreIllegals:true}).value}
 e.classList.add('k')}
if(W.IntersectionObserver)watch=new W.IntersectionObserver(function(l){each(l,function(x){if(x.isIntersecting){watch.unobserve(x.target);set(x.target)}})},{rootMargin:'1400px 0px'});
function near(e){if(watch)watch.observe(e);else set(e)}
function ready(e){each(e.querySelectorAll('.tx,pre[data-lang]'),near);each(e.querySelectorAll('pre'),function(x){if(/[\u2500-\u259f]/.test(x.textContent))x.classList.add('box')})}

// ---- diagrams: written as text, drawn for the width of the screen, in the letters of the page
var drawings={},nibs=null,scale1='',again=0;
function space(){return W.innerWidth-(has('dock')?330:0)-44}
function broad(v){return Math.round(v/(v<600?.68:Math.max(.75,size*.04)))}
function pen1(){return nibs||(nibs=make('canvas').getContext('2d'))}
function hue(c){var p=pen1(),s;p.fillStyle='#010203';p.fillStyle=c;s=p.fillStyle;return s==='#010203'?null:s} // what a colour's name means; the pen keeps the last one if there is no such colour
function measured(t,b,i,px){pen1().font=(i?'italic ':'')+(b?'700 ':'400 ')+px+'px '+(face==='sans'?'system-ui,sans-serif':'B,"Noto Serif",serif');return nibs.measureText(t).width}
function formula(s,max,px,b){ // a label with formulas in it
 if(!need('math'))return null;var e=make('div','dm'),h='',l=s.split(W.Diagram.sums),r;each(l,function(x,i){h+=i%2?tex(x.replace(/^\$+|\$+$/g,''),false):make('i','',x).innerHTML.replace(/\n/g,'<br>')});
 e.innerHTML=h=b?'<b>'+h+'</b>':h;e.style.cssText='position:absolute;visibility:hidden;width:max-content;max-width:'+max*1.3+'px;font-size:'+px+'px';B.appendChild(e);r={html:h,w:(e.offsetWidth||60)+2,h:e.offsetHeight||22};B.removeChild(e);return r}
function picture(s,v){ // for a place v wide: {svg, w}, or {no: why not}
 var n=broad(v||space()),k=face+n+'\n'+s;if(drawings[k])return drawings[k];if(++drawings.n>80||!drawings.n)drawings={n:1};
 try{return drawings[k]=W.Diagram(s,{wide:n,size:measured,math:formula,hex:hue})}catch(e){return drawings[k]={no:(e.line&&!e.other?'Line '+e.line+': ':'')+e.message}}}
function hang(e,r){e.className='dg';e.innerHTML=r.svg;e.style.setProperty('--nw',String(r.w))}
function figure(e){ // the text of it stays in the page, out of sight
 var r=picture(e.textContent),n=e.nextSibling;if(!n||n.className!=='dg'&&n.className!=='why')n=e.parentNode.insertBefore(make('div'),n);
 if(r.no){n.className='why';n.textContent=r.no;e.classList.remove('drawn')}else{hang(n,r);e.classList.add('drawn')}}
function offered(e){ // a diagram that ChatGPT proposes is seen before it is kept
 var s=fresh1(e),re=/(?:^|\n)[ \t]*(?:```+|~~~+)[ \t]*mermaid[^\n]*\n([\s\S]*?)\n[ \t]*(?:```+|~~~+)/g,m,r;if(!/mermaid/.test(s))return;
 if(!need('dia')){if(need.dia!==3)W.setTimeout(function(){if(talk&&e.parentNode&&!e.querySelectorAll('.dg').length)offered(e)},150);return}
 while(m=re.exec(s)){r=picture(m[1]);if(!r.no)hang(e.appendChild(make('div')),r)}}
function redraw(){drawings={};each(P.querySelectorAll('pre[data-lang]'),function(e){if(e.getAttribute('data-lang')==='mermaid'&&e.classList.contains('k')){e.classList.remove('k');near(e)}})}
var FENCE=/^\s*(?:```+|~~~+)[ \t]*\{?\.?mermaid\b[^\n]*(?:\n|$)([\s\S]*?)(?:\n[ \t]*(?:```+|~~~+)\s*)?$/;
function sketch(e,s){ // while it is written: the last good picture stays until the next one
 if(!need('dia')){W.setTimeout(function(){if(ed&&ed.live===e&&need.dia!==3)live()},120);return}
 var b=e.getBoundingClientRect(),r=picture(s,Math.max(300,(b.right-b.left)||space())),a=e.children[0],w=e.children[1];
 if(!a){a=e.appendChild(make('div','dg'));w=e.appendChild(make('p','why'))}
 if(!r.no)hang(a,r);flag1(a,'old',!!r.no);w.textContent=r.no||'';w.hidden=!r.no}
function flag1(e,c,on){e.classList[on?'add':'remove'](c)}
var FIRST={Steps:'flowchart TD\n    A([Start]) --> B{Does it hold?}\n    B -->|yes| C[Go on]\n    B -->|no| D[Think again]\n    D --> B',
 Messages:'sequenceDiagram\n    actor A as Author\n    participant E as Editor\n    A->>E: Here is the draft\n    E-->>A: Two questions',
 States:'stateDiagram-v2\n    [*] --> Draft\n    Draft --> Review : ready\n    Review --> Draft : changes\n    Review --> [*] : approved',
 Ideas:'mindmap\n  root((Subject))\n    First idea\n      a detail\n    Second idea\n    Third idea',
 Shares:'pie title Where the time goes\n    "Writing" : 60\n    "Reading" : 40'};
function chart(k){ // a new one after the open piece, to be changed
 var g=ed,s='```mermaid\n'+FIRST[k]+'\n```',r,a;if(!g)return;sync();if(g.bad)return;r=g.fresh?g.after:g.z;ed=null;flag('open',false);a=call('insert',doc.turn,r,s);if(a.no){say(a.no);draw(doc);return}draw(a);startAt(a.line,s.length-4)}
function charts(){say('A diagram of',['Steps','Messages','States','Ideas','Shares'].map(function(k){return[k,function(){chart(k)}]}),true)}

// ---- the document on the page
function piece(k,kd){
 var e=els[k];if(!e){e=els[k]=make('div',kd);e.innerHTML=html[k];ready(e)}return e}
function draw(r){
 var want=[],i,b,e,at,put=!ed,k,v;if(!r)return;
 for(k in r.html)html[k]=r.html[k];doc=r;heads=r.heads;
 if(r.math)need('math');if(r.code)need('code');
 v=talk?talk.parts.slice():[];
 for(i=0;i<r.blocks.length;i++){b=r.blocks[i];
  while(v.length&&(v[0].z<v[0].a?b[1]>=v[0].a:b[1]>v[0].z))want.push(v.shift().e);
  if(v.length&&b[2]>=v[0].a&&b[1]<=v[0].z)continue; // its new words are shown instead
  if(ed&&!put&&(ed.fresh?b[1]>ed.after:b[1]>ed.z||b[2]>=ed.a)){want.push(ed.e);put=true}
  if(ed&&!ed.fresh&&b[2]>=ed.a&&b[1]<=ed.z)continue; // its text is open
  e=piece(b[0],b[3]);e.b=b;want.push(e)}
 if(!put)want.push(ed.e);each(v,function(x){want.push(x.e)});
 function off(){e=at.nextSibling;P.removeChild(at);at=e}
 at=P.firstChild;while(at)if(want.indexOf(at)<0)off();else at=at.nextSibling;
 at=P.firstChild;
 for(i=0;i<want.length;i++){if(ed&&want[i]===ed.e&&ed.e.parentNode===P)while(at!==ed.e)off(); // it stays, the others go round it: moved, it would lose the keyboard
  if(want[i]===at)at=at.nextSibling;else P.insertBefore(want[i],at)}
 for(k in els)if(els[k].parentNode!==P)delete els[k];
 if(talk||barred){barred=!!talk&&!talk.whole;each(P.children,function(e){e.classList[barred&&e.b&&e.b[1]>=talk.a&&e.b[2]<=talk.z?'add':'remove']('in')})}
 bar();if(tab==='heads')side()}
function bar(){
 var d=doc;$('t').textContent=d?(d.dirty?'• ':'')+(d.name||''):'';$('sv').hidden=!(d&&d.dirty);$('pen').disabled=$('b-talk').disabled=!d||d.foreign;if(talk)$('pen').disabled=true;
 each(['b-find','pen','b-talk'],function(i){$(i).hidden=!d});each($('kit').children,function(b){var k=b.getAttribute('data-k');if(k==='u')b.disabled=!d||!d.undo&&!(ed&&ed.t.value!==ed.old);if(k==='r')b.disabled=!d||!d.redo})}
function show(first){ // another document, or the same one read again
 var r,i,b,n,t='';if(first&&ed){r=call('around');if(r&&doc&&r.turn===doc.turn)sync();if(ed.t.value!==ed.old)t=ed.t.value} // typed while it was being opened: for the one before
 r=call('page',!!first);if(!r){home();return}if(!first&&doc&&r.id!==doc.id){show(true);return}
 $('home').hidden=true;P.hidden=$('end').hidden=false;
 if(first){n=talk&&talk.changed&&!talk.open;if(talk)end(false,true);if(n)say('The new text was not kept.',[['Copy it',function(){App.copy(App.now())}]]);else say('');ed=null;flag('open',false);html={};els={};P.innerHTML='';write(false);find(false)}
 draw(r);D.title=r.title||r.name;ends();
 if(first){W.scrollTo(0,0);for(i=0;r.at>0&&i<r.blocks.length;i++){b=r.blocks[i];if(b[2]>=r.at){n=els[b[0]];if(n)n.scrollIntoView();W.scrollBy(0,-64);break}}
  if(goal){var g=$('fi');W.scrollTo(0,0);g.value=goal;goal='';$('find').hidden=false;look();if(!hits.length)find(false)} // found by its words: there they are
  if(tab==='files'&&doc.path)for(i=dir1(doc.path);i;i=dir1(i))if(tree.p[i]===0)delete tree.p[i];reveal=true;if(has('dock')&&tab!=='heads')side();
  flag('away',false);if(r.restored)ask('Changes that were not saved are back.',[['Discard them',function(){App.reload()}],['Save',save]]);
  if(r.foreign)say('This file is not UTF-8. It can be read here, but not changed.');if(!r.blocks.length&&!r.foreign)write(true);
  if(t.trim())say('The last words you typed came too late for the document before this one.',[['Copy them',function(){App.copy(t)}]],true)}
 mark()}
function ask(text,acts){ // a question about this document only
 var id=doc&&doc.id;say(text,acts.map(function(a){return[a[0],function(){if(doc&&doc.id===id)a[1]()}]}),true)}
function ends(){
 var n=$('end');n.innerHTML='';each([['The one before',doc.prev],['Next',doc.next]],function(x){if(!x[1])return;var b=make('button','',x[0]);b.appendChild(rich('b',x[1][1]));b.addEventListener('click',function(){go(x[1][0])});n.appendChild(b)})}
function rich(tag,h){var e=make(tag);e.innerHTML=h;if(/class="tx/.test(h)){need('math');ready(e)}return e}
function go(id){leave();App.open(id);if(!has('dock'))panel(false)}
on2('h-about',function(){var n=$('notices');n.hidden=!n.hidden;if(!n.hidden&&!n.textContent)n.textContent=App.notices()});
function home(){
 var o=$('old');if(talk)end(false,true);doc=null;ed=null;P.innerHTML='';html={};els={};P.hidden=$('end').hidden=true;$('end').innerHTML='';$('home').hidden=false;flag('open',false);bar();old(o);shelf();if(has('dock'))side()}
function old(o){o.innerHTML='';each(call('recent')||[],function(r){var b=make('button',doc&&r[0]===doc.id?'on':'');b.appendChild(r[2]?rich('span',r[2]):make('span','',r[1]));if(r[2])b.appendChild(make('small','',r[1]));b.addEventListener('click',function(){go(r[0])});o.appendChild(b)});return o.firstChild}
function shelf(){var b=$('h-in'),n=list&&list.files.length;b.hidden=!n;if(n)b.textContent=list.name}

// ---- writing
function write(yes){if(talk)return;leave();writing=!!yes&&!!doc&&!doc.foreign;flag('write',writing);$('pen').setAttribute('aria-pressed',writing);if(writing&&!doc.blocks.length)open(-1,-1,'p',0,true)}
function lines(s){return s.split('\n').length}
function open(a,z,kd,at,fresh){ // lines a to z, or a new piece after line a
 var t=D.createElement('textarea'),src=fresh?'':App.source(a,z);
 ed={a:a,z:z,after:a,fresh:!!fresh,kind:kd,old:src,t:t,e:make('div','ed '+kd)};
 t.value=src;t.setAttribute('rows','1');if('mctfx'.indexOf(kd)>=0){t.setAttribute('autocapitalize','off');t.setAttribute('autocorrect','off');t.spellcheck=false}
 ed.e.appendChild(t);
 t.addEventListener('input',function(){grow(t);W.clearTimeout(typing);typing=W.setTimeout(sync,900);W.clearTimeout(again);if(ed)if(ed.live&&FENCE.test(t.value))again=W.setTimeout(function(){if(ed&&ed.t===t)live()},90);else live();bar()});
 t.addEventListener('keydown',keys);t.addEventListener('beforeinput',function(ev){if(ev.inputType==='insertLineBreak'||ev.inputType==='insertParagraph'){if(!held&&enter())ev.preventDefault()}});
 draw(doc);live();grow(t);t.focus({preventScroll:true});t.setSelectionRange(at,at);flag('open',true);seen()}
function grow(t){if(W.CSS&&W.CSS.supports&&W.CSS.supports('field-sizing','content'))return;t.style.height='auto';t.style.height=t.scrollHeight+'px'}
function seen(){var r=ed.e.getBoundingClientRect(),h=W.innerHeight-70,t=ed.t,y;if(r.bottom-r.top>h-80){y=r.top+(lines(t.value.slice(0,t.selectionStart))-.5)/lines(t.value)*(r.bottom-r.top);if(y<80||y>h)W.scrollBy(0,y-h/3);return}if(r.top<64||r.top>h-40)W.scrollBy(0,r.top-h/3);else if(r.bottom>h&&r.bottom-r.top<h-80)W.scrollBy(0,r.bottom-h)}
function live(){ // a formula or a diagram is seen while it is written
 var g=ed,m=g.kind!=='s'&&FENCE.exec(g.t.value);flag1(g.e,'duo',!!m);if(!m&&g.kind!=='m'){if(g.live){g.e.removeChild(g.live);g.live=null}return}
 if(!g.live)g.e.appendChild(g.live=make('div','live'));if(m)sketch(g.live,m[1]);else if(need('math'))g.live.innerHTML=tex(g.t.value.replace(/^\s*(\$\$|\\\[)|(\$\$|\\\])\s*$/g,''),true)}
function sync(){ // what is written goes into the document; the piece stays open
 var g=ed,v,r;W.clearTimeout(typing);if(!g||g.bad)return;v=g.t.value;if(v===g.old)return;
 if(g.fresh){if(!v.trim())return;r=call('insert',doc.turn,g.after,v);if(!r.no){g.a=r.line;g.fresh=false}}
 else r=call('edit',doc.turn,g.a,g.z,g.old,v);
 if(r.no){g.bad=true;say(r.no,null,true);return}
 if(!v.trim()){g.fresh=true;g.after=g.a-1;g.old=v='';}
 g.old=v;g.z=g.a+lines(v)-1;draw(r)}
function leave(){ // closes the open piece
 var g=ed;if(!g)return;sync();if(g.bad&&!g.left){g.left=true;return}ed=null;flag('open',false);if(doc)draw(doc)}
function find1(a){for(var i=0;i<doc.blocks.length;i++)if(doc.blocks[i][2]>=a)return i;return -1}
function startAt(line,at){var i=find1(line),b=doc.blocks[i];if(b)open(b[1],b[2],b[3],at<0?App.source(b[1],b[2]).length:at)}
var held=false;
function enter(){ // Enter: a new paragraph; in a list, the next item. Elsewhere, and with Shift, a new line
 var g=ed,t=g.t,v=t.value,s=t.selectionStart,a=v.slice(0,s),z=v.slice(t.selectionEnd),l,m,r;
 if(g.kind==='p'||g.kind==='h'){
  l=a.slice(a.lastIndexOf('\n')+1);if(/^\s*([-*+]|\d+[.)])\s+\S/.test(l)||/^\s*([-*+]|\d+[.)])\s+$/.test(l)&&/\n/.test(a)||/^\s*(```|\$\$|\||>)/.test(a)){if(!/^\s*([-*+]|\d+[.)])\s/.test(l))return false}
  else{
   a=a.replace(/\s+$/,'');z=z.replace(/^\s+/,'');if(!a&&!z)return true;
   if(!a){r=g.fresh?g.after:g.a-1;t.value=z;sync();leave();open(r,r,'p',0,true);return true}
   t.value=a;sync();if(g.bad){t.value=v;return true}r=g.z;ed=null;
   if(z){a=call('insert',doc.turn,r,z);if(a.no){ed=g;g.bad=true;t.value=v;say(a.no,null,true);return true}flag('open',false);draw(a);startAt(a.line,0)}else open(r,r,'p',0,true);
   return true}}
 l=a.slice(a.lastIndexOf('\n')+1);m=/^(\s*(?:>\s*)*)([-*+]|(\d+)([.)]))(\s+)(\[[ xX]\]\s+)?(.*)$/.exec(l);
 if(!m||g.kind==='c'||g.kind==='m')return false;
 if(!m[7].trim()&&!z.split('\n')[0].trim()){ // an empty item ends the list
  a=a.slice(0,a.length-l.length).replace(/\n$/,'');if(z.trim()){if(a)a+=g.kind==='f'?'\n':'\n\n';t.value=a+z;t.setSelectionRange(a.length,a.length);t.dispatchEvent(new W.Event('input'));return true}t.value=a;sync();if(g.bad||g.fresh)return true;r=g.z;ed=null;open(r,r,'p',0,true);return true}
 type('\n'+m[1]+(m[3]?(+m[3]+1)+m[4]:m[2])+m[5]+(m[6]?'[ ] ':''));return true}
function type(s,back){var t=ed.t,a=t.selectionStart;t.setRangeText(s,a,t.selectionEnd,'end');if(back)t.setSelectionRange(a+s.length-back,a+s.length-back);t.dispatchEvent(new W.Event('input'));}
function wrap(l,r){var t=ed.t,a=t.selectionStart,z=t.selectionEnd,s=t.value.slice(a,z);
 if(t.value.slice(a-l.length,a)===l&&t.value.slice(z,z+r.length)===r&&(l!=='*'||/\**$/.exec(t.value.slice(0,a))[0].length%2)){t.setRangeText(s,a-l.length,z+r.length);t.setSelectionRange(a-l.length,z-l.length)}
 else{t.setRangeText(l+s+r,a,z);t.setSelectionRange(a+l.length,a+l.length+s.length)}t.dispatchEvent(new W.Event('input'))}
function lead(m,re){ // puts a mark at the start of the line, or takes it away
 var t=ed.t,v=t.value,s=t.selectionStart,a=v.lastIndexOf('\n',s-1)+1,l=v.slice(a),x=re.exec(l),n=x?x[0].length:0,same=x&&x[0]===m;
 t.setRangeText(same?'':m,a,a+n);s=Math.max(a,s+(same?0:m.length)-n);t.setSelectionRange(s,s);t.dispatchEvent(new W.Event('input'))}
function step(d){ // to the piece above or below
 var g=ed,a,i,b;sync();if(g.bad)return;a=g.fresh?g.after:d<0?g.a:g.z;
 if(d<0){for(i=doc.blocks.length-1;i>=0;i--)if(doc.blocks[i][2]<(g.fresh?a+1:a)&&doc.blocks[i][3]!=='x')break}else for(i=0;i<doc.blocks.length;i++)if(doc.blocks[i][1]>a&&doc.blocks[i][3]!=='x')break;
 b=doc.blocks[i];if(!b&&d<0)return;leave();if(b)open(b[1],b[2],b[3],d<0?App.source(b[1],b[2]).length:0);else if(d>0&&!g.fresh)open(doc.lines,doc.lines,'p',0,true)}
function keys(ev){
 var t=ed.t,k=ev.key,c=ev.ctrlKey||ev.metaKey,i,b,s,o;held=ev.shiftKey;if(ev.isComposing)return;
 if(k==='Enter'&&!ev.shiftKey){if(c){ev.preventDefault();leave()}else if(enter())ev.preventDefault()}
 else if(k==='Escape'){ev.preventDefault();ev.stopPropagation();leave()}
 else if(k==='ArrowUp'&&!ev.shiftKey&&t.selectionEnd===0){ev.preventDefault();step(-1)}
 else if(k==='ArrowDown'&&!ev.shiftKey&&t.selectionStart===t.value.length){ev.preventDefault();step(1)}
 else if(k==='Backspace'&&t.selectionEnd===0){
  if(ed.fresh){if(!t.value.trim()){ev.preventDefault();step(-1)}return}
  if(ed.kind!=='p')return;sync();if(ed.fresh){ev.preventDefault();step(-1);return}i=find1(ed.a)-1;b=doc.blocks[i];if(ed.bad||!b||b[3]!=='p'&&b[3]!=='h')return;ev.preventDefault();
  s=App.source(b[1],b[2]);o=App.source(b[1],ed.z);k=t.value;s=s&&!/\s$/.test(s)&&b[3]==='p'?s+' ':s;i=call('edit',doc.turn,b[1],ed.z,o,s+k);if(i.no){say(i.no);return}
  c=b[1];ed=null;draw(i);startAt(c,s.length)}
 else if(k==='Tab'){ev.preventDefault();if(ed.kind==='l'){s=t.value.lastIndexOf('\n',t.selectionStart-1)+1;b=t.selectionStart;if(ev.shiftKey){o=/^ {1,4}/.exec(t.value.slice(s));if(o){t.setRangeText('',s,s+o[0].length);t.setSelectionRange(Math.max(s,b-o[0].length),Math.max(s,b-o[0].length))}}else{t.setRangeText('    ',s,s);t.setSelectionRange(b+4,b+4)}t.dispatchEvent(new W.Event('input'))}else type('    ')}
 else if(c&&k==='b'){ev.preventDefault();wrap('**','**')}else if(c&&k==='i'){ev.preventDefault();wrap('*','*')}}
function aim(e,x,y){ // the words under the finger
 var r,n,w,at=0;if(D.caretRangeFromPoint)r=D.caretRangeFromPoint(x,y);if(!r||r.startContainer.nodeType!==3||!e.contains(r.startContainer))return null;
 w=D.createTreeWalker(e,4);while((n=w.nextNode())&&n!==r.startContainer)at+=n.length;return[at+r.startOffset,e.textContent]}
function spot(src,m){ // where they are in the Markdown: the same words around the place
 if(!m)return src.length;var at=m[0],all=m[1],w,i,n,a,z,best=-1,far=1e9,k,j;
 for(k=14;k>1&&best<0;k-=4){a=all.slice(Math.max(0,at-k),at);z=all.slice(at,at+k);
  for(j=0;j<2;j++){w=j?z:a;if(w.length<2)continue;for(i=src.indexOf(w);i>=0;i=src.indexOf(w,i+1)){n=Math.abs((j?i:i+w.length)-at*src.length/Math.max(1,all.length));if(n<far){far=n;best=j?i:i+w.length}}if(best>=0)break}}
 return best<0?Math.round(at*src.length/Math.max(1,all.length)):best}
function shut1(line){ // closes the open piece; the answer is where that line has gone, or -1 if the piece would not close
 var g=ed,n=doc.lines,after=g&&line>(g.fresh?g.after:g.z);leave();return ed?-1:line+(after?doc.lines-n:0)}
P.addEventListener('click',function(ev){
 var x=ev.target,a=x.closest?x.closest('a[href]')||x.closest('.pic[data-h]'):null,e,b,h,m;
 if(a){ev.preventDefault();if(talk)return;h=a.getAttribute('href')||a.getAttribute('data-h');link(h);return}
 if(talk){if(x.tagName==='INPUT')ev.preventDefault();return}
 if(x.tagName==='INPUT'&&x.getAttribute('data-l')){ev.preventDefault();if(!writing)return;h=shut1(+x.getAttribute('data-l'));if(h<0)return;h=call('tick',doc.turn,h);if(h.no)say(h.no);else draw(h);return}
 if(W.getSelection&&String(W.getSelection()))return;
 if(!writing){if(!has('dock'))flag('away',!has('away'));return}
 if(ed&&ed.e.contains(x))return;
 e=x;while(e&&e!==P&&e.parentNode!==P)e=e.parentNode;
 if(!e||e===P){leave();if(!ed){b=doc.blocks[doc.blocks.length-1];if(!b||ev.clientY>els[b[0]].getBoundingClientRect().bottom)open(doc.lines,doc.lines,'p',0,true)}return}
 if(!e.b)return;m=aim(e,ev.clientX,ev.clientY);h=shut1(e.b[1]);if(h<0)return;b=doc.blocks[find1(h)];
 if(b)open(b[1],b[2],b[3],spot(App.source(b[1],b[2]),m))});
function link(h){
 var e;if(h.charAt(0)==='#'){try{h=decodeURIComponent(h)}catch(x){}e=D.getElementById('md-'+h.slice(1))||D.getElementById('md-'+h.slice(1).toLowerCase());if(e){e.scrollIntoView();W.scrollBy(0,-64)}else say('That place is not in this file');return}
 if(/^(https?:|mailto:|tel:)/i.test(h)){App.go(h);return}
 leave();if(!App.follow(h))say(doc.path?'That file is not in this folder':'To follow links to other files, open their folder first',doc.path?null:[['Open folder',function(){App.pickFolder()}]])}
each($('kit').children,function(b){b.addEventListener('mousedown',function(ev){ev.preventDefault()});b.addEventListener('click',function(){
 var k=b.getAttribute('data-k');if(k==='u'||k==='r'){back(k==='u');return}if(!ed)return;if(k==='a'){begin(chosen());return}
 if(k==='b')wrap('**','**');else if(k==='i')wrap('*','*');else if(k==='c')wrap('`','`');else if(k==='m')wrap('$','$');else if(k==='d')charts();else if(k==='x')leave();
 else if(k==='h'){var m=/^#* /.exec(ed.t.value.slice(ed.t.value.lastIndexOf('\n',ed.t.selectionStart-1)+1)),n=m?m[0].length-1:0;lead(n>2?m[0]:'#######'.slice(0,n+1)+' ',/^#+ /)}
 else if(k==='l')lead('- ',/^\s*[-*+] (\[[ xX]\] )?/);else if(k==='t')lead('- [ ] ',/^\s*[-*+] (\[[ xX]\] )?/)})});
function back(yes){var r;if(ed)sync();if(ed&&ed.bad)return;ed=null;flag('open',false);r=call('step',doc.turn,yes);if(r.no){draw(doc);say(r.no);return}draw(r);var b=doc.blocks[find1(r.line)],e=b&&els[b[0]];if(e){e=e.getBoundingClientRect();if(e.top<64||e.top>W.innerHeight-80)W.scrollBy(0,e.top-W.innerHeight/3)}}
function save(){leave();App.save(false)}
function code(){if(!doc||doc.foreign||talk)return;if(ed&&ed.kind==='s'){leave();return}leave();if(!writing)write(true);if(ed)leave();open(0,doc.lines-1,'s',0)}

// ---- finding
function find(yes){$('find').hidden=!yes;if(yes){flag('away',false);$('fi').focus();$('fi').select();look()}else{hits=[];hit=-1;paint()}}
function look(){
 var q=$('fi').value.toLowerCase();hits=[];hit=-1;
 if(q)each(P.children,function(e){ // the words of a piece in one string, so that a match may run across bold or a link
  var w=D.createTreeWalker(e,4),n,at=[],s='',i,r;while(n=w.nextNode()){if(n.parentNode.closest&&(n.parentNode.closest('.katex-mathml')||n.parentNode.closest('.drawn')))continue;at.push([s.length,n]);s+=n.data}
  s=s.toLowerCase();for(i=s.indexOf(q);i>=0&&hits.length<2000;i=s.indexOf(q,i+q.length)){r=D.createRange();if(put(r,'setStart',at,i)&&put(r,'setEnd',at,i+q.length))hits.push(r)}});
 for(var i=0;i<hits.length;i++)if(hits[i].getBoundingClientRect().top>=56){hit=i;break}if(hit<0&&hits.length)hit=0;paint(true)}
function put(r,f,at,i){for(var k=at.length-1;k>=0;k--)if(at[k][0]<i||f==='setStart'&&at[k][0]===i||!k){r[f](at[k][1],Math.min(i-at[k][0],at[k][1].length));return true}return false}
function turn(d){if(hits.length){hit=(hit+d+hits.length)%hits.length;paint(true)}}
function paint(move){
 $('fn').textContent=$('fi').value?hits.length?(hit+1)+' of '+hits.length:'none':'';
 if(W.CSS&&W.CSS.highlights){W.CSS.highlights.clear();if(hits.length){var h=new W.Highlight();each(hits,function(r){h.add(r)});W.CSS.highlights.set('find',h);h=new W.Highlight(hits[hit]);h.priority=1;W.CSS.highlights.set('here',h)}}
 if(move&&hits[hit]){var r=hits[hit].getBoundingClientRect();if(r.top<70||r.bottom>W.innerHeight-60)W.scrollBy(0,r.top-W.innerHeight/3)}}

// ---- files and outline
var pinned=App.get('pin')==='1',pull=null;
function panel(yes){ // over the text, or, if it is pinned and there is room, beside it
 var d=pinned&&W.innerWidth>=900,a=D.activeElement,set1=function(){flag('panel',yes&&!d);flag('dock',yes&&d)};
 if((yes&&d)!==has('dock'))hold(set1);else set1();if(W.innerWidth>=900)App.set('dock',yes&&d?'1':'');shutBox();$('b-side').setAttribute('aria-expanded',String(!!yes));$('pin').setAttribute('aria-pressed',String(pinned));
 if(yes){reveal=true;side()}else if(a&&a.blur&&$('side').contains(a))a.blur();fit()}
function shown1(){return has('panel')||has('dock')}
function runs(e){ // it moves sideways itself, or is written in
 while(e&&e!==B){if(/^(INPUT|TEXTAREA|SELECT)$/.test(e.tagName)||e.className==='grip'||e.scrollWidth>e.clientWidth+2&&/auto|scroll/.test(W.getComputedStyle(e).overflowX))return true;e=e.parentNode}return false}
function lay(at,w){$('side').style.transform='translateX('+(at-w)+'px)';$('veil').style.opacity=String(at/w)}
function rest1(yes){var was=pull.open;pull=null;flag('drag',false);$('side').style.transform='';$('veil').style.opacity='';if(yes!==was)panel(yes)}
// the panel follows the finger: to the right anywhere on the page it comes, to the left it goes. The very edge is Android's own Back
D.addEventListener('pointerdown',function(ev){
 if(pull&&pull.go)rest1(pull.open);pull=null;var o=has('panel');
 if(ev.pointerType!=='touch'||!ev.isPrimary||has('dock')||!$('box').hidden||!$('aa').hidden||W.getSelection&&String(W.getSelection())||!o&&!$('main').contains(ev.target)||runs(ev.target))return;
 pull={id:ev.pointerId,x:ev.clientX,y:ev.clientY,t:ev.timeStamp,open:o,go:false,v:0}});
D.addEventListener('pointermove',function(ev){
 var p=pull,x,dx,dy,dt;if(!p||ev.pointerId!==p.id)return;x=ev.clientX;dx=x-p.x;dy=ev.clientY-p.y;
 if(!p.go){if(Math.abs(dx)<12&&Math.abs(dy)<12)return;if(Math.abs(dx)<1.5*Math.abs(dy)||dx<0!==p.open||ev.timeStamp-p.t>450){pull=null;return}
  if(!p.open){reveal=true;side()}p.go=true;p.w=$('side').offsetWidth||330;p.x=p.x1=x;p.t1=ev.timeStamp;dx=0;flag('drag',true)}
 dt=ev.timeStamp-p.t1;if(dt>0){p.v=.6*(x-p.x1)/dt+.4*p.v;p.x1=x;p.t1=ev.timeStamp}
 p.at=Math.max(0,Math.min(p.w,(p.open?p.w:0)+dx));lay(p.at,p.w)});
D.addEventListener('pointerup',function(ev){var p=pull;if(!p||ev.pointerId!==p.id)return;if(!p.go||ev.timeStamp-p.t1>120)p.v=0;if(p.go)rest1(p.v>.35||p.v>-.35&&p.at>p.w/2);else pull=null});
D.addEventListener('pointercancel',function(ev){if(pull&&ev.pointerId===pull.id){if(pull.go)rest1(pull.open);else pull=null}});
var order=App.get('order'),tree={p:{}},reveal=true,reading=!!App.get('folder'),rows=[],drawn=0,seeking=0,asking=0,found=null,goal='';
function kept1(){if(list&&tree.f===list.name)return;try{tree=JSON.parse(App.get('tree'))||tree}catch(e){}if(!list||tree.f!==list.name)tree={f:list?list.name:'',p:{}}}
function fold(d,open){if(!tree.f)kept1();tree.p[d]=open?1:0;App.set('tree',JSON.stringify(tree))}
function folded(d){return d in tree.p?!tree.p[d]:list.files.length>30&&!(doc&&doc.path&&doc.path.indexOf(d)===0)} // in a large folder only the way to the open note is open, and what was opened by hand
function dir1(p){return p.slice(0,p.lastIndexOf('/',p.length-2)+1)}
function icon(i){var s=make('span','ic');s.innerHTML='<svg><use href="#i-'+i+'"/></svg>';return s.firstChild}
function row(c,depth,b,name,more){ // one line of the list, and what else can be done with it: the button at its end, a long press, or a right click
 var r=make('div','it'+c);if(depth){r.style.paddingLeft=depth*16+'px';r.style.setProperty('--d',String(depth))}b.className='nm';r.appendChild(b);
 if(more){var m=make('button','mo');m.appendChild(icon('more'));m.setAttribute('aria-label','More for '+name);m.addEventListener('click',more);r.appendChild(m);r.addEventListener('contextmenu',function(ev){ev.preventDefault();more()})}
 return r}
function dirRow(d,depth,n){
 var name=d.slice(dir1(d).length,-1),shut1=folded(d),b=make('button'),t=make('span','tt',name);b.appendChild(icon('down'));b.appendChild(t);b.appendChild(make('small','n',n||'empty'));b.setAttribute('aria-expanded',String(!shut1));
 b.addEventListener('click',function(){fold(d,shut1);side()});
 return row(' dir'+(shut1?' shut':''),depth,b,name,function(){menu(name,[['New note here',function(){newNote(d)}],['New folder here',function(){newDir(d)}]])})}
function noteRow(f,depth,small,hit,leaf1){ // f: address, path, title, when it was changed. hit: the words that were found in it
 var name=f[1].slice(dir1(f[1]).length),b=make('button'),t=rich('span',f[2]),here=doc&&f[0]===doc.id||doc&&doc.path&&doc.path===f[1];t.className='tt';b.appendChild(t);
 if(small===undefined&&t.textContent!==name.replace(/\.\w+$/,''))small=name;if(hit){var h=make('small','cut');h.innerHTML=hit[0];b.appendChild(h)}else if(small)b.appendChild(make('small','',small));
 if(here)b.setAttribute('aria-current','true');b.addEventListener('click',function(){goal=hit?hit[1]:'';go(f[0])});
 return row((leaf1?' leaf':'')+(here?' on':''),depth,b,name,function(){menu(name,[['Rename',function(){rename1(f,name)}],['Delete',function(){remove1(f)}]])})}
var MONTHS='Jan Feb Mar Apr May Jun Jul Aug Sep Oct Nov Dec'.split(' ');
function when1(t){ // the group in the list of the newest, and the time in short
 if(!t)return['No date',''];var d=new Date(t),n=new Date(),day=function(x){return Math.round(new Date(x.getFullYear(),x.getMonth(),x.getDate()).getTime()/864e5)},k=day(n)-day(d),two=function(x){return(x<10?'0':'')+x},h=two(d.getHours())+':'+two(d.getMinutes()),s=d.getDate()+' '+MONTHS[d.getMonth()]+(d.getFullYear()!==n.getFullYear()?' '+d.getFullYear():'');
 return k<=0?['Today',h]:k===1?['Yesterday',h]:k<7?['Last 7 days',s]:k<30?['Last 30 days',s]:['Earlier',s]}
function branch(d,depth,kids,inside,count){ // folders first, as they stand in one another
 each(kids[d]||[],function(k){rows.push(function(){return dirRow(k,depth,count[k])});if(!folded(k))branch(k,depth+1,kids,inside,count)});
 each(inside[d]||[],function(f){rows.push([f,function(){return noteRow(f,depth,undefined,null,kids['']&&kids[''].length)}])})}
function byName(){
 var kids={},inside={},count={},dirs=(list.dirs||[]).slice();
 each(list.files,function(f){var d=dir1(f[1]);(inside[d]=inside[d]||[]).push(f);while(d){count[d]=(count[d]||0)+1;if(dirs.indexOf(d)<0)dirs.push(d);d=dir1(d)}});
 each(dirs,function(d){var u=dir1(d);(kids[u]=kids[u]||[]).push(d)});branch('',0,kids,inside,count)}
function newest(l){var g='';each(l.slice().sort(function(a,b){return b[3]-a[3]}),function(f){var w=when1(f[3]),d=dir1(f[1]).slice(0,-1);
 if(w[0]!==g){g=w[0];rows.push(function(x){return function(){return make('p','gr',x)}}(g))}rows.push([f,function(){return noteRow(f,0,(d?d+' \u00b7 ':'')+w[1])}])})}
function sought(q){ // names and titles at once, words in the notes as they are found
 var w=q.toLowerCase().split(/\s+/),l=list.files.filter(function(f){var s=(f[1]+' '+f[2].replace(/<[^>]*>/g,'')).toLowerCase();return w.every(function(x){return s.indexOf(x)>=0})});
 if(l.length)rows.push(function(){return make('p','gr',l.length===1?'1 note is called that':l.length+' notes are called that')});each(l,function(f){rows.push(function(){return noteRow(f,0,f[1])})});
 if(!found){if(!l.length)rows.push(function(){return make('p','','No note is called that. With three letters or more, the text is searched too.')});return}
 rows.push(function(){return make('p','gr',found.l.length?'In the text'+(found.done?found.l.length>99?', the first 100':'':' \u2026'):found.done?'No note has these words in its text':'Looking in the text \u2026')});
 each(found.l,function(f){rows.push(function(){return noteRow([f[0],f[1],f[2]],0,undefined,[f[3],f[4]])})})}
function more1(n){var l=$('list'),r;while(n-->0&&drawn<rows.length){r=rows[drawn++];l.appendChild(r.call?r():r[1]())}} // long lists are drawn as they are scrolled
function side(){
 var l=$('list'),q=$('q').value.trim(),any=!!list&&!!list.files.length,at=l.scrollTop||0,i,k=-1,seen1=drawn;kept1();rows=[];drawn=0;
 $('t-files').className=tab==='files'?'on':'';$('t-heads').className=tab==='heads'?'on':'';$('t-old').className=tab==='old'?'on':'';$('s-f').hidden=tab!=='files'||!any;$('w-m').hidden=!list||!list.name;$('w-n').textContent=list&&list.name||'Inkwell';$('w-c').textContent=any?list.files.length+(list.files.length===1?' note':' notes'):'';l.innerHTML='';
 if(tab==='heads'){var min=9;each(heads,function(h){min=Math.min(min,h[0])});if(!heads.length)l.appendChild(make('p','',doc?'No headings here.':'Nothing is open.'));
  each(heads,function(h){var b=rich('button',h[3]);b.style.paddingLeft=10+(h[0]-min)*16+'px';if(h[0]>min)b.style.fontSize='14px';b.addEventListener('click',function(){if(!has('dock'))panel(false);link('#'+h[2])});l.appendChild(b)});return}
 if(tab==='old'){if(!old(l))l.appendChild(make('p','','What you open will be listed here.'));return}
 if(list&&list.name){$('w-t').textContent=order==='new'?'Newest':'A\u2013Z';$('w-o').setAttribute('aria-label',order==='new'?'Newest first. Change to order by name':'By name. Change to newest first')}
 if(reading&&!any){l.appendChild(make('p','','Reading '+(App.get('folder.name')||'the folder')+' \u2026'));return}
 if(!any&&!(list&&list.dirs&&list.dirs.length)){l.appendChild(make('p','',list&&list.name?'There are no Markdown files in '+list.name+' yet.':'Open a folder to see its notes here, with their titles.'));if(!list||!list.name){var o1=make('button','go','Open a folder');o1.addEventListener('click',function(){App.pickFolder()});l.appendChild(o1)}return}
 if(q)sought(q);else if(order==='new')newest(list.files);else byName();
 if(!q)for(i=0;i<rows.length;i++)if(!rows[i].call&&doc&&(rows[i][0][0]===doc.id||doc.path&&rows[i][0][1]===doc.path))k=i;
 more1(Math.max(120,seen1,reveal?k+60:0));
 if(reveal&&k>=0&&l.children[k]&&l.children[k].scrollIntoView)l.children[k].scrollIntoView({block:'center'});else l.scrollTop=q?0:at;if(!q)reveal=false}
function seek(){var q=$('q').value.trim(),n=++seeking;W.clearTimeout(asking);found=null;if(q.length>2||/[^\u0000-\u024f]/.test(q)){found={l:[],done:false};asking=W.setTimeout(function(){App.search(q,n)},220)}else App.search('',n);side();$('list').scrollTop=0}

// what can be done with a file or a folder: a sheet at the foot of the list
function shutBox(){$('box').hidden=true;$('box').innerHTML=''}
function menu(title,acts){
 var o=$('box');o.innerHTML='';o.appendChild(make('p','',title));each(acts,function(a){var b=make('button','',a[0]);b.addEventListener('click',function(){shutBox();a[1]()});o.appendChild(b)});
 var x=make('button','no','Cancel');x.addEventListener('click',shutBox);o.appendChild(x);o.hidden=false}
function name1(title,value,hint,yes,done){
 var o=$('box'),i=make('input'),r=make('div','row'),x=make('button','','Cancel'),y=make('button','yes',yes),go1=function(){var v=i.value.trim();shutBox();done(v)};o.innerHTML='';o.appendChild(make('p','',title));
 i.value=value;i.setAttribute('placeholder',hint);i.setAttribute('enterkeyhint','done');i.setAttribute('aria-label',title);i.addEventListener('keydown',function(ev){if(ev.key==='Enter'){ev.preventDefault();go1()}});
 x.addEventListener('click',shutBox);y.addEventListener('click',go1);r.appendChild(x);r.appendChild(y);o.appendChild(i);o.appendChild(r);o.hidden=false;i.focus();i.select()}
function into(d){return d?'in '+d.slice(0,-1):'in '+list.name}
function newNote(d){leave();name1('New note '+into(d),'','Its name, or leave it empty','Make it',function(v){App.make(d,v,false)})}
function newDir(d){name1('New folder '+into(d),'','Its name','Make it',function(v){App.make(d,v,true)})}
function new1(){ // in the open folder, next to the open note; without a folder Android asks for the place
 if(!list||!list.name){leave();App.create('');return}tab='files';if(!shown1())panel(true);else side();newNote(doc&&doc.path?dir1(doc.path):'')}
function busy(f){if(talk&&doc&&(doc.id===f[0]||doc.path===f[1])){say('You are talking about this note. Close that first.');return true}if(doc&&doc.path===f[1])leave();return false}
function rename1(f,name){if(busy(f))return;var e=/\.\w+$/.exec(name)[0];name1('Another name for '+name,name.slice(0,-e.length),'Its name','Rename',function(v){if(v)App.rename(f[0],/\.(md|markdown|mdown|mkd)$/i.test(v)?v:v+e)})}
function remove1(f){if(!busy(f))App.remove(f[0])}

// ---- talking it through with ChatGPT: mark a passage, or nothing for the whole file; say what should change, watch it change, and keep it or not
var talk=null,barred=false,picked=null,fading=0,mouths={},
 chat=false,muted=App.get('talk.mute')==='1',left=null,said='',typed='',silent=0,hear=0,speaking=0,turns=0;
function child(n){while(n&&n.parentNode!==P)n=n.parentNode;return n}
function top2(n){n=child(n);return n&&n.b?n:null}
function wording(r,many,fresh){ // what is marked, with formulas as they are written; fresh: among new words, without the old ones
 var b=make('div'),o='';b.appendChild(r.cloneContents());if(fresh)each(b.querySelectorAll('del'),function(e){e.parentNode.removeChild(e)});each(b.querySelectorAll('.katex-html'),function(e){e.parentNode.removeChild(e)});
 each(b.querySelectorAll('.katex-mathml'),function(e){var a=e.querySelectorAll('annotation')[0];if(a)e.textContent='$'+a.textContent+'$'});
 if(!many)return b.textContent;each(b.children,function(e){o+=e.textContent+'\n'});return o}
function between(r){ // the pieces that a mark touches
 var i=top2(r.startContainer),j=top2(r.endContainer),n=r.endContainer;if(!i)return null;
 if(!j){j=n===P?P.childNodes[r.endOffset-1]:P.lastChild;while(j&&!j.b)j=j.previousSibling} // P itself: the piece where it ended has just been drawn anew
 if(j!==i&&r.endOffset===0){while(n!==j&&!n.previousSibling)n=n.parentNode;if(n===j)j=j.previousSibling||j} // it ends before the first letter of the next piece
 return j&&j.b&&j.b[2]>=i.b[1]?{a:i.b[1],z:j.b[2],f:wording(r,i!==j)}:null}
function range(){var s=W.getSelection&&W.getSelection(),r;if(!s||!s.rangeCount||s.isCollapsed)return null;r=s.getRangeAt(0);return top2(r.startContainer)?r:null}
function chosen(){ // on the page, or in the piece that is open for writing
 var g=ed,r;if(!g){r=range();return r&&between(r)}
 if(g.bad)return null;sync();if(g.bad||g.fresh)return null;return{a:g.a,z:g.z,f:g.t.value.slice(g.t.selectionStart,g.t.selectionEnd)}}
function picked1(){return picked&&between(picked)}
D.addEventListener('selectionchange',function(){ // on a touch screen the mark goes away a moment before the tap arrives
 var r;if(talk){point();return}r=ed?null:range();W.clearTimeout(fading);if(r){picked=r.cloneRange();flag('marked',true)}else fading=W.setTimeout(function(){picked=null;flag('marked',false)},450)});
// while talking: words that are highlighted, on the page or among the new ones, are what the next words are about
function point(){
 var s=W.getSelection&&W.getSelection(),r,i,j,c;if(!s||!s.rangeCount||s.isCollapsed)return;r=s.getRangeAt(0);i=child(r.startContainer);j=r.endContainer===P?i:child(r.endContainer);if(!i||!j)return;
 if(i.b&&j.b)c=between(r);else{c={f:wording(r,i!==j,true),part:i.b?'':fresh1(i)}}
 if(c&&c.f.trim()){c.r=r.cloneRange();words(c)}}
function fresh1(e){var b=make('div');b.innerHTML=e.innerHTML;each(b.querySelectorAll('.dg'),function(x){x.parentNode.removeChild(x)});each(b.querySelectorAll('del'),function(x){x.parentNode.removeChild(x)});return b.textContent}
function words(c){ // shows what it is about; nothing: about the whole passage
 var g=talk;c=c&&c.f&&c.f.trim()?c:null;if(g){g.mark=c;if(c&&g.hint)tell('')}$('k-m').hidden=!c||!$('k-join').hidden;$('k-m').firstChild.textContent=c?'About \u201c'+c.f.trim().replace(/\s+/g,' ').slice(0,300)+'\u201d':'';
 if(W.CSS&&CSS.highlights&&W.Highlight){if(c&&c.r)CSS.highlights.set('mark',new Highlight(c.r));else CSS.highlights['delete']('mark')}}
function hint(){tell(talk.whole&&!talk.mark?'Highlight words to talk about just those.':'');$('k-r').className='hint';talk.hint=true}
function free(){var s=W.getSelection&&W.getSelection();if(range()||s&&s.rangeCount&&!s.isCollapsed&&child(s.getRangeAt(0).startContainer))s.removeAllRanges()} // the mark stays as a colour
function marked(){if(!talk){var c=chosen()||picked1();if(c)begin(c);return}point();free();if($('k-join').hidden&&!chat)$('k-q').focus()} // Talk, in Android's own menu
// the models of this account, the best first
function models(){try{return JSON.parse(App.get('talk.models')||'[]')}catch(e){return[]}}
function whom(){var w=App.get('talk.with'),l=models();return !l.length||l.some(function(m){return m[0]===w})?w:l[0][0]}
function agent(){return whom()+'|'+(App.get('talk.answers')||'quick')}
function lists(){ // the same choice in the settings and beside the words
 var l=models();$('k-a').hidden=$('m-r').hidden=!l.length;each(['m-a','k-a'],function(i){var e=$(i);e.innerHTML='';each(l,function(m){e.appendChild(choice(m[0],m[1]))});e.value=whom()});
 $('m-in').textContent=App.account()?'Sign out'+(App.email()?' '+App.email():''):'Sign in';
 $('m-q').value=App.get('talk.answers')||'quick';l=App.ears()?tongues():[];$('m-v').hidden=l.length<2;$('m-y').innerHTML='';
 each(l,function(t){var n=t;try{n=new Intl.DisplayNames([t],{type:'language'}).of(t.slice(0,2))}catch(e){}$('m-y').appendChild(choice(t,n.charAt(0).toUpperCase()+n.slice(1)))});$('m-y').value=tongue();mouth();locks()}
function reads(){return 'talk.read.'+tongue().split('-')[0]}
function mouth(){ // who reads aloud: the device's own voices, for the language that is spoken
 var l=mouths[tongue()],k=App.get(reads()),e=$('m-w');$('m-u').hidden=!l||!App.ears();if(!l)return;
 e.innerHTML='';e.appendChild(choice('','As set in Android'));each(l,function(v){e.appendChild(choice(v[0],v[1]))});e.appendChild(choice('+','More voices…'));e.value=l.some(function(v){return v[0]===k})?k:''}
function sample(){hush1();deaf();speaking=++turns;App.speak(({en:'This is how I will read to you.',pl:'Tak będę ci czytać.',de:'So werde ich dir vorlesen.',fr:'Voici comment je te ferai la lecture.',es:'Así te voy a leer.',it:'Ecco come leggerò per te.'})[tongue().split('-')[0]]||'1, 2, 3.',tongue(),speaking);signs()}
function choice(v,t){var o=make('option','',t);o.setAttribute('value',v);return o}
function locks(){var no=!!(talk&&talk.open);$('m-a').disabled=$('k-a').disabled=$('m-q').disabled=no;$('m-n').disabled=no||!doc||doc.foreign}
function alone(){flag('alone',App.get('talk.off')==='1');$('m-o').value=App.get('talk.off')} // Inkwell is whole without Talk
function begin(c){ // without a passage: the whole file
 var r;if(!doc||doc.foreign||talk||has('alone'))return;if(ed){leave();if(ed)return}
 r=call('talk',c?c.a:-1,c?c.z:-1);if(r.no){say(r.no);return}
 say('');sheet(false);if(!$('find').hidden)find(false);if(has('panel'))panel(false);
 talk={a:r.a,z:r.z,whole:!c,parts:[],open:false,changed:false,id:0,v:0,next:'',seen:true,at:-1};
 if(W.getSelection&&W.getSelection().removeAllRanges)W.getSelection().removeAllRanges();picked=null;flag('marked',false);
 lists();App.models();flag('talking',true);flag('away',false);$('talk').hidden=false;$('k-q').value='';if(c){c.a=r.a;c.z=r.z}words(c);hint();draw(doc);join(!r.linked);
 if(c)see(P.querySelectorAll('.in')[0]);if(r.linked&&App.get('talk.voice')==='1')voice(true);else if(r.linked)$('k-q').focus()}
function join(yes){$('k-other').hidden=!App.email();$('k-use').hidden=yes;$('k-join').hidden=!yes;if(yes){if(talk.hint)tell('')}else if(!talk.id)hint();$('k-m').hidden=yes||!talk.mark;$('k-in').hidden=$('k-do').hidden=yes;signs()}
function tell(s,bad){var e=$('k-r');if(talk)talk.hint=false;e.textContent=s;e.className=bad?'bad':''}
function see(e){ // brings a place between the bar and the sheet
 if(!e)return;var r=e.getBoundingClientRect(),h=W.innerHeight-$('talk').getBoundingClientRect().height;if(!(h>160))h=W.innerHeight*.6;if(r.top<64||r.top>h-60||r.bottom>h&&r.bottom-r.top<h-80)W.scrollBy(0,r.top-Math.max(72,Math.min(h/3,h-20-(r.bottom-r.top))))}
function place(l){ // the pieces that change, with old and new words; true if they are other ones than before
 var g=talk,old={},n=g.parts.length,other=l.length!==n;each(g.parts,function(p){old[p.a+','+p.z]=p});
 g.parts=l.map(function(p){var o=old[p[0]+','+p[1]],e=o?o.e:make('div');if(!o)other=true;if(p[3]!=null){e.className='view '+p[2];e.innerHTML=p[3];offered(e)}return{a:p[0],z:p[1],e:e}});return other}
function answer(d){
 var g=talk,q;
 if(!g||d.id!==g.id||!g.open||d.v<g.v)return;g.v=d.v;
 if(d.parts){if(place(d.parts))draw(doc)}g.open=!d.done;if(d.done){if(d.bad&&g.last&&!g.mark)words(g.last);g.last=null;if(d.bad&&!chat&&!$('k-q').value){$('k-q').value=g.asked+(g.next?'\n'+g.next:'');g.next=''}} // not answered: the same words again
 g.changed=d.changed;tell(d.say||(d.done?'':'…'),d.bad);if(d.kind==='out')join(true);$('k-t').className=d.kind==='limit'?'on':'';
 if(!g.seen&&g.parts.length){g.seen=true;g.at=0;see(g.parts[0].e)}signs();
 if(d.done&&g.next){q=g.next;g.next='';ask1(q)}else if(d.done&&chat&&!said)speak(d.say)}
function ask1(q){
 var g=talk,r,c;q=q.trim();if(!g||!q)return;if(g.open){g.next=(g.next?g.next+'\n':'')+q;return} // said meanwhile: it goes with the next breath
 c=g.mark;if(c&&c.a!=null&&!g.whole&&(c.a<g.a||c.z>g.z)){ // elsewhere: the talk moves there, unless something new is waiting here
  if(g.changed){$('k-q').value=q;tell('Those words are outside the passage that has changed. Keep it or go back first.',true);signs();return}
  r=call('talk',c.a,c.z);if(r.no){tell(r.no+'.',true);return}g.a=r.a;g.z=r.z;g.v=0;g.at=-1;place([]);draw(doc)}
 r=call('ask',q,agent(),c?c.f.trim():'',c?(c.a!=null?App.source(c.a,c.z):c.part):'');if(r.no)return;free();words(null);g.last=c;g.asked=q;g.open=true;g.id=r.id;g.seen=false;tell('…');signs()}
function send(){var q=$('k-q').value,h=hear&&said;if(h)deaf();$('k-q').value='';typed='';left=null;if(q.trim())ask1(q);else if(talk&&talk.open)halt();if(h)listen();signs()}
function halt(){var d=call('hush');if(!talk||d.no!=null)return;if(chat)talk.next='';d.id=talk.id;answer(d)}
function moved(){ // another program has written the file: the passage may stand elsewhere now
 words(null);talk.last=null;
 var d=call('where'),g=talk,q;if(d.no==null){g.a=d.a;g.z=d.z;g.v=d.v;place(d.parts);g.changed=d.changed;if(g.open&&d.done){g.open=false;tell(d.say)}signs();q=g.next;if(!g.open&&q){g.next='';ask1(q)}return}
 end(false,true);say(d.no+'.',g.changed?[['Copy the new text',function(){App.copy(App.now())}]]:null,true)}
function end(yes,quiet){
 var g=talk,r=null;if(!g)return;
 if(yes){if(g.open||!g.changed)return;r=call('keep');if(r.no){say(r.no+'.',[['Copy the new text',function(){App.copy(App.now())}]],true);return}}
 voice(false);r=r||null;var h=call('hush');if(!yes)g.changed=!!h.changed;words(null);talk=null;flag('talking',false);$('talk').hidden=true;$('k-q').value='';draw(r||doc);
 if(yes)say('Kept.',[['Undo',function(){if(!talk)back(true)}]]);
 else if(g.changed&&!quiet){var id=doc.id;say('Your text is as it was.',[['Take the new one after all',function(){if(talk||!doc||doc.id!==id)return;if(ed)leave();var x=call('keep');if(x.no)say(x.no+'.');else draw(x)}]])}}
function signs(){
 var g=talk,m=$('k-u'),v=$('k-v'),l;if(!g)return;locks();
 $('k-ok').disabled=g.open||!g.changed;$('k-n').lastChild.textContent=g.changed||g.open?'Go back':'Close';$('k-top').className=g.changed?'dec':'';
 $('k-go').firstChild.firstChild.setAttribute('href',g.open&&!$('k-q').value.trim()?'#i-stop':'#i-send');$('k-go').setAttribute('aria-label',g.open&&!$('k-q').value.trim()?'Stop':'Send');$('k-go').className=g.open||$('k-q').value.trim()?'':'idle';
 $('k-c').hidden=g.parts.length<2;$('k-c').textContent=g.at>=0&&g.parts.length?Math.min(g.at+1,g.parts.length)+' of '+g.parts.length:g.parts.length+' places';
 v.hidden=!App.ears();v.lastChild.textContent=speaking?'Speaking':!chat?'Voice':muted?'Mic off':'Listening';v.className=speaking||chat&&!muted?'on':'';
 m.hidden=!chat;$('k-do').className=chat?'vox':'';m.className=muted?'off':'';m.setAttribute('aria-label',muted?'The microphone is off. Turn it on (Ctrl+M)':'The microphone is on. Turn it off (Ctrl+M)');
 l=tongues();$('k-y').textContent=tongue().slice(0,2).toUpperCase();$('k-y').hidden=!chat||l.length<2}
function account(x){ // what became of signing in or out
 var g=talk;if(x.coming||x.yet){if(g&&!App.account())tell(x.coming?'Signing you in…':'You are not signed in yet.');return}lists();
 if(x.why){if(g){join(!App.account());tell(x.why+'.',true)}else say(x.why+'.',null,true);return}
 if(!x['in']){if(g)join(true);say(x.told?'Signed out. What you talked about is forgotten here.':'Signed out here, but ChatGPT could not be told. You can disconnect Inkwell in its settings.',x.told?null:[['Open them',usage]],true);return}
 if(g){tell('');join(false);listen();if(!chat)$('k-q').focus()}
 if(App.get('talk.hello')!=='1'){App.set('talk.hello','1');say('You’re using your ChatGPT plan. What you ask here counts toward it; you can manage that in ChatGPT’s settings.',[['Got it',function(){}],['Manage usage',usage]],true)}
 else say('Signed in'+(x.email?' as '+x.email:'')+'.')}
function usage(){App.go('https://chatgpt.com/settings/usage')}
function signin(other){if(talk)tell('Waiting for you to sign in…');App.signIn(!!other)}
each(['pill','b-talk'],function(i){$(i).addEventListener('mousedown',function(ev){ev.preventDefault()})});
on2('pill',function(){var c=chosen()||picked1();if(c)begin(c)});on2('b-talk',function(){if(talk)end(false);else begin(ed&&ed.t.selectionStart===ed.t.selectionEnd?null:chosen()||picked1())});
on2('k-go',send);on2('k-ok',function(){end(true)});on2('k-n',function(){end(false)});
each(['m-a','k-a'],function(i){$(i).addEventListener('change',function(){App.set('talk.with',$(i).value);lists()})});$('m-q').addEventListener('change',function(){App.set('talk.answers',$('m-q').value)});
$('m-y').addEventListener('change',function(){App.set('talk.tongue',$('m-y').value);mouth();App.voices(tongue());signs();if(chat)voice(true)});
$('m-w').addEventListener('change',function(){var v=$('m-w').value;if(v==='+'){mouth();App.more(tongue())}else{App.set(reads(),v);sample()}});
on2('m-n',function(){sheet(false);if(App.fresh()){if(talk)tell('This is a new conversation.');else say('The next Talk about this document starts from nothing.')}});
on2('k-x',function(){words(null);free()});on2('k-c',function(){var g=talk;g.at=(g.at+1)%g.parts.length;see(g.parts[g.at].e);signs()});
on2('k-on',function(){signin()});on2('k-other',function(){signin(true)});on2('k-t',usage);on2('m-in',function(){if(App.account()){if(talk)end(false);App.signOut()}else signin()});
on2('k-not',function(){end(false);App.set('talk.off','1');alone();say('Talk is off. Settings can turn it on.')});
$('m-o').addEventListener('change',function(){App.set('talk.off',$('m-o').value);if(talk&&$('m-o').value)end(false);alone();lists()});
$('k-q').addEventListener('input',function(){if(chat&&!muted)voice(false);signs()}); // typing: then by hand, unless the microphone is off anyway
$('k-q').addEventListener('keydown',function(ev){if(ev.isComposing||ev.key!=='Enter'||ev.shiftKey)return;ev.preventDefault();if(ev.ctrlKey||ev.metaKey)end(true);else if($('k-q').value.trim())send()});

// ---- by voice: say it, hear the answer, say the next thing
function tongues(){return (App.tongues()||'en-US').split(',')}
function tongue(){var l=tongues(),k=App.get('talk.tongue');return l.indexOf(k)>=0?k:l[0]}
function voice(on){if(on&&hear&&said)$('k-q').value=typed;chat=!!on&&App.ears();silent=0;hush1();deaf();if(chat)listen();signs()}
function mute(on){ // off means off at once: what it has heard so far waits in the box, and is not sent
 var q=$('k-q');if(on&&hear&&said)left={all:q.value,typed:typed};if(!on&&left){if(q.value===left.all)q.value=left.typed;left=null}
 muted=on;App.set('talk.mute',on?'1':'');silent=0;if(on)deaf();else listen();signs()}
function deaf(){if(!hear)return;hear=0;said='';App.deaf()}
function hush1(){if(!speaking)return;speaking=0;App.quiet()}
function listen(){if(!chat||muted||hear||speaking||!talk||!$('k-join').hidden)return;hear=++turns;said='';typed=$('k-q').value;App.listen(tongue(),hear)} // one phrase at a time
function plus(a,b){return a&&!/\s$/.test(a)?a+' '+b:a+b}
function heard(d){
 if(d.n!==hear)return;if(d.got){said=d.got;$('k-q').value=plus(typed,said)}if(!d.end)return;
 var s=said;hear=0;said='';if(d.why){tell(d.why+'.',true);chat=false;if(d.no){App.set('talk.voice','');$('k-q').focus()}signs();return}
 if(s){silent=0;obey(s,typed)}else if(!talk.open&&++silent>2)chat=false; // nobody there; while an answer is on its way, being quiet is only waiting
 listen();signs()}
function speak(s){hush1();if(!chat)return;if(!s){listen();signs();return}deaf();speaking=++turns;App.speak(s,tongue(),speaking);signs()}
function obey(s,was){ // a few words are for Inkwell itself, when they are all that was said
 var w=s.toLowerCase().replace(/[.,!?]/g,'').trim();$('k-q').value=was;
 if(/^(ok |okay |yes |tak )?(keep( it| this| that)?|zachowaj( to)?|zostaw( to)?)$/.test(w)){if(talk.open||!talk.changed)speak(talk.open?'Not finished yet.':'Nothing has changed yet.');else end(true)}
 else if(/^((go )?back( to mine)?|discard( it)?|cofnij( to)?|wróć)$/.test(w))end(false);
 else if(/^(stop( listening)?|quiet|be quiet|cisza|koniec)$/.test(w))chat=false;
 else if(/^(please )?read( it| this| that)?( out| back)?( aloud| loud| to me)?$|^(prze)?czytaj( to)?$/.test(w))speak(plain(App.now()));
 else if(/^(mute( the)?( mic(rophone)?)?|(turn (the )?)?mic(rophone)? off|turn off the mic(rophone)?|wycisz( mikrofon)?|wyłącz mikrofon)$/.test(w))mute(true);
 else{$('k-q').value=plus(was,s);send()}}
function plain(s){ // Markdown as one would read it out
 return s.replace(/^---\n[\s\S]*?\n---\n/,'').replace(/```[\s\S]*?(```|$)/g,' ').replace(/\$\$[\s\S]*?\$\$/g,' ').replace(/!?\[([^\]]*)\]\([^)]*\)/g,'$1').replace(/^[ \t]*(#+|>|[-*+]|\d+[.)])[ \t]+(\[[ xX]\] )?/gm,'').replace(/<[^>\n]*>/g,'').replace(/[*`~|$\\]|\b_|_\b/g,'').replace(/\s+/g,' ').trim()}
on2('k-v',function(){if(speaking){hush1();listen();signs();return}if(!chat&&muted)mute(false);voice(!chat);App.set('talk.voice',chat?'1':'')}); // a tap while it speaks: your turn
on2('k-u',function(){mute(!muted)});on2('k-y',function(){var l=tongues();App.set('talk.tongue',l[(l.indexOf(tongue())+1)%l.length]);voice(true)});
D.addEventListener('visibilitychange',function(){if(D.hidden&&chat)voice(false)});

// ---- size, width, colours: kept for each kind of screen
function shape(){var w=W.innerWidth,h=Math.max(W.innerHeight,App.tall()||0); // the keyboard does not make it another screen
 return Math.min(w,h)<600?w<h||w<600?'compact':'sideways':w>=840&&w>h?'expanded':'medium'}
function plans(){return PLAN[kind==='expanded'?'desk':'hand']}
function fit(){
 var k=shape(),v,p,n,g=0;if(k!==kind){kind=k;v=(App.get('size.'+k)||'').split(' ');p=plans()[1];size=+v[0]||p[0];wide=+v[1]||p[1]}
 R.style.setProperty('--s',size+'px');R.style.setProperty('--w',wide>=ALL?999:wide);$('ls').value=size;$('lw').value=wide;
 each(plans(),function(p,i){$('o'+i).className=p[0]===size&&p[1]===wide?'on':'';$('o'+i).firstChild.style.fontSize=Math.round(p[0]*.9)+'px'});
 each($('theme').children,function(b){b.className=b.getAttribute('data-v')===theme?'on':''});$('face').textContent=face==='sans'?'Sans serif':'Baskerville';
 k=face+broad(space());if(k!==scale1){scale1=k;if(need.dia===2){W.clearTimeout(again);again=W.setTimeout(function(){redraw();if(ed&&ed.live)live()},160)}}
 n=P.getBoundingClientRect();v=kind==='expanded'&&!!doc&&n.right-n.left<W.innerWidth-(has('dock')?330:0)-60;each(['gl','gr'],function(i){$(i).hidden=!v});if(v){$('gl').style.left=n.left-4+'px';$('gr').style.left=n.right+4+'px'}}
function keep(){App.set('size.'+kind,size+' '+wide)}
function hold(f){ // the line that is being read stays where it is
 var e=top1(),y=e&&e.getBoundingClientRect().top;f();fit();if(e)W.scrollBy(0,e.getBoundingClientRect().top-y)}
function top1(){for(var c=P.children,a=0,z=c.length-1,m;a<z;){m=(a+z)>>1;if(c[m].getBoundingClientRect().bottom>70)z=m;else a=m+1}return P.children[a]||null}
function colours(){
 var n=App.night(),t=theme==='auto'?n?'night':'paper':theme;R.setAttribute('data-theme',t);App.look(t==='night'?'#1a1917':t==='white'?'#ffffff':'#fbf6ea',t==='night');fit()}
[0,1,2].forEach(function(i){on2('o'+i,function(){hold(function(){size=plans()[i][0];wide=plans()[i][1]});keep()})});
$('ls').addEventListener('input',function(){var v=+$('ls').value;hold(function(){size=v})});$('lw').addEventListener('input',function(){var v=+$('lw').value;hold(function(){wide=v})});
$('ls').addEventListener('change',keep);$('lw').addEventListener('change',keep);
each($('theme').children,function(b){b.addEventListener('click',function(){theme=b.getAttribute('data-v');App.set('theme',theme);colours()})});
on2('face',function(){hold(function(){face=face==='sans'?'serif':'sans';flag('sans',face==='sans')});App.set('face',face)});on2('src',function(){sheet(false);code()});on2('pr',function(){sheet(false);print1()});
each([['gl',-1],['gr',1]],function(g){var e=$(g[0]),x=null,w0;e.addEventListener('pointerdown',function(ev){x=ev.clientX;w0=P.getBoundingClientRect();w0=w0.right-w0.left-44;if(e.setPointerCapture)e.setPointerCapture(ev.pointerId)});
 e.addEventListener('pointermove',function(ev){if(x==null)return;var v=Math.round((w0+2*g[1]*(ev.clientX-x))/(size*(face==='sans'?.5:.42)));hold(function(){wide=Math.max(20,Math.min(ALL,v))})});e.addEventListener('pointerup',function(){x=null;keep()});e.addEventListener('pointercancel',function(){x=null})});
function sheet(yes){$('aa').hidden=!yes;if(yes){fit();lists();if(App.get('talk.off')!=='1')App.models();if(App.ears()&&App.get('talk.off')!=='1')App.voices(tongue())}}
function print1(n){ // not before all of it is set
 if(!doc)return;if(!n)leave();n=n||1;each(P.querySelectorAll('.tx,pre[data-lang]'),set);var more=n<25&&P.querySelectorAll('.tx:not(.k),pre[data-lang]:not(.k)').length;W.setTimeout(function(){if(more)print1(n+1);else if(doc)App.print(doc.title||doc.name)},more?120:300)}

// ---- hands
on2('b-side',function(){panel(!shown1())});on2('s-x',function(){panel(false)});on2('pin',function(){pinned=!pinned;App.set('pin',pinned?'1':'');panel(true)});on2('veil',function(){panel(false)});on2('t-files',function(){tab='files';side()});on2('t-heads',function(){tab='heads';side()});on2('t-old',function(){tab='old';side()});$('q').addEventListener('input',seek);
on2('w-o',function(){order=order==='new'?'':'new';App.set('order',order);reveal=true;side()});on2('s-open',function(){menu('Open',[['A file',function(){leave();App.pick()}],['A folder',function(){App.pickFolder()}]])});on2('w-m',function(){menu(list.name,[['New folder',function(){newDir('')}],['Close all folders',function(){tree.p={};each(list.dirs||[],function(d){tree.p[d]=0});App.set('tree',JSON.stringify(tree));side()}]])});on2('h-in',function(){tab='files';panel(true)});
$('list').addEventListener('scroll',function(){var l=$('list');if(drawn<rows.length&&l.scrollTop+l.clientHeight*3>l.scrollHeight)more1(80)},{passive:true});
$('side').addEventListener('click',function(ev){if(!$('box').hidden&&!$('box').contains(ev.target)){ev.stopPropagation();ev.preventDefault();shutBox()}},true);
$('side').addEventListener('keydown',function(ev){ // up and down in the list, and from the search into it
 var d=ev.key==='ArrowDown'?1:ev.key==='ArrowUp'?-1:0,l=[].slice.call($('list').querySelectorAll('.nm')),i=l.indexOf(D.activeElement);if(ev.altKey||!$('box').hidden)return;
 if(ev.key==='Enter'&&ev.target===$('q')&&l[0]){ev.preventDefault();l[0].click()}else if(d&&(i>=0||ev.target===$('q'))){ev.preventDefault();i+=d;if(i<0)$('q').focus();else if(l[i])l[i].focus();else more1(80)}});
on2('b-find',function(){find($('find').hidden)});on2('f-x',function(){find(false)});on2('f-up',function(){turn(-1)});on2('f-down',function(){turn(1)});$('fi').addEventListener('input',look);
$('fi').addEventListener('keydown',function(ev){if(ev.key==='Enter'){ev.preventDefault();turn(ev.shiftKey?-1:1)}});
on2('b-aa',function(){sheet($('aa').hidden)});$('main').addEventListener('click',function(ev){if(!$('aa').hidden&&!$('b-aa').contains(ev.target))sheet(false)},true);
on2('pen',function(){write(!writing);if(writing&&!ed)say('Tap a piece to write in it.')});on2('sv',save);
on2('h-file',function(){leave();App.pick()});on2('h-folder',function(){App.pickFolder()});each(['s-new','h-new'],function(i){on2(i,new1)});
W.addEventListener('scroll',function(){
 var y=W.pageYOffset||0;flag('far',y>8);if($('find').hidden&&Math.abs(y-lastY)>12){flag('away',y>lastY&&y>80);lastY=y}
 W.clearTimeout(resting);resting=W.setTimeout(mark,350)},{passive:true});
function mark(){var e=doc&&top1();if(e&&e.b)App.seen((W.pageYOffset||0)<20?0:e.b[1])}
W.addEventListener('resize',function(){var k=has('dock')||has('panel');hold(function(){});var d=pinned&&W.innerWidth>=900;if(d!==has('dock')&&(k||d&&App.get('dock')))panel(d);if(ed)seen();else if(talk)see(talk.parts.length?talk.parts[Math.max(0,Math.min(talk.at,talk.parts.length-1))].e:P.querySelectorAll('.in')[0])});
D.addEventListener('visibilitychange',function(){if(D.hidden){sync();mark()}});
D.addEventListener('keydown',function(ev){
 var c=ev.ctrlKey||ev.metaKey,k=ev.key,f=true;held=ev.shiftKey;
 if(k==='Escape')f=goBack();
 else if(c&&/^[zy]$/i.test(k)&&/^(INPUT|TEXTAREA)$/.test(ev.target.tagName)&&ev.target.type!=='range'&&!(ed&&ev.target===ed.t))f=false;
 else if(talk&&c&&/^[zyeb\/]$/.test(k))f=false;else if(c&&k==='k'){if(talk)$('k-q').focus();else begin(chosen()||picked1())}else if(talk&&chat&&c&&k==='m')mute(!muted);
 else if(ev.altKey&&k==='ArrowDown'&&doc&&doc.next)go(doc.next[0]);else if(ev.altKey&&k==='ArrowUp'&&doc&&doc.prev)go(doc.prev[0]);
 else if(ev.altKey&&(k==='ArrowLeft'||k==='ArrowRight')){hold(function(){wide=Math.max(20,Math.min(ALL,wide+(k==='ArrowLeft'?-4:4)))});keep()}
 else if(!c)f=false;
 else if(k==='s')save();else if(k==='F'){tab='files';if(!shown1())panel(true);else side();$('q').focus();$('q').select()}else if(k==='f')find(true);else if(k==='o')App.pick();else if(k==='n')new1();else if(k==='e')write(!writing);else if(k==='/')code();else if(k==='p')print1();else if(k==='\\')panel(!shown1());
 else if(k==='='||k==='+'||k==='-'){hold(function(){size=Math.max(13,Math.min(44,size+(k==='-'?-1:1)))});keep()}
 else if(k==='z'&&!(ed&&ed.t.value!==ed.old))back(!ev.shiftKey);else if(k==='y')back(false);else f=false;
 if(f)ev.preventDefault()});
function goBack(){ // what Back closes first; false: nothing left to close here
 if(!$('box').hidden)shutBox();else if(!$('aa').hidden)sheet(false);else if($('q').value&&$('side').contains(D.activeElement)){$('q').value='';seek()}else if(!$('find').hidden)find(false);else if(has('panel'))panel(false);else if(talk)end(false);else if(ed)leave();else if(writing)write(false);else return false;return true}

// ---- what Java has to say
W.on=function(what,x){
 if(what==='opened')show(true);
 else if(what==='followed'){if(ed)leave();if(talk)moved();list=call('files');show(false);if(shown1()&&tab==='files')side()}
 else if(what==='talk')answer(x);else if(what==='ear')heard(x);else if(what==='spoke'){if(x.n===speaking){speaking=0;listen();signs()}}else if(what==='account')account(x);else if(what==='mark')marked();else if(what==='models')lists();else if(what==='voices'){mouths[x.lang]=x.all;mouth()}
 else if(what==='home')home();
 else if(what==='night')colours();
 else if(what==='files'){var n=list&&list.files.length,r=doc&&call('around');list=call('files');reading=false;shelf();
  if(r){if(!ed&&(r.path!==doc.path||n!==list.files.length))show(false);else{doc.path=r.path;doc.prev=r.prev;doc.next=r.next;ends()}}
  if(shown1()&&tab==='files')side()}
 else if(what==='found'){if(x.n===seeking&&found){found.l=found.l.concat(x.l);found.done=x.done;if(tab==='files'&&shown1())side()}}
 else if(what==='made'){if(x.slice(-1)==='/'){fold(x,true);for(x=dir1(x);x;x=dir1(x))fold(x,true)}else if(!has('dock'))panel(false)}
 else if(what==='renamed'){if($('q').value)seek();if(doc&&!ed)draw(call('page',false));else if(doc)bar()}
 else if(what==='deleted'){if($('q').value&&!x[2])seek();say(x[2]?x[1]+' could not be brought back: '+x[2]:'Deleted '+x[1],[['Bring it back',function(){leave();App.restore(x[0])}]],true)}
 else if(what==='saved'){list=call('files');if(shown1()&&tab==='files')side();if(ed)sync();if(doc&&!ed)draw(call('page',false));else if(doc){doc.dirty=call('around').dirty;bar()}say('Saved')}
 else if(what==='conflict'){if(doc)ask('This file was changed by something else.',[['Keep mine',function(){leave();App.save(true)}],['Take the other',function(){ed=null;flag('open',false);App.reload()}],['Save mine as a copy',function(){leave();App.create(doc.name)}]])}
 else if(what==='copy'){if(doc)ask('This file cannot be written to. Your changes are kept inside Inkwell.',[['Save a copy',function(){leave();App.create(x)}]])}
 else if(what==='problem'){goal='';if(reading){reading=false;if(shown1()&&tab==='files')side()}say(x,null,true);if(!doc)home()}
 else if(what==='folder'){list=call('files');reading=true;$('q').value='';found=null;tab='files';panel(true)}
 else if(what==='leaving'){sync();mark()}};
theme=App.get('theme')||'auto';face=App.get('face')||'serif';flag('sans',face==='sans');colours();alone();if(pinned&&App.get('dock')&&W.innerWidth>=900)panel(true);App.ready();
