// A small stand-in for the browser, in the old JavaScript that mutool runs: enough to use the real page with the real Core behind it.
var FIFO=scriptArgs[0],W0=+scriptArgs[1]||1200,H0=+scriptArgs[2]||800,window={},TIMERS=[],LAST=0,ACTIVE=null,BAD=0;
function rpc(){var a=[].slice.call(arguments).map(function(x){return encodeURIComponent(String(x))});print('@@'+a.join('\t'));readFile(FIFO);return read(FIFO+'.txt')}
function un(s){return s.replace(/&lt;/g,'<').replace(/&gt;/g,'>').replace(/&quot;/g,'"').replace(/&amp;/g,'&')}
function esc(s){return s.replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;').replace(/"/g,'&quot;')}
var VOID=/^(area|base|br|col|hr|img|input|link|meta|use|path|circle)$/;
function Nd(type,tag){this.nodeType=type;this.tagName=tag?tag.toUpperCase():undefined;this.tag=tag;this.childNodes=[];this.parentNode=null;this.attr={};this.ons={};this.data='';this.st={};this.text1='';this.selectionStart=this.selectionEnd=0;
 var me=this;this.style=this.st;this.st.setProperty=function(k,v){me.st[k]=v}}
function classWords(e){return (e.attr['class']||'').split(/\s+/).filter(function(x){return x})}
Nd.prototype={
 setAttribute:function(k,v){this.attr[k]=String(v)},getAttribute:function(k){return k in this.attr?this.attr[k]:null},
 addEventListener:function(k,f,first){if(first===true)k='^'+k;(this.ons[k]=this.ons[k]||[]).push(f)},
 fire:function(k,ev){ev=ev||{};ev.type=k;ev.target=ev.target||this;ev.stopped=false;ev.preventDefault=function(){ev.stopped=true};ev.stopPropagation=function(){ev.end=true};var n=this,up=[],i;while(n){up.push(n);n=n.parentNode}for(i=up.length-1;i>=0&&!ev.end;i--)(up[i].ons['^'+k]||[]).slice().forEach(function(f){f(ev)});for(i=0;i<up.length&&!ev.end;i++)(up[i].ons[k]||[]).slice().forEach(function(f){f(ev)});return ev},
 getContext:function(){var ink='#000000';return{get fillStyle(){return ink},set fillStyle(c){var k={white:'#ffffff',lightblue:'#add8e6',navy:'#000080',purple:'#800080',transparent:'rgba(0, 0, 0, 0)'}[String(c).toLowerCase()];if(k||/^#[0-9a-f]{6}$/.test(c))ink=k||c},measureText:function(t){return{width:t.length*(parseFloat((/([\d.]+)px/.exec(this.font)||[0,16])[1]))*.45}}}},
 dispatchEvent:function(ev){this.fire(ev.type)},
 click:function(){this.fire('click')},cloneNode:function(){var n=new Nd(this.nodeType,this.tag),k;n.data=this.data;for(k in this.attr)n.attr[k]=this.attr[k];this.childNodes.forEach(function(c){n.appendChild(c.cloneNode())});return n},
 cut:function(){var p=this.parentNode;if(!p)return;p.childNodes.splice(p.childNodes.indexOf(this),1);this.parentNode=null;var n=ACTIVE;while(n&&n!==this)n=n.parentNode;if(n)ACTIVE=null},
 appendChild:function(e){return this.insertBefore(e,null)},
 insertBefore:function(e,at){var me=this;if(e.nodeType===11){e.childNodes.slice().forEach(function(c){me.insertBefore(c,at)});return e}if(e===at)return e;e.cut();var i=at?this.childNodes.indexOf(at):this.childNodes.length;if(i<0)throw new Error('insertBefore: not a child');this.childNodes.splice(i,0,e);e.parentNode=this;if(e.tag==='script'&&e.src)SCRIPTS.push(e);return e},
 removeChild:function(e){if(e.parentNode!==this)throw new Error('removeChild: not a child');e.cut();return e},
 contains:function(e){while(e&&e!==this)e=e.parentNode;return !!e},
 is:function(sel){var m=/^([a-z0-9]*)((?:\.[\w-]+|\[[\w-]+\]|:not\([^)]*\))*)$/.exec(sel),me=this;if(!m)throw new Error('selector '+sel);if(this.nodeType!==1||m[1]&&m[1]!==this.tag)return false;
  return (m[2].match(/\.[\w-]+|\[[\w-]+\]|:not\([^)]*\)/g)||[]).every(function(p){return p.charAt(0)==='.'?classWords(me).indexOf(p.slice(1))>=0:p.charAt(0)==='['?p.slice(1,-1) in me.attr:!me.is(p.slice(5,-1))})},
 closest:function(sel){var n=this;while(n&&n.nodeType===1){if(n.is(sel))return n;n=n.parentNode}return null},
 all:function(f){this.childNodes.forEach(function(c){f(c);c.all(f)})},
 querySelectorAll:function(sel){var o=[],l=sel.split(',');this.all(function(c){if(c.nodeType===1&&l.some(function(s){return c.is(s)}))o.push(c)});return o},
 focus:function(){ACTIVE=this},select:function(){this.selectionStart=0;this.selectionEnd=this.value.length},setSelectionRange:function(a,b){this.selectionStart=a;this.selectionEnd=b},
 setRangeText:function(s,a,b,how){if(a===undefined){a=this.selectionStart;b=this.selectionEnd}this.text1=this.value.slice(0,a)+s+this.value.slice(b);if(how==='end')this.selectionStart=this.selectionEnd=a+s.length;else this.selectionStart=this.selectionEnd=Math.min(this.selectionStart,this.value.length)},
 height:function(){var s=parseFloat(R0.st['--s'])||21,col=Math.max(5,Math.min((+R0.st['--w']||55),Math.floor((window.innerWidth-(document.body.classList.contains('dock')?330:0)-44)/(s*.42)))),n=0;this.textContent.split('\n\n').forEach(function(p){n+=Math.ceil((p.length+1)/col)});if(this.querySelectorAll('textarea').length)n=2;return (n+.6)*s*1.5},
 getBoundingClientRect:function(){var P=document.getElementById('p'),e=this,y=72-window.pageYOffset,i;if(e===P){var w=Math.min(window.innerWidth-(document.body.classList.contains('dock')?330:0),(+R0.st['--w'])*parseFloat(R0.st['--s'])*.42+44),l=(window.innerWidth-w)/2;return{left:l,right:l+w,top:y,bottom:y+P.tall()}}
  while(e&&e.parentNode!==P)e=e.parentNode;if(!e)return{top:0,bottom:40,left:0,right:0};for(i=0;i<P.childNodes.length;i++){if(P.childNodes[i]===e)return{top:y,bottom:y+e.height(),left:0,right:0};y+=P.childNodes[i].height()}},
 tall:function(){return this.childNodes.reduce(function(a,c){return a+c.height()},0)},
 scrollIntoView:function(){window.scrollBy(0,this.getBoundingClientRect().top)}};
function prop(k,get,put){Object.defineProperty(Nd.prototype,k,{get:get,set:put,configurable:true})}
prop('value',function(){return this.text1},function(v){v=String(v);if(v!==this.text1){this.text1=v;this.selectionStart=this.selectionEnd=v.length}}); // another text puts the caret at its end, as in a browser
prop('children',function(){return this.childNodes.filter(function(c){return c.nodeType===1})});prop('firstChild',function(){return this.childNodes[0]||null});prop('length',function(){return this.data.length});
prop('nextSibling',function(){var p=this.parentNode;return p&&p.childNodes[p.childNodes.indexOf(this)+1]||null});
prop('lastChild',function(){return this.childNodes[this.childNodes.length-1]||null});prop('previousSibling',function(){var p=this.parentNode;return p&&p.childNodes[p.childNodes.indexOf(this)-1]||null});
prop('className',function(){return this.attr['class']||''},function(v){this.attr['class']=v});prop('id',function(){return this.attr.id||''},function(v){this.attr.id=v});
prop('hidden',function(){return 'hidden' in this.attr},function(v){if(v)this.attr.hidden='';else delete this.attr.hidden});
prop('classList',function(){var e=this;return{contains:function(c){return classWords(e).indexOf(c)>=0},add:function(c){if(classWords(e).indexOf(c)<0)e.attr['class']=classWords(e).concat(c).join(' ')},remove:function(c){e.attr['class']=classWords(e).filter(function(x){return x!==c}).join(' ')}}});
prop('textContent',function(){return this.nodeType===3?this.data:this.childNodes.map(function(c){return c.textContent}).join('')},function(t){var e=this;e.childNodes.slice().forEach(function(c){c.cut()});if(t!=='')e.appendChild(text(String(t)))});
prop('innerHTML',function(){return this.childNodes.map(function(c){return c.outerHTML}).join('')},function(h){var e=this;e.childNodes.slice().forEach(function(c){c.cut()});parse(e,h)});
prop('outerHTML',function(){if(this.nodeType===3)return esc(this.data);var a='',k;for(k in this.attr)a+=' '+k+'="'+esc(this.attr[k])+'"';return '<'+this.tag+a+'>'+(VOID.test(this.tag)?'':this.innerHTML+'</'+this.tag+'>')});
function text(s){var t=new Nd(3);t.data=s;return t}
function parse(top,h){ // strict: whatever Core writes must close what it opens. No lastIndex: mutool miscounts it after letters beyond ASCII
 var at=0,i,z,g,m,up=[top],e,a,rest;
 while((i=h.indexOf('<',at))>=0){if(i>at)up[up.length-1].appendChild(text(un(h.slice(at,i))));
  if(h.slice(i,i+4)==='<!--'){at=h.indexOf('-->',i)+3;continue}
  z=h.indexOf('>',i);g=h.slice(i+1,z);at=z+1;if(z<0||g.length>4000&&!/^path/.test(g))throw new Error('a tag without an end: '+g.slice(0,100));
  m=/^(\/?)([a-zA-Z][a-zA-Z0-9]*)/.exec(g);if(!m)throw new Error('not a tag: <'+g.slice(0,80));
  if(m[1]){e=up.pop();if(e.tag!==m[2].toLowerCase())throw new Error('</'+m[2]+'> closes <'+e.tag+'> in '+h.slice(Math.max(0,i-120),i+20));continue}
  e=new Nd(1,m[2].toLowerCase());rest=g.slice(m[0].length);
  while(a=/^\s+([\w:-]+)(=?)/.exec(rest)){if(a[1] in e.attr)throw new Error('twice: '+a[1]);rest=rest.slice(a[0].length);z='';
   if(a[2]){if(rest.charAt(0)==='"'){z=rest.slice(1,rest.indexOf('"',1));rest=rest.slice(z.length+2)}else{z=/^[^\s"\/]+/.exec(rest)[0];rest=rest.slice(z.length)}}e.attr[a[1]]=un(z)}
  if(!/^\s*\/?$/.test(rest))throw new Error('odd attributes: <'+g.slice(0,200));if('value' in e.attr)e.value=e.attr.value;
  up[up.length-1].appendChild(e);if(rest.indexOf('/')<0&&!VOID.test(e.tag))up.push(e)}
 if(at<h.length)up[up.length-1].appendChild(text(un(h.slice(at))));if(up.length>1&&top.tag!=='#')throw new Error('<'+up.pop().tag+'> is not closed in '+h.slice(0,200))}
var SCRIPTS=[],document=new Nd(9,'#');parse(document,rpc('html').replace(/^<!doctype[^>]*>/i,'').replace(/<html[^>]*><meta/,'<head><meta').replace('<body>','</head><body>').replace('</body></html>','</body>'));
document.head=document.querySelectorAll('head')[0];document.body=document.querySelectorAll('body')[0];var R0=document.documentElement=new Nd(1,'html');
document.getElementById=function(i){var r=null;document.all(function(c){if(!r&&c.attr.id===i)r=c});return r};document.createElement=function(t){return new Nd(1,t)};
document.createTreeWalker=function(e){var l=[],i=-1;e.all(function(c){if(c.nodeType===3)l.push(c)});return{nextNode:function(){return l[++i]||null}}};
document.createRange=function(){return{setStart:function(n,o){if(n.nodeType!==3||o>n.data.length)throw new Error('range');this.s=[n,o]},setEnd:function(n,o){if(n.nodeType!==3||o>n.data.length)throw new Error('range');this.e=[n,o]},getBoundingClientRect:function(){return this.s[0].parentNode.getBoundingClientRect()},
 toString:function(){if(this.s[0]===this.e[0])return this.s[0].data.slice(this.s[1],this.e[1]);var on=false,o='',me=this,top=this.s[0];while(top.parentNode)top=top.parentNode;top.all(function(c){if(c.nodeType!==3)return;if(c===me.s[0]){on=true;o+=c.data.slice(me.s[1])}else if(c===me.e[0]){on=false;o+=c.data.slice(0,me.e[1])}else if(on)o+=c.data});return o}}};
document.caretRangeFromPoint=function(){return document.at?{startContainer:document.at[0],startOffset:document.at[1]}:null};
window.innerWidth=W0;window.innerHeight=H0;window.pageYOffset=0;window.Event=Event;
window.scrollTo=function(x,y){window.pageYOffset=Math.max(0,y);wfire('scroll')};window.scrollBy=function(x,y){window.scrollTo(0,window.pageYOffset+y)};window.ons={};window.addEventListener=function(k,f){(window.ons[k]=window.ons[k]||[]).push(f)};function wfire(k){(window.ons[k]||[]).forEach(function(f){f({})})}
window.setTimeout=function(f,ms){f={f:f,id:++LAST};TIMERS.push(f);return LAST};window.clearTimeout=function(i){TIMERS=TIMERS.filter(function(f){return f.id!==i})};window.getSelection=function(){return window.SEL||''};
// marks words on the page, from one text to another, as a finger would
function marks(a,i,z,j){window.SEL={rangeCount:1,isCollapsed:false,toString:function(){return 'marked'},removeAllRanges:function(){unmark()},getRangeAt:function(){return{startContainer:a,startOffset:i,endContainer:z,endOffset:j,cloneRange:function(){return this},
 cloneContents:function(){var f=new Nd(11),on=false,top=a;while(top.parentNode&&!(top.id==='p'))top=top.parentNode;var many=top.childNodes.filter(function(c){return holds(c,a)})[0]!==top.childNodes.filter(function(c){return holds(c,z)})[0];
  top.childNodes.forEach(function(c){if(holds(c,a))on=true;if(on){var k=c.cloneNode(),l=[],m=[];c.all(function(x){l.push(x)});k.all(function(x){m.push(x)});l.forEach(function(x,n){if(x===z)m[n].data=m[n].data.slice(0,j);if(x===a)m[n].data=m[n].data.slice(i);if(x.nodeType===3&&!many&&(l.indexOf(x)<l.indexOf(a)||l.indexOf(x)>l.indexOf(z)))m[n].data=''});f.appendChild(k)}if(holds(c,z))on=false});return f}}}};document.fire('selectionchange')}
function holds(e,n){while(n&&n!==e)n=n.parentNode;return !!n}
function unmark(){window.SEL='';document.fire('selectionchange')}
function Event(t){this.type=t}
var LOADED=[];
function tick(){var i,t;for(i=0;i<6;i++){t=TIMERS;TIMERS=[];t.forEach(function(x){x.f()});t=SCRIPTS;SCRIPTS=[];t.forEach(function(s){if(LOADED.indexOf(s.src)>=0)throw new Error('loaded twice: '+s.src);LOADED.push(s.src);
 if(/katex/.test(s.src))window.katex={renderToString:function(x,o){if(/\\bad/.test(x))throw new Error('bad');return '<span class="katex'+(o.displayMode?' wide':'')+'"><span class="katex-mathml">'+esc(x)+'</span><span class="katex-html">['+esc(x)+']</span></span>'}};
 if(/diagram/.test(s.src))LOAD(scriptArgs[3]+'/assets/diagram.js');
 if(/highlight/.test(s.src))window.hljs={getLanguage:function(l){return l==='python'},highlight:function(x){return{value:'<span class="hljs-keyword">'+esc(x)+'</span>'}}};s.onload()});pump()}}
function pump(){var l=rpc('events');if(l)l.split('\n').forEach(function(x){var i=x.indexOf('\t');window.on(x.slice(0,i),JSON.parse(x.slice(i+1)))})}
var App={};rpc('names').split(' ').forEach(function(n){App[n]=function(){var r=rpc.apply(null,['call',n].concat([].slice.call(arguments)));if(r.slice(0,2)==='!!')throw new Error('App.'+n+': '+r);return r.charAt(0)==='='?r.slice(1):r==='true'}});
App.tall=function(){return window.TALL||window.innerHeight};
function ok(name,x,more){if(!x)BAD++;print((x?'ok    ':'FAIL  ')+name+(x||more===undefined?'':'   got: '+JSON.stringify(more).slice(0,400)))}
var id=function(i){return document.getElementById(i)},page=function(){return id('p')};
function piece1(s){return page().children.filter(function(e){return e.textContent.indexOf(s)>=0})[0]||null}
function area(){var l=page().querySelectorAll('textarea');if(l.length>1)throw new Error('two open pieces');return l[0]||null}
function leaf(e,s){var r=null;e.all(function(c){if(!r&&c.nodeType===3&&c.data.indexOf(s)>=0)r=c});return r}
function tap(e,s,off){if(!e)throw new Error('nothing to tap');var n=s?leaf(e,s):null;document.at=n?[n,n.data.indexOf(s)+(off||0)]:null;(n?n.parentNode:e).fire('click',{clientX:5,clientY:5})}
function typ(s){var t=area();t.setRangeText(s,t.selectionStart,t.selectionEnd,'end');t.fire('input')}
function key(k,o){var ev={key:k},t=ACTIVE&&page().contains(ACTIVE)?ACTIVE:document.body,x;for(x in o||{})ev[x]=o[x];return t.fire('keydown',ev)}
function shown(){return page().children.map(function(e){return e.textContent}).join(' | ')}
function file(){return rpc('file')}
function same(name){ // piece by piece: long pages at once are too much for mutool
 var f=rpc('fresh').split('\u0001'),c=page().children,i,a,b;if(f.length===1&&!f[0])f=[];
 if(c.length!==f.length){ok(name+': as many pieces as in the file',false,[c.length,f.length]);return false}
 for(i=0;i<f.length;i++){a=c[i].outerHTML;b=f[i];if(a!==b&&(a=norm(a))!==(b=norm(b))){ok(name+': the page is what the file says',false,{page:a,file:b});return false}}
 ok(name+': the page is what the file says',true);return true}
function norm(h){var d=new Nd(1,'div');parse(d,h);d.querySelectorAll('.dg,.why').forEach(function(e){e.parentNode.removeChild(e)});d.querySelectorAll('pre').forEach(function(e){e.classList.remove('drawn');e.classList.remove('box')});d.querySelectorAll('.tx,pre[data-lang]').forEach(function(e){var m=e.querySelectorAll('.katex-mathml');e.textContent=m.length?m[0].textContent:e.textContent;e.classList.remove('k')});return d.innerHTML.replace(/ class="[a-z]"/g,'').replace(/data-l="\d+"/g,'')}

