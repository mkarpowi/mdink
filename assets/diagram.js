/* Diagrams that are written as text, in Mermaid's way, drawn in the type and the colours of the page.
   Diagram(text, how) gives {svg, w, h, kind}, or throws an Error with .line, or with .other for a kind that is not drawn here.
   how.wide: for what width it is laid out; how.size(text, bold, italic, px): how wide words are; how.math(html): {html, w, h} of a label with formulas;
   how.hex(colour): the same as #rrggbb, or null if there is no such colour. */
(function(W){
var how,FS=16,LH=1.24;
function each(l,f){for(var i=0;i<l.length;i++)f(l[i],i)}
function esc(s){return String(s).replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;').replace(/"/g,'&quot;')}
function r1(x){return String(Math.round(x*10)/10)}
function oops(m,line){var e=new Error(m);e.line=line;throw e}
function by(l,key){return l.map(function(v,i){return[key(v,i),i,v]}).sort(function(a,b){return a[0]-b[0]||a[1]-b[1]}).map(function(x){return x[2]})}
function sum(l,f){var s=0;each(l,function(x){s+=f(x)});return s}
function most(l,f,z){each(l,function(x){z=Math.max(z,f(x))});return z}

// ---- words: broken into lines of about the same length
var SUMS=/(\$\$[^$\n]+\$\$|\$(?!\s)[^$\n]*[^\s$]\$(?!\d))/; // a formula, as in the text around it: \u201cfrom $5 to $10\u201d is none
var NAMED={quot:'"',amp:'&',lt:'<',gt:'>',nbsp:'\u00a0',apos:"'",hash:'#',colon:':',semi:';',infin:'\u221e',larr:'\u2190',rarr:'\u2192'};
function plain(s){
 return s.replace(/[#&](#?\w+);/g,function(a,n){n=n.replace('#','');return NAMED[n]||(/^\d+$/.test(n)?String.fromCharCode(+n):a)}).replace(/<br\s*\/?>|\\n/gi,'\n').replace(/<\/?(?:u|sub|sup|small|span|code|p|div|font|center)(?:\s+[\w-]+=[^>]*)?>/gi,'')}
function size(t,b,i,px){return how.size(t,b,i,px)}
function label(s,max,px,bold){
 px=px||FS;max=max||180;s=plain(String(s==null?'':s).trim());var md=/^`[\s\S]*`$/.test(s),lines=[],w=0,m;if(md)s=s.slice(1,-1);
 if(SUMS.test(s)&&how.math){m=how.math(s,max,px,bold);if(m)return{html:m.html,w:m.w,h:m.h,px:px,bold:bold,lines:[]}}
 each(s.split('\n'),function(p){
  var words=[],b=!!bold,i=false,gap=false,re=md?/(\*\*|__|\*|_(?=\S)|<\/?(?:b|strong|i|em)>|\s+)/i:/(<\/?(?:b|strong|i|em)>|\s+)/i,sp=size('\u00a0',false,false,px);
  each(p.split(re),function(t){if(!t)return;if(/^\s+$/.test(t)){gap=true;return}if(md&&(t==='**'||t==='__')){b=!b;return}if(md&&(t==='*'||t==='_')){i=!i;return}
   if(/^<(\/?)(b|strong|i|em)>$/i.test(t)){if(/b|strong/i.test(t.replace(/[<\/>]/g,'')))b=t.charAt(1)!=='/'||!!bold;else i=t.charAt(1)!=='/';return}
   words.push({t:t,b:b,i:i,w:size(t,b,i,px),gap:gap&&words.length>0});gap=false});
  function wrap(max){var l=[],c=null;each(words,function(x){if(c&&x.gap&&c.w+sp+x.w>max)c=null;if(!c)l.push(c={w:0,x:[]});c.w+=(x.gap&&c.x.length?sp:0)+x.w;c.x.push(x)});return l}
  var l=wrap(max),n=l.length,lo=0,hi=max,k,m;if(n>1){for(k=0;k<8;k++){m=(lo+hi)/2;if(wrap(m).length>n)lo=m;else hi=m}l=wrap(hi)}
  if(!l.length)l=[{w:0,x:[]}];each(l,function(c){w=Math.max(w,c.w);lines.push(c.x)})});
 return{lines:lines,w:w,h:lines.length*px*LH,px:px,bold:bold}}
function words(l,x,y,cls,at,col){ // at: 0 in the middle of x, 1 to the right of it. y: the middle
 if(l.html!=null)return'<foreignObject x="'+r1(at?x:x-l.w/2)+'" y="'+r1(y-l.h/2)+'" width="'+r1(l.w+1)+'" height="'+r1(l.h+1)+'"><div xmlns="http://www.w3.org/1999/xhtml" class="dm" style="font-size:'+l.px+'px'+(col?';color:'+col:'')+'">'+l.html+'</div></foreignObject>';
 var o='';each(l.lines,function(c,i){if(!c.length)return;
  o+='<text class="'+(cls||'t')+'" x="'+r1(x)+'" y="'+r1(y-l.h/2+(i+.5)*l.px*LH+l.px*.31)+'" font-size="'+l.px+'"'+(at?'':' text-anchor="middle"')+(col?' style="fill:'+col+'"':'')+'>';
  var k=0,t,z;while(k<c.length){z=c[k];t='';do{t+=(c[k].gap&&k?' ':'')+c[k].t;k++}while(k<c.length&&c[k].b===z.b&&c[k].i===z.i);t=esc(t);o+=z.b||z.i?'<tspan'+(z.b?' font-weight="700"':'')+(z.i?' font-style="italic"':'')+'>'+t+'</tspan>':t}
  o+='</text>'});return o}

// ---- shapes, around 0,0
function poly(p,r){ // a polygon with soft corners
 var n=p.length,o='';each(p,function(b,i){var a=p[(i+n-1)%n],c=p[(i+1)%n],u=Math.sqrt((a[0]-b[0])*(a[0]-b[0])+(a[1]-b[1])*(a[1]-b[1]))||1,v=Math.sqrt((c[0]-b[0])*(c[0]-b[0])+(c[1]-b[1])*(c[1]-b[1]))||1,q=Math.min(r,u/2),s=Math.min(r,v/2);
  o+=(i?'L':'M')+r1(b[0]+(a[0]-b[0])*q/u)+' '+r1(b[1]+(a[1]-b[1])*q/u)+'Q'+r1(b[0])+' '+r1(b[1])+' '+r1(b[0]+(c[0]-b[0])*s/v)+' '+r1(b[1]+(c[1]-b[1])*s/v)});return o+'Z'}
function rect(w,h){return[[-w/2,-h/2],[w/2,-h/2],[w/2,h/2],[-w/2,h/2]]}
function arc(cx,cy,rx,ry,a,z,first){ // in pieces of a quarter at most
 var n=Math.max(1,Math.ceil(Math.abs(z-a)/1.58)),d=(z-a)/n,k=4/3*Math.tan(d/4),o=first?first+r1(cx+rx*Math.cos(a))+' '+r1(cy+ry*Math.sin(a)):'',i,b;
 for(i=0;i<n;i++){b=a+d;o+='C'+r1(cx+rx*(Math.cos(a)-k*Math.sin(a)))+' '+r1(cy+ry*(Math.sin(a)+k*Math.cos(a)))+' '+r1(cx+rx*(Math.cos(b)+k*Math.sin(b)))+' '+r1(cy+ry*(Math.sin(b)-k*Math.cos(b)))+' '+r1(cx+rx*Math.cos(b))+' '+r1(cy+ry*Math.sin(b));a=b}return o}
function oval(rx,ry){return arc(0,0,rx,ry,0,2*Math.PI,'M')+'Z'}
function ring(rx,ry){var l=[],i;for(i=0;i<36;i++)l.push([rx*Math.cos(i*Math.PI/18),ry*Math.sin(i*Math.PI/18)]);return l}
var PI=Math.PI;
function shape(kind,l){ // its size, its outline as a path and as points, how much of a side lines may start from
 var w=l.w+30,h=l.h+20,s,d,p,x='',k=.72,c='n',ty=0;
 if(kind==='round'){p=rect(w,h);d=poly(p,13)}
 else if(kind==='stadium'){w=l.w+h*.95;p=rect(w,h);d=poly(p,h/2);c='n s';k=.5}
 else if(kind==='sub'){w+=16;p=rect(w,h);d=poly(p,5);x='M'+r1(-w/2+8)+' '+r1(-h/2)+'V'+r1(h/2)+'M'+r1(w/2-8)+' '+r1(-h/2)+'V'+r1(h/2)}
 else if(kind==='cyl'){h+=18;s=7;p=rect(w,h);d='M'+r1(-w/2)+' '+r1(-h/2+s)+arc(0,-h/2+s,w/2,s,PI,2*PI)+'V'+r1(h/2-s)+arc(0,h/2-s,w/2,s,0,PI)+'Z';x=arc(0,-h/2+s,w/2,s,PI,0,'M');ty=5}
 else if(kind==='circle'||kind==='ring'){s=Math.sqrt(l.w*l.w+l.h*l.h)+16+(kind==='ring'?10:0);w=h=Math.max(36,s);p=ring(w/2,h/2);d=oval(w/2,h/2);if(kind==='ring')x=oval(w/2-5,h/2-5);k=.5;c='n s'}
 else if(kind==='diamond'){h=l.h*2.1+20;w=(l.w+14)/(1-l.h/h);p=[[0,-h/2],[w/2,0],[0,h/2],[-w/2,0]];d=poly(p,7);k=.46;c='n q'}
 else if(kind==='hex'){s=h*.3;w+=s*1.4;p=[[-w/2+s,-h/2],[w/2-s,-h/2],[w/2,0],[w/2-s,h/2],[-w/2+s,h/2],[-w/2,0]];d=poly(p,6)}
 else if(kind==='leanr'||kind==='leanl'){s=h*.36;w+=s*1.3;p=[[-w/2+s,-h/2],[w/2,-h/2],[w/2-s,h/2],[-w/2,h/2]];if(kind==='leanl')p=p.map(function(q){return[-q[0],q[1]]}).reverse();d=poly(p,5)}
 else if(kind==='trap'||kind==='trapi'){s=h*.4;w+=s*1.6;p=[[-w/2+s,-h/2],[w/2-s,-h/2],[w/2,h/2],[-w/2,h/2]];if(kind==='trapi')p=p.map(function(q){return[q[0],-q[1]]}).reverse();d=poly(p,5)}
 else if(kind==='flag'){s=h*.3;w+=s;p=[[-w/2,-h/2],[w/2,-h/2],[w/2,h/2],[-w/2,h/2],[-w/2+s,0]];d=poly(p,4)}
 else if(kind==='text'){w=l.w+8;h=l.h+6;p=rect(w,h);d=''}
 else if(kind==='bar'){w=84;h=7;p=rect(w,h);d=poly(p,3);c='k';k=.85}
 else if(kind==='start'){w=h=18;p=ring(9,9);d=oval(9,9);c='k';k=0}
 else if(kind==='end'){w=h=22;p=ring(11,11);d=oval(11,11);x='*';k=0}
 else if(kind==='choice'){w=h=30;p=[[0,-15],[15,0],[0,15],[-15,0]];d=poly(p,4);c='n q';k=.3}
 else if(kind==='note'){p=rect(w,h);d=poly(p,3);c='note'}
 else{p=rect(w,h);d=poly(p,6)}
 return{w:w,h:h,pts:p,d:d,x:x,k:k,c:c,ty:ty}}
function css(s){ // colours that were given by hand
 var o={};each(String(s||'').split(/[,;]/),function(x){var m=/^\s*(fill|stroke|stroke-width|stroke-dasharray|color|opacity|font-weight)\s*:\s*([#\w\s.%()-]+?)\s*(?:!important)?\s*$/i.exec(x);if(m&&!/url|expression/i.test(m[2]))o[m[1].toLowerCase()]=m[2]});return o}
function hex(c){return c&&how.hex?how.hex(c):null}
function dark(c){var re=/^#([0-9a-f]{3}|[0-9a-f]{6})$/i,m=re.exec(c||'')||re.exec(hex(c)||''),x;if(!m)return null;x=m[1];if(x.length===3)x=x.replace(/./g,'$&$&');return parseInt(x.slice(0,2),16)*.3+parseInt(x.slice(2,4),16)*.59+parseInt(x.slice(4),16)*.11<140}
function given(o){var s='';each(['fill','stroke','stroke-width','stroke-dasharray','opacity'],function(k){if(o[k])s+=k+':'+o[k]+';'});return s?' style="'+esc(s)+'"':''}
function node(kind,l,o){ // what is laid out: its size, its outline, and how to draw it at a place
 var s=shape(kind,l),ink;o=o||{};ink=o.color?esc(o.color):o.fill&&dark(o.fill)!==null?dark(o.fill)?'#fff':'#1f1b16':'';
 s.draw=function(x,y){return'<g transform="translate('+r1(x)+' '+r1(y)+')">'+(s.d?'<path class="'+s.c+'"'+given(o)+' d="'+s.d+'"/>':'')+(s.x==='*'?'<path class="k" d="'+oval(6,6)+'"/>':s.x?'<path class="i" d="'+s.x+'"/>':'')+(l.w?words(l,0,s.ty,s.c==='note'?'t':'t',0,ink):'')+'</g>'};return s}

// ---- the layout: ranks, order in them, places, lines. Everything flows down here; the direction is turned at the end
function flow(N,E,X,lr,room,up,rough){ // rough: only to see how large it would be
 var V=[],A=[],k=1,i,T=[],L=[],C=[],pos=[],U,Dn,maxR,H=[],Y=[];
 function cross(n){return lr?n.h:n.w}
 each(N,function(n){V.push({c:cross(n),m:lr?n.w:n.h,box:n.box==null?-1:n.box,r:0,o:[],i:[],x:0,n:n})});
 each(E,function(e){if(e.lab)k=2;if(e.a===e.b)V[e.a].c+=2*(26+(e.lab?(lr?e.lab.h:e.lab.w)+6:0));else A.push({e:e,u:e.a,v:e.b,len:Math.max(1,e.len||1)})});
 each(A,function(a){a.len*=k;V[a.u].o.push(a)});
 // circles are opened: a line that leads back is turned round while the places are found
 var st=[],fed=[];each(A,function(a){fed[a.v]=1});
 function dfs(u){var q=[[u,0]],t,a;st[u]=1;while(q.length){t=q[q.length-1];a=V[t[0]].o[t[1]++];if(!a){st[t[0]]=2;q.pop()}else if(st[a.v]===1)a.rev=true;else if(!st[a.v]){st[a.v]=1;q.push([a.v,0])}}}
 each(V,function(v,i){if(!fed[i]&&!st[i])dfs(i)});each(V,function(v,i){if(!st[i])dfs(i)});
 each(V,function(v){v.o=[]});each(A,function(a){if(a.rev){var t=a.u;a.u=a.v;a.v=t}V[a.u].o.push(a);V[a.v].i.push(a)});
 function under(b,c){while(c>=0){if(c===b)return true;c=X[c].up}return false}
 function leads(u,v){var q=[u],been={},t;while(q.length){t=q.pop();if(t===v)return true;if(been[t])continue;been[t]=1;each(V[t].o,function(a){q.push(a.v)})}return false}
 function rim(b,i,down){if(b<0)return[i];var l=[];each(V,function(v,j){if(under(b,v.box)&&!v[down?'o':'i'].some(function(a){return under(b,V[down?a.v:a.u].box)}))l.push(j)});return l.length?l:[i]}
 each(A,function(a){var e=a.e,b=a.rev?e.bb:e.ba,c=a.rev?e.ba:e.bb;if(!(b>=0)&&!(c>=0))return;each(rim(b>=0?b:-1,a.u,true),function(u){each(rim(c>=0?c:-1,a.v,false),function(v){if(u!==v&&!leads(v,u)){var x={u:u,v:v,len:k};V[u].o.push(x);V[v].i.push(x)}})})});
 var need=V.map(function(v){return v.i.length});each(V,function(v,i){if(!need[i])T.push(i)});for(i=0;i<T.length;i++)each(V[T[i]].o,function(a){if(!--need[a.v])T.push(a.v)});
 function low(v){return most(v.i,function(a){return V[a.u].r+a.len},0)}
 function high(v){var z=1e9;each(v.o,function(a){z=Math.min(z,V[a.v].r-a.len)});return z}
 each(T,function(u){V[u].r=low(V[u])});
 function load(){var w=[];each(V,function(v){w[v.r]=(w[v.r]||0)+v.c+30});each(A,function(a){for(var r=V[a.u].r+1;r<V[a.v].r;r++)w[r]=(w[r]||0)+16});return w}
 function tight(w){ // every note as near to its neighbours as it can be; w: and only where there is room
  for(var t=0;t<14;t++)each(t%2?T:T.slice().reverse(),function(u){var v=V[u],h,to=v.r;if(v.o.length>v.i.length){h=high(v);if(h<1e9)to=h}else if(v.i.length>v.o.length)to=low(v);
   if(to!==v.r&&(!w||(w[to]||0)+v.c+30<=room)){if(w){w[v.r]-=v.c+30;w[to]=(w[to]||0)+v.c+30}v.r=to}})}
 tight();
 if(most(load(),function(x){return x||0},0)>room+30){ // wider than the screen: some of it goes further down
  var far=[],was=V.map(function(v){return v.r}),done=[],left=V.length,r,wide,l,open1;each(T.slice().reverse(),function(u){far[u]=most(V[u].o,function(a){return far[a.v]+a.len},0)});
  for(r=0;left;r+=k){open1=0;each(A,function(a){if(done[a.u]&&!done[a.v])open1++});wide=open1*8;
   l=by(T.filter(function(u){return !done[u]&&was[u]<=r&&V[u].i.every(function(a){return done[a.u]&&V[a.u].r+a.len<=r})}),function(u){return -far[u]});
   l=l.filter(function(u,j){if(j&&wide+V[u].c+30>room)return false;wide+=V[u].c+30;return true});each(l,function(u){V[u].r=r;done[u]=1;left--})}
  tight(load())}
 maxR=most(V,function(v){return v.r},0);
 for(r=maxR-maxR%k;r>0;r-=k)if(!V.some(function(v){return v.r===r})&&A.every(function(a){var u=V[a.u].r,v=V[a.v].r;return !(u<r&&v>r)||v-u-a.len>=k}))each(V,function(v){if(v.r>r)v.r-=k});
 r=1e9;each(V,function(v){r=Math.min(r,v.r)});each(V,function(v){v.r-=r});maxR=most(V,function(v){return v.r},0);
 // frames, and from which rank to which they go
 function chain(b){var l=[];while(b>=0){l.push(b);b=X[b].up}return l}
 var lo=[],hi=[];each(V,function(v){each(chain(v.box),function(b){lo[b]=Math.min(lo[b]===undefined?1e9:lo[b],v.r);hi[b]=Math.max(hi[b]||0,v.r)})});
 function home(a,r){var cu=chain(V[a.u].box),cv=chain(V[a.v].box),i;for(i=0;i<cu.length&&cv.indexOf(cu[i])<0;i++)if(r<=hi[cu[i]])return cu[i];for(i=0;i<cv.length&&cu.indexOf(cv[i])<0;i++)if(r>=lo[cv[i]])return cv[i];return i<cv.length?cv[i]:-1}
 var S=[];each(A,function(a){var u=V[a.u],v=V[a.v],bu=a.rev?a.e.bb:a.e.ba,bv=a.rev?a.e.ba:a.e.bb,r0=bu>=0?hi[bu]:u.r,r9=bv>=0?lo[bv]:v.r,mid,r,q;if(r9-r0<2||r0<u.r||r9>v.r){r0=u.r;r9=v.r}mid=a.e.lab?r0+1+2*Math.floor(((r9-r0)/2-1)/2):-1;a.p=[a.u];
  for(r=u.r+1;r<v.r;r++){q=r===mid?a.e.lab:null;V.push({c:q?(lr?q.h:q.w)+10:0,m:q?(lr?q.w+12:q.h+6):0,box:home(a,r),r:r,x:0,line:true,lab:!!q});a.p.push(V.length-1);if(q)a.lab=V.length-1}
  a.p.push(a.v);for(r=1;r<a.p.length;r++)S.push([a.p[r-1],a.p[r],V[a.p[r-1]].line?V[a.p[r]].line?8:2:V[a.p[r]].line?2:1])});
 each(X,function(x,b){for(var r=lo[b];r<=hi[b];r++)if(!V.some(function(v){return v.r===r&&chain(v.box).indexOf(b)>=0}))V.push({c:0,m:0,box:b,r:r,x:0,line:true})});
 U=V.map(function(){return[]});Dn=V.map(function(){return[]});each(S,function(s){Dn[s[0]].push(s[1]);U[s[1]].push(s[0])});
 // the order in every rank: as few crossings as can be found
 for(r=0;r<=maxR;r++)L.push([]);
 var seen=[];function visit(v){var q=[v];while(q.length){v=q.pop();if(seen[v])continue;seen[v]=1;L[V[v].r].push(v);q=q.concat(Dn[v].slice().reverse())}}
 each(by(V.map(function(v,i){return i}),function(i){return V[i].r}),visit);
 function number(r){each(L[r],function(v,i){pos[v]=i})}
 var score=[];function rate(){var s=[],n=[];each(L,function(l){each(l,function(v,i){each(chain(V[v].box),function(b){s[b]=(s[b]||0)+(i+.5)/l.length;n[b]=(n[b]||0)+1})})});score=s.map(function(x,b){return x/n[b]})}
 function group(l,c,key){ // a frame stays together, and frames keep their order from rank to rank
  var units=[],of={};each(l,function(v){var b=V[v].box;if(b===c)b=-1;else while(X[b].up!==c)b=X[b].up;if(b<0)units.push({v:v,b:-1,k:key[v],n:1});else if(of[b]){of[b].k+=key[v];of[b].n++;of[b].l.push(v)}else units.push(of[b]={b:b,k:key[v],n:1,l:[v]})});
  units=by(units,function(u){return u.k/u.n});var f=by(by(units.filter(function(u){return u.b>=0}),function(u){return u.b}),function(u){return score[u.b]}),o=[];
  each(units,function(u){if(u.b<0)o.push(u.v);else{u=f.shift();o=o.concat(group(u.l,u.b,key))}});return o}
 function arrange(r,key){L[r]=X.length?group(L[r],-1,key):by(L[r],function(v){return key[v]});number(r)}
 function crossings(){var n=0;each(L,function(l,r){if(r===maxR)return;var ends=[],m=L[r+1].length,t=[];each(l,function(v){each(by(Dn[v].map(function(q){return pos[q]}),function(x){return x}),function(x){ends.push(x)})});each(ends,function(x,i){for(var j=x+2;j<=m;j+=j&-j)n+=t[j]||0;for(j=x+1;j>0;j-=j&-j)t[j]=(t[j]||0)+1;});
   });return n}
 function pairs(a,b){var n=0;each([U,Dn],function(G){each(G[a],function(p){each(G[b],function(q){if(pos[p]>pos[q])n++;else if(pos[p]<pos[q])n--})})});return n} // more than 0: better the other way round
 function swap(){for(var t=0,on=true;on&&t<8;t++){on=false;each(L,function(l,r){for(var i=0;i+1<l.length;i++)if(V[l[i]].box===V[l[i+1]].box&&pairs(l[i],l[i+1])>0){var x=l[i];l[i]=l[i+1];l[i+1]=x;number(r);on=true}})}}
 each(L,function(l,r){number(r)});rate();if(X.length)each(L,function(l,r){arrange(r,pos.slice())});
 var best=1e9,kept=null,idle=0,t;function look(){var c=crossings();if(c<best){best=c;kept=L.map(function(l){return l.slice()});idle=0}else idle++}
 look();for(t=0;t<(rough?8:24)&&idle<7&&best;t++){(function(down){for(var j=1;j<=maxR;j++){var r=down?j:maxR-j,G=down?U:Dn,key=[],z=L[down?r-1:r+1].length;each(L[r],function(v,i){key[v]=G[v].length?(sum(G[v],function(p){return pos[p]})/G[v].length+.5)/z:(i+.5)/L[r].length});arrange(r,key)}})(t%2===0);
  if(X.length){rate();each(L,function(l,r){arrange(r,pos.slice())})}swap();look()}
 L=kept;each(L,function(l,r){number(r)});
 // places across: lines as straight as they can be, nothing nearer than it should be
 var n0=V.length,x=[],PADL=lr?function(b){return 16+(X[b].t?X[b].t.h+6:0)}:function(){return 16};
 each(L,function(l){var last=null,cur=-1;
  function tok(id,half,ty,b){if(last){var g=ty==='n'&&last.ty==='n'?(last.line&&V[id].line?14:last.line||V[id].line?16:lr?18:28):last.ty==='L'&&ty==='n'?PADL(last.b):last.ty==='L'&&ty==='L'?PADL(last.b)-4:last.ty==='n'&&ty==='R'?16:ty==='R'?12:24;C.push([last.id,id,last.half+half+g])}last={id:id,half:half,ty:ty,b:b,line:ty==='n'&&V[id].line}}
  each(l,function(v){var to=chain(V[v].box),o=[];while(cur>=0&&to.indexOf(cur)<0){tok(n0+2*cur+1,0,'R',cur);cur=X[cur].up}each(to,function(b){if(o.on)return;if(b===cur)o.on=true;else o.unshift(b)});each(o,function(b){tok(n0+2*b,0,'L',b);cur=b});tok(v,V[v].c/2,'n')});
  while(cur>=0){tok(n0+2*cur+1,0,'R',cur);cur=X[cur].up}});
 each(X,function(b,i){S.push([n0+2*i,n0+2*i+1,.06]);if(b.t&&!lr)C.push([n0+2*i,n0+2*i+1,b.t.w+28])});
 (function(){var n=n0+2*X.length,D=[],W2=[],lam=C.map(function(){return 0}),old,z,i,t,go;for(i=0;i<n;i++){x[i]=0;D[i]=.02}
  each(L,function(l){var w=sum(l,function(v){return V[v].c+20}),p=-w/2;each(l,function(v){x[v]=p+V[v].c/2+10;p+=V[v].c+20})});each(X,function(b,i){var a=1e9,q=-1e9;each(V,function(v,j){if(chain(v.box).indexOf(i)>=0){a=Math.min(a,x[j]);q=Math.max(q,x[j])}});x[n0+2*i]=a-20;x[n0+2*i+1]=q+20});
  // three rounds: the first finds the places, the others prefer one bend to many small ones
  for(var round=0;round<(rough?1:3);round++){D=x.map(function(){return .02});each(S,function(s){s[3]=s[2]*(round&&s[0]<n0?14/(Math.abs(x[s[0]]-x[s[1]])+14)*1.6:1);D[s[0]]+=s[3];D[s[1]]+=s[3]});old=x.slice();
  for(t=0;t<(rough?35:round?70:130);t++){z=x.map(function(v,i){return v+(v-old[i])*t/(t+4)});W2=z.map(function(){return 0});each(S,function(s){W2[s[0]]+=s[3]*z[s[1]];W2[s[1]]+=s[3]*z[s[0]]});old=x;x=z.map(function(v,i){return(v+(W2[i])/D[i])/2});
   each(C,function(c,i){x[c[0]]-=lam[i]/D[c[0]];x[c[1]]+=lam[i]/D[c[1]]});
   for(var q=0;q<7;q++)each(C,function(c,i){var g=(c[2]-x[c[1]]+x[c[0]])/(1/D[c[0]]+1/D[c[1]]),m=Math.max(0,lam[i]+g);g=m-lam[i];if(g){lam[i]=m;x[c[0]]-=g/D[c[0]];x[c[1]]+=g/D[c[1]]}});
   go=0;each(x,function(v,i){go=Math.max(go,Math.abs(v-old[i]))});if(t>20&&go<.12)break}}
  var f=x.slice(),b=x.slice();for(t=0,go=true;go&&t<200;t++){go=false;each(C,function(c){if(f[c[1]]<f[c[0]]+c[2]-.01){f[c[1]]=f[c[0]]+c[2];go=true}});for(i=C.length;i--;)if(b[C[i][0]]>b[C[i][1]]-C[i][2]+.01){b[C[i][0]]=b[C[i][1]]-C[i][2];go=true}}
  x=f.map(function(v,i){return(v+b[i])/2})})();
 // places down
 var pre=[],post=[],reach=[],eo=[],ei=[];for(r=0;r<=maxR;r++){H[r]=pre[r]=post[r]=reach[r]=eo[r]=ei[r]=0}
 each(A,function(a){var e=a.e,o=[headLen(e.h0),e.t0],i=[headLen(e.h1),e.t1],t;if(a.rev){t=o;o=i;i=t}function g(q){return Math.max(0,q[0]-8)+(q[1]?lr?q[1].w:16:0)}var u=V[a.u].r,v=V[a.v].r;eo[u]=Math.max(eo[u],g(o));ei[v]=Math.max(ei[v],g(i))});
 function headed(b){return !lr&&X[b].t?X[b].t.h+8:0}
 each(V,function(v){H[v.r]=Math.max(H[v.r],v.m);var a=0,z=0;each(chain(v.box),function(b){if(lo[b]===v.r)a+=14+(up?0:headed(b));if(hi[b]===v.r)z+=14+(up?headed(b):0)});pre[v.r]=Math.max(pre[v.r],a);post[v.r]=Math.max(post[v.r],z)});
 each(S,function(s){if(s[0]<n0)reach[V[s[0]].r]=Math.max(reach[V[s[0]].r],Math.abs(x[s[0]]-x[s[1]]))});
 var y=pre[0];for(r=0;r<=maxR;r++){Y[r]=y+H[r]/2;y+=H[r]+post[r]+(r<maxR?pre[r+1]+(k===2?lr?24:20:lr?50:38)+Math.min(k===2?26:44,Math.max(0,reach[r]-(k===2?50:100))*(k===2?.13:.1))+Math.max(0,eo[r]+ei[r+1]-(k===1?10:0)):0)}
 each(V,function(v,i){v.x=x[i];v.y=Y[v.r]});
 var F=X.map(function(){return null});function frame(b){if(F[b])return F[b];var f=[1e9,1e9,-1e9,-1e9];function add(a,q,c,d){f=[Math.min(f[0],a),Math.min(f[1],q),Math.max(f[2],c),Math.max(f[3],d)]}
  each(V,function(v){if(v.box===b)add(v.x-v.c/2-PADL(b),v.line&&!v.lab?1e9:v.y-v.m/2-14,v.x+v.c/2+16,v.line&&!v.lab?-1e9:v.y+v.m/2+14)});each(X,function(c,i){if(c.up===b){var q=frame(i);add(q[0]-(PADL(b)-4),q[1]-12,q[2]+12,q[3]+12)}});
  if(up)f[3]+=headed(b);else f[1]-=headed(b);if(!lr&&X[b].t){var w=X[b].t.w+28-(f[2]-f[0]);if(w>0){f[0]-=w/2;f[2]+=w/2}}return F[b]=f}
 each(X,function(c,i){frame(i)});
 // the lines: where they leave and arrive, and a smooth way between
 function edgeAt(n,off,down){ // how far the outline is from the middle, at this place of the side
  var p=n.pts||rect(n.w,n.h),z=0;each(p,function(a,i){var b=p[(i+1)%p.length],ax=lr?a[1]:a[0],ay=lr?a[0]:a[1],bx=lr?b[1]:b[0],by1=lr?b[0]:b[1],q;if(!down){ay=-ay;by1=-by1}if((ax<=off&&bx>=off||ax>=off&&bx<=off)&&ax!==bx){q=ay+(by1-ay)*(off-ax)/(bx-ax);z=Math.max(z,q)}});return z}
 function ports(l,down){var by1={};each(l,function(a){var v=down?a.u:a.v;(by1[v]=by1[v]||[]).push(a)});each(V,function(v,i){var l=by1[i],n,span,c;if(!l)return;n=l.length;c=cross(v.n);span=Math.min(c*(v.n.k==null?.7:v.n.k),(n-1)*24);
   var at=function(a){return V[a.p[down?1:a.p.length-2]]};l=by(l,function(a){var p=down?a.p:a.p.slice().reverse(),z=V[p[1]].x;if(p.length>2)z+=(V[p[2]].x-z)*.01;return z});
   var most1=n>1?Math.max(span/2,Math.min(12,c*.2)):Math.min(12,c*.2),step=n>1?Math.min(13,2*most1/(n-1)):0,o=l.map(function(a){var d=at(a).x-v.x;if(!at(a).line)d/=2;return n===1&&Math.abs(d)>most1?0:Math.max(-most1,Math.min(most1,d))}),j,f=o.slice(),q=o.slice(); // straight on where it can be, and never on one another
   for(j=1;j<n;j++)f[j]=Math.max(f[j],f[j-1]+step);for(j=n-2;j>=0;j--)q[j]=Math.min(q[j],q[j+1]-step);
   each(l,function(a,j){a[down?'du':'dv']=Math.max(-c/2+4,Math.min(c/2-4,(f[j]+q[j])/2))})})}
 ports(A,true);ports(A,false);
 var out=A.map(function(a){var u=V[a.u],v=V[a.v],e=a.e,hu=a.rev?e.h1:e.h0,hv=a.rev?e.h0:e.h1,bu=a.rev?e.bb:e.ba,bv=a.rev?e.ba:e.bb,P=[],sl=[],G=[],i,
   y0=u.y+edgeAt(u.n,a.du,true),y1=v.y-edgeAt(v.n,a.dv,false),x0=u.x+a.du,x1=v.x+a.dv,way=a.p.slice(1,-1);
  if(bu>=0&&F[bu][3]<y1-12){y0=F[bu][3];while(way.length&&V[way[0]].y-H[V[way[0]].r]/2<y0+10)x0=V[way.shift()].x}
  if(bv>=0&&F[bv][1]>y0+12){y1=F[bv][1];while(way.length&&V[way[way.length-1]].y+H[V[way[way.length-1]].r]/2>y1-10)x1=V[way.pop()].x}
  P.push([x0,y0+headLen(hu)]);each(way,function(q){q=V[q];var h=H[q.r]/2;if(h>3&&(k===1||q.r%2===0)){P.push([q.x,q.y-h]);P.push([q.x,q.y+h])}else P.push([q.x,q.y])});P.push([x1,y1-headLen(hv)]);
  for(i=0;i<P.length;i++){if(!i||i===P.length-1){sl.push(0);continue}var a1=(P[i][0]-P[i-1][0])/Math.max(1,P[i][1]-P[i-1][1]),b1=(P[i+1][0]-P[i][0])/Math.max(1,P[i+1][1]-P[i][1]);sl.push(a1*b1<=0?0:2*a1*b1/(a1+b1))}
  for(i=1;i<P.length;i++){var p=P[i-1],q=P[i],h=(q[1]-p[1])*(sl[i-1]===0&&sl[i]===0?.46:.36);G.push([p[0],p[1],p[0]+sl[i-1]*h,p[1]+h,q[0]-sl[i]*h,q[1]-h,q[0],q[1]])}
  if(a.rev)G=G.reverse().map(function(g){return[g[6],g[7],g[4],g[5],g[2],g[3],g[0],g[1]]});
  return{e:e,g:G,at:a.lab!=null?[V[a.lab].x,V[a.lab].y]:null}});
 each(E,function(e){if(e.a!==e.b)return;var v=V[e.a],c=cross(v.n)/2,m=v.m/2,s=Math.min(12,m*.5),d=24;out.push({e:e,g:[[v.x+c-3,v.y-s,v.x+c+d,v.y-s-9,v.x+c+d,v.y+s+9,v.x+c+headLen(e.h1),v.y+s]],at:e.lab?[v.x+c+d+(lr?e.lab.h:e.lab.w)/2+1,v.y]:null,self:true})});
 // turned into its direction
 var B=[1e9,1e9,-1e9,-1e9];function add(a,b){B=[Math.min(B[0],a),Math.min(B[1],b),Math.max(B[2],a),Math.max(B[3],b)]}
 each(V,function(v){add(v.x-v.c/2,v.y-v.m/2);add(v.x+v.c/2,v.y+v.m/2)});each(F,function(f){add(f[0],f[1]);add(f[2],f[3])});each(out,function(o){each(o.g,function(g){add(g[2],g[3]);add(g[4],g[5]);add(g[0],g[1])})});
 function M(a,b){a-=B[0];b=up?B[3]-b:b-B[1];return lr?[b,a]:[a,b]}
 return{nv:V.length,w:lr?B[3]-B[1]:B[2]-B[0],h:lr?B[2]-B[0]:B[3]-B[1],
  nodes:N.map(function(n,i){return M(V[i].x,V[i].y)}),
  boxes:F.map(function(f){var a=M(f[0],f[1]),b=M(f[2],f[3]);return[Math.min(a[0],b[0]),Math.min(a[1],b[1]),Math.max(a[0],b[0]),Math.max(a[1],b[1])]}),
  edges:out.map(function(o){return{e:o.e,self:o.self,at:o.at?M(o.at[0],o.at[1]):null,g:o.g.map(function(g){return M(g[0],g[1]).concat(M(g[2],g[3]),M(g[4],g[5]),M(g[6],g[7]))})}})}}

// ---- the ends of lines
var ENDS={'>':8,x:8,o:9,tri:13,dia:17,odia:17,one:18,maybe:20,some:18,any:20,half:8};
function headLen(h){return h?ENDS[h]||0:0}
function head(h,x,y,dx,dy,st){ // at x,y (where the line stops), pointing along dx,dy
 var l=Math.sqrt(dx*dx+dy*dy)||1,c=dx/l,s=dy/l,f=st?' style="'+st+'"':'';function p(a,b){return r1(x+a*c-b*s)+' '+r1(y+a*s+b*c)}function ln(a,b,q,d){return'M'+p(a,b)+'L'+p(q,d)}
 if(h==='>')return'<path class="a"'+f+' d="M'+p(8.5,0)+'L'+p(-2,4.6)+'Q'+p(.6,0)+' '+p(-2,-4.6)+'Z"/>';
 if(h==='half')return'<path class="e" d="'+ln(8,0,-1,5)+ln(8,0,-1,-5)+ln(0,0,8,0)+'"/>';
 if(h==='x')return'<path class="e" d="'+ln(0,-4,8,4)+ln(0,4,8,-4)+ln(0,0,4,0)+'"/>';
 if(h==='o')return'<g transform="translate('+p(4.5,0)+')"><path class="e h" d="'+oval(4.5,4.5)+'"/></g>';
 if(h==='tri')return'<path class="e h" d="M'+p(13,0)+'L'+p(0,7)+'L'+p(0,-7)+'Z"/>';
 if(h==='dia'||h==='odia')return'<path class="e '+(h==='dia'?'f':'h')+'" d="M'+p(17,0)+'L'+p(8.5,5.5)+'L'+p(0,0)+'L'+p(8.5,-5.5)+'Z"/>';
 if(h==='one')return'<path class="e" d="'+ln(0,0,18,0)+ln(11,-6,11,6)+ln(6,-6,6,6)+'"/>';
 if(h==='maybe')return'<path class="e" d="'+ln(0,0,20,0)+ln(13,-6,13,6)+'"/><g transform="translate('+p(5,0)+')"><path class="e h" d="'+oval(4,4)+'"/></g>';
 if(h==='some')return'<path class="e" d="'+ln(0,0,18,0)+ln(7,0,18,-7)+ln(7,0,18,7)+ln(4,-6,4,6)+'"/>';
 if(h==='any')return'<path class="e" d="'+ln(0,0,20,0)+ln(9,0,20,-7)+ln(9,0,20,7)+'"/><g transform="translate('+p(5,0)+')"><path class="e h" d="'+oval(4,4)+'"/></g>';
 return''}

// ---- a graph: notes, lines and frames. A frame that no line crosses is laid out by itself, in its own direction
function graph(g,room){
 var X=g.boxes,N=g.nodes,E=g.edges;
 function inside(b,c){while(c>=0){if(c===b)return true;c=X[c].up}return false}
 function fromEnd(i){return i<0?X[-1-i].up:N[i].box} // an end is a note, or a frame as -1-its number
 function deep(b){var d=0;while((b=X[b].up)>=0)d++;return d}
 each(E,function(e){function own(f,o){return f<0&&f!==o&&inside(-1-f,o<0?-1-o:N[o].box)}if(own(e.a,e.b)||own(e.b,e.a))oops('A line leads from \u201c'+(X[-1-(e.a<0&&own(e.a,e.b)?e.a:e.b)].name||'a frame')+'\u201d to something inside it',e.ln)});
 each(by(X.map(function(x,i){return i}),function(b){return-deep(b)}),function(b){
  var x=X[b];if(x.gone||N.every(function(n){return n.gone||!inside(b,n.box)})){if(!x.gone){x.gone=true;x.node=node('rect',label(x.name||' '),{});x.node.box=x.up;x.node.i=N.length;N.push(x.node)}return}
  if(E.some(function(e){return !e.gone&&(inside(b,fromEnd(e.a))!==inside(b,fromEnd(e.b)))&&!(e.a===-1-b||e.b===-1-b)}))return;
  var idx=[],map={},sub=[],sx=[],sm={};each(X,function(c,i){if(i!==b&&!c.gone&&inside(b,i)){sm[i]=sx.length;sx.push({t:c.t,name:c.name,o:c.o,up:c.up===b?-1:sm[c.up]===undefined?-2:sm[c.up],i:i})}});each(sx,function(c){if(c.up===-2)c.up=sm[X[c.i].up]});
  each(N,function(n,i){if(!n.gone&&inside(b,n.box)){map[i]=idx.length;idx.push(n);n.old=n.box;n.box=n.box===b?-1:sm[n.box]}});
  function within1(i){return i<0?i!==-1-b&&inside(b,-1-i):map[i]!==undefined}
  function to(e){return e<0?X[-1-e].gone?map[X[-1-e].node.i]:-1-sm[-1-e]:map[e]}
  each(E,function(e){if(!e.gone&&within1(e.a)&&within1(e.b)){var c={};for(var k in e)c[k]=e[k];c.a=to(e.a);c.b=to(e.b);sub.push(c);e.gone=true}});
  var d=pack({nodes:idx,edges:sub,boxes:sx,dir:x.dir||g.dir},room-36),tw=x.t?x.t.w+28:0,w=Math.max(d.w+32,tw),th=x.t?x.t.h+8:0,h=d.h+30+th;
  each(idx,function(n){n.gone=true});each(sx,function(c){X[c.i].gone=true});x.gone=true;
  x.node={w:w,h:h,pts:rect(w,h),k:.6,box:x.up,i:N.length,draw:function(cx,cy){return framed([cx-w/2,cy-h/2,cx+w/2,cy+h/2],x)+'<g transform="translate('+r1(cx-d.w/2)+' '+r1(cy-h/2+th+15)+')">'+d.svg+'</g>'}};N.push(x.node)});
 var keep=[],map={},bm={},bx=[];each(X,function(x,i){if(!x.gone){bm[i]=bx.length;bx.push(x)}});each(bx,function(x){x.up2=x.up<0?-1:bm[x.up]});
 each(N,function(n,i){if(!n.gone){map[i]=keep.length;keep.push(n);n.box=n.box<0||n.box==null?-1:bm[n.box]}});
 return pack({nodes:keep,boxes:bx.map(function(x){return{t:x.t,name:x.name,o:x.o,up:x.up2}}),dir:g.dir,edges:E.filter(function(e){return !e.gone}).map(function(e){var c={};for(var k in e)c[k]=e[k];each(['a','b'],function(q){if(e[q]<0){var x=X[-1-e[q]];if(x.gone)c[q]=map[x.node.i];else c[q]=-1-bm[-1-e[q]]}else c[q]=map[e[q]]});return c})},room)}
function aside(f,x,edges){ // where its name stands: in the middle, or at the side where fewer lines pass
 var t=x.t,m=(f[0]+f[2])/2,best=m,few=1e9;if(!t||!t.w)return m;each([m,f[0]+14+t.w/2,f[2]-14-t.w/2],function(c){var n=0;each(edges,function(o){if(o.e.kind!=='none'&&o.g.some(function(g){for(var i=0;i<=10;i++){var a=i/10,b=1-a,px=b*b*b*g[0]+3*b*b*a*g[2]+3*b*a*a*g[4]+a*a*a*g[6],py=b*b*b*g[1]+3*b*b*a*g[3]+3*b*a*a*g[5]+a*a*a*g[7];if(Math.abs(px-c)<t.w/2+5&&py>f[1]+3&&py<f[1]+t.h+10)return true}return false}))n++});if(n<few){few=n;best=c}});return best}
function framed(f,x,at){return'<g transform="translate('+r1((f[0]+f[2])/2)+' '+r1((f[1]+f[3])/2)+')"><path class="g"'+given(x.o||{})+' d="'+poly(rect(f[2]-f[0],f[3]-f[1]),10)+'"/></g>'+(x.t?words(x.t,at==null?(f[0]+f[2])/2:at,f[1]+7+x.t.h/2,'t u',0,x.o&&x.o.color?esc(x.o.color):x.o&&x.o.fill&&dark(x.o.fill)!==null?dark(x.o.fill)?'#fff':'#1f1b16':''):'')}
function pack(g,room){ // what does not hang together is laid out apart, side by side while there is room
 var N=g.nodes,E=g.edges,X=g.boxes,p=N.map(function(n,i){return i}),of={},l=[],lr=/LR|RL/.test(g.dir),up=/BT|RL/.test(g.dir),svg=['','','',''],x=0,y=0,row=0,w=0;
 function root(i){while(p[i]!==i)i=p[i]=p[p[i]];return i}
 function top(b){while(X[b].up>=0)b=X[b].up;return b}
 function within(b,c){while(c>=0){if(c===b)return true;c=X[c].up}return false}
 each(E,function(e){each([['a','ba',-1],['b','bb',1]],function(q){if(e[q[0]]<0){var b=-1-e[q[0]],c=-1;each(N,function(n,i){if(c<0&&within(b,n.box))c=i});e[q[1]]=b;e[q[0]]=c}else e[q[1]]=-1})});
 var one={};each(N,function(n,i){if(n.box>=0){var b=top(n.box);if(one[b]==null)one[b]=i;else p[root(i)]=root(one[b])}});each(E,function(e){p[root(e.a)]=root(e.b)});
 each(N,function(n,i){var r=root(i);if(!of[r])l.push(of[r]={n:[],m:{},e:[],x:[],xm:{}});of[r].m[i]=of[r].n.length;of[r].n.push(i)});
 each(X,function(b,i){var c=-1;each(N,function(n,j){if(c<0&&within(i,n.box))c=j});if(c>=0){c=of[root(c)];c.xm[i]=c.x.length;c.x.push(i)}});
 each(E,function(e){of[root(e.a)].e.push(e)});
 each(l,function(c){
  var nodes=c.n.map(function(i){var n=N[i],o={};for(var k in n)o[k]=n[k];o.box=n.box<0||n.box==null?-1:c.xm[n.box];return o}),
   run=function(room,rough){return flow(nodes,c.e.map(function(e){var o={};for(var k in e)o[k]=e[k];o.a=c.m[e.a];o.b=c.m[e.b];o.ba=e.ba>=0?c.xm[e.ba]:-1;o.bb=e.bb>=0?c.xm[e.bb]:-1;return o}),c.x.map(function(i){return{t:X[i].t,name:X[i].name,o:X[i].o,up:X[i].up<0?-1:c.xm[X[i].up]}}),lr,lr?1e9:room,up,rough)},d=run(room,nodes.length>12),t,q=room,best1=1e18,at1=room,
   cost=function(d){var k=Math.max(1,d.w/room);return d.w*d.h*(k>1.25?Math.pow(k/1.25,3):1)}; // small enough to be seen, large enough to be read
  var big=(d.nv||0)>900;if(big);else if(!lr&&nodes.length>4&&d.w>room*1.25){for(t=0;t<4;t++){if(cost(d)<best1){best1=cost(d);at1=q}else if(t>1)break;q*=.84;d=run(q,true)}d=run(at1)}else if(nodes.length>12)d=run(room);
  if(x&&x+d.w>Math.max(room,w)){x=0;y+=row+34;row=0}
  function T(s){return s?'<g transform="translate('+r1(x)+' '+r1(y)+')">'+s+'</g>':''}
  var a='',b='',n='',q='';each(by(d.boxes.map(function(f,i){return[f,i]}),function(f){return-(f[0][2]-f[0][0])*(f[0][3]-f[0][1])}),function(f){a+=framed(f[0],X[c.x[f[1]]],aside(f[0],X[c.x[f[1]]],d.edges))});
  each(d.edges,function(o){var e=o.e,g=o.g,z=g[g.length-1],s='',h=e.o?given({stroke:e.o.stroke,'stroke-width':e.o['stroke-width'],'stroke-dasharray':e.o['stroke-dasharray']}):'',st=e.o&&e.o.stroke?'fill:'+esc(e.o.stroke):e.kind==='thick'?'fill:var(--ink)':'';if(e.kind==='none')return;
   each(g,function(v,i){s+=(i?'':'M'+r1(v[0])+' '+r1(v[1]))+'C'+v.slice(2).map(r1).join(' ')});b+='<path class="e '+(e.kind||'')+'"'+h+' d="'+s+'"/>';
   if(e.h1)b+=head(e.h1,z[6],z[7],z[6]-z[4],z[7]-z[5],st);if(e.h0)b+=head(e.h0,g[0][0],g[0][1],g[0][0]-g[0][2],g[0][1]-g[0][3],st);
   if(e.lab)q+='<rect class="lb" x="'+r1(o.at[0]-e.lab.w/2-4)+'" y="'+r1(o.at[1]-e.lab.h/2-1)+'" width="'+r1(e.lab.w+8)+'" height="'+r1(e.lab.h+2)+'" rx="4"/>'+words(e.lab,o.at[0],o.at[1],'t l',0,e.o&&e.o.color?esc(e.o.color):'');
   each([[e.t0,g[0][0],g[0][1],g[0][2]-g[0][0],g[0][3]-g[0][1]],[e.t1,z[6],z[7],z[4]-z[6],z[5]-z[7]]],function(t){if(t[0]){var v=Math.abs(t[4])>=Math.abs(t[3]);q+=words(t[0],t[1]+(v?7:t[3]>0?5:-5-t[0].w),t[2]+(v?t[4]>0?9:-9:-11),'t l',1)}})});
  each(d.nodes,function(v,i){n+=nodes[i].draw(v[0],v[1])});
  svg[0]+=T(a);svg[1]+=T(b);svg[2]+=T(n);svg[3]+=T(q);x+=d.w+40;w=Math.max(w,x-40);row=Math.max(row,d.h)});
 return{w:w,h:y+row,svg:svg.join('')}}

// ---- lines of text to statements
function lines(text,soft){ // [statement, line]; a ; ends one too, but not in quotes or brackets
 var o=[],s='',at=1,ln=1,q=false,d=0,i,c;text=text.replace(/%%\{[\s\S]*?\}%%/g,function(x){return x.replace(/[^\n]/g,'')}).replace(/^[ \t]*%%[^\n]*/gm,'');
 function end(){if(s.trim())o.push([s.trim(),at]);s='';at=ln;d=0}
 for(i=0;i<text.length;i++){c=text.charAt(i);if(c==='"')q=!q;if(c==='\n'){ln++;if(!q||text.indexOf('"',i)<0){q=false;end();continue}}else if(!q&&soft){if(/[\[({]/.test(c))d++;else if(/[\])}]/.test(c))d--;else if(c===';'&&d<=0&&!/[#&]#?\w+$/.test(s)){end();continue}}s+=c}
 end();return o}
function unquote(s){s=(s||'').trim();return /^"[\s\S]*"$/.test(s)?s.slice(1,-1):s}
function turn(s,z){s=(s||'').toUpperCase();return{TD:'TB',TB:'TB',V:'TB',BT:'BT','^':'BT',LR:'LR','>':'LR',RL:'RL','<':'RL'}[s]||z}

// ---- flowchart
var OPEN=[['(((',')))','ring'],['([','])','stadium'],['((','))','circle'],['[[',']]','sub'],['[(',')]','cyl'],['{{','}}','hex'],['[/','/]','leanr','\\]','trap'],['[\\','\\]','leanl','/]','trapi'],['(',')','round'],['[',']','rect'],['{','}','diamond'],['>',']','flag']],
 NEW={rect:'rect',rounded:'round',event:'round',stadium:'stadium',pill:'stadium',terminal:'stadium','fr-rect':'sub',subprocess:'sub',subproc:'sub','framed-rectangle':'sub',subroutine:'sub',cyl:'cyl',cylinder:'cyl',database:'cyl',db:'cyl',circle:'circle',circ:'circle','dbl-circ':'ring','double-circle':'ring',diam:'diamond',diamond:'diamond',decision:'diamond',question:'diamond',hex:'hex',hexagon:'hex',prepare:'hex','lean-r':'leanr','lean-right':'leanr','in-out':'leanr','lean-l':'leanl','lean-left':'leanl','out-in':'leanl','trap-b':'trap',trapezoid:'trap',priority:'trap','trap-t':'trapi','inv-trapezoid':'trapi',manual:'trapi',odd:'flag',text:'text',fork:'bar',join:'bar','sm-circ':'start',start:'start',stop:'end','fr-circ':'end','framed-circle':'end',notes:'note',comment:'note'};
function flowchart(st,room,dir){
 var g={dir:dir,nodes:[],edges:[],boxes:[]},id={},box={},cur=-1,cls={},open1=[],sty=[];
 function get(n){if(box[n]!==undefined&&id[n]===undefined)return{f:box[n]};if(id[n]===undefined){id[n]=g.nodes.length;g.nodes.push({name:n,text:n,kind:'rect',box:cur,cls:[],o:{}})}else if(cur>=0&&g.nodes[id[n]].box<0&&!g.nodes[id[n]].set)g.nodes[id[n]].box=cur;return{n:id[n]}}
 function one(s,ln){ // a note at the start of s: its number and the rest
  var m=/^\s*((?:[^\s\[\](){}<>|&;"@:~=,-]|-(?![-.>]))+)/.exec(s),v,r,i,q,t,z,a;if(!m)oops('Something is missing here: \u201c'+(s.trim()||'\u2026').slice(0,40)+'\u201d',ln);
  if(/\.$/.test(m[1])&&s.charAt(m[0].length)==='-'){m[1]=m[1].slice(0,-1)}v=get(m[1]);r=s.slice(s.indexOf(m[1])+m[1].length);
  if(/^@\{/.test(r)){i=r.indexOf('}');if(i<0)oops('A } is missing',ln);t=r.slice(2,i);r=r.slice(i+1);if(v.n!==undefined){a=/shape\s*:\s*"?([\w-]+)/.exec(t);if(a)g.nodes[v.n].kind=NEW[a[1]]||'rect';a=/label\s*:\s*(?:"([^"]*)"|([^,}]+))/.exec(t);if(a)g.nodes[v.n].text=a[1]!==undefined?a[1]:a[2].trim()}}
  else for(i=0;i<OPEN.length;i++)if(r.indexOf(OPEN[i][0])===0){q=OPEN[i];t=r.slice(q[0].length);a=/^\s*"/.test(t);z=-1;if(a){z=t.indexOf('"',t.indexOf('"')+1);if(z<0)oops('A closing " is missing',ln);z++}
    var e1=t.indexOf(q[1],Math.max(0,z)),e2=q[3]?t.indexOf(q[3],Math.max(0,z)):-1,k=q[2],w=q[1].length;if(e2>=0&&(e1<0||e2<e1)){e1=e2;k=q[4];w=q[3].length}
    if(!a&&e1>=0&&q[1].length===1&&q[0]!=='>'){var d=0,j;for(j=0;j<t.length;j++){if(t.charAt(j)===q[0])d++;else if(t.charAt(j)===q[1]&&d--===0){e1=j;break}}}
    if(e1<0){if(q[0].length>1)continue;oops('A closing '+q[1]+' is missing after \u201c'+m[1]+'\u201d',ln)}
    if(v.n!==undefined){g.nodes[v.n].text=unquote(t.slice(0,e1));g.nodes[v.n].kind=k}r=t.slice(e1+w);break}
  a=/^:::([\w-]+)/.exec(r);if(a){if(v.n!==undefined)g.nodes[v.n].cls.push(a[1]);r=r.slice(a[0].length)}return[v,r]}
 function many(s,ln){var l=[],r=one(s,ln);l.push(r[0]);while(/^\s*&/.test(r[1])){r=one(r[1].replace(/^\s*&/,''),ln);l.push(r[0])}return[l,r[1]]}
 function link(s,ln){ // the line between two of them
  s=s.replace(/^\s*[\w-]+@(?=[<xo~=-])/,'');var m=/^\s*(<|x(?=[-=])|o(?=[-=]))?(-{2,}|={2,}|-\.+-|-\.+|~{3,})(>|x(?![a-z])|o(?![a-z]))?/.exec(s),e,t,r;if(!m)return null;e={kind:'',len:1,h0:m[1]?m[1]==='<'?'>':m[1]:'',h1:m[3]?m[3]:''};r=s.slice(m[0].length);
  function body(b,h){var c=b.charAt(0);if(c==='~')e.kind='none';else if(b.indexOf('.')>=0){e.kind='dot';e.len=b.replace(/[^.]/g,'').length}else{if(c==='=')e.kind='thick';e.len=Math.max(1,b.length-(h?1:2))}}
  if(!m[3]&&(m[2]==='--'||m[2]==='=='||/^-\.+$/.test(m[2]))){t=(m[2]==='--'?/^([\s\S]*?)(--+)(>|x(?![a-z])|o(?![a-z]))?/:m[2]==='=='?/^([\s\S]*?)(==+)(>|x(?![a-z])|o(?![a-z]))?/:/^([\s\S]*?)(\.+-)(>|x(?![a-z])|o(?![a-z]))?/).exec(r);if(!t)oops('This line has no end: \u201c'+s.trim().slice(0,40)+'\u201d',ln);e.text=unquote(t[1]);e.h1=t[3]||'';body(t[2],t[3]);r=r.slice(t[0].length)}
  else{body(m[2],m[3]);t=/^\s*\|\s*("[^"]*"|[^|]*)\|/.exec(r);if(t){e.text=unquote(t[1]);r=r.slice(t[0].length)}}
  return[e,r]}
 each(st,function(x){var s=x[0],ln=x[1],m,a,l,b;
  if(m=/^subgraph\b\s*([\s\S]*)$/.exec(s)){a=/^([^\s\["]+)?\s*(?:\[([\s\S]*)\])?$/.exec(m[1]);b={up:cur,name:a?unquote(a[2]||a[1]||''):unquote(m[1])};box[a&&a[1]||b.name]=g.boxes.length;b.id=a&&a[1]||b.name;open1.push(cur);cur=g.boxes.length;g.boxes.push(b)}
  else if(s==='end'){if(!open1.length)oops('There is an end here without a subgraph',ln);cur=open1.pop()}
  else if(m=/^direction\s+(\w\w)$/.exec(s)){if(cur>=0)g.boxes[cur].dir=turn(m[1]);else g.dir=turn(m[1],g.dir)}
  else if(m=/^classDef\s+([\w,\s-]+?)\s+([\s\S]+)$/.exec(s))each(m[1].split(','),function(c){cls[c.trim()]=css(m[2])});
  else if(m=/^class\s+([\s\S]+?)\s+([\w-]+)$/.exec(s))each(m[1].split(','),function(c){c=c.trim();if(box[c]!==undefined&&id[c]===undefined)g.boxes[box[c]].cls=m[2];else{c=get(c);if(c.n!==undefined)g.nodes[c.n].cls.push(m[2])}});
  else if(m=/^style\s+(\S+)\s+([\s\S]+)$/.exec(s)){sty.push([m[1],css(m[2])])}
  else if(m=/^linkStyle\s+([\d,\s]+|default)\s+([\s\S]+)$/.exec(s)){a=css(m[2]);if(m[1]==='default')g.all=a;else each(m[1].split(','),function(i){(g.ls=g.ls||{})[+i]=a})}
  else if(/^(click|href|accTitle|accDescr|title)\b/.test(s));
  else{l=many(s,ln);a=l[0];s=l[1];while(s.trim()){b=link(s,ln);if(!b)oops('I cannot read this: \u201c'+s.trim().slice(0,40)+'\u201d',ln);l=many(b[1],ln);each(a,function(p){each(l[0],function(q){var e={};for(var k in b[0])e[k]=b[0][k];e.ln=ln;e.a=p.n!==undefined?p.n:-1-p.f;e.b=q.n!==undefined?q.n:-1-q.f;g.edges.push(e)})});a=l[0];s=l[1]}}});
 if(open1.length)oops('A subgraph has no end',st.length?st[st.length-1][1]:1);
 each(sty,function(x){var i=id[x[0]];if(i!==undefined)for(var k in x[1])g.nodes[i].o[k]=x[1][k];else if(box[x[0]]!==undefined)g.boxes[box[x[0]]].o=x[1]});
 g.nodes=g.nodes.map(function(n){var o={};each(['default'].concat(n.cls),function(c){for(var k in cls[c]||{})o[k]=cls[c][k]});for(var k in n.o)o[k]=n.o[k];var s=node(n.kind,label(n.kind==='start'||n.kind==='end'||n.kind==='bar'?'':n.text,n.kind==='diamond'?135:n.kind==='circle'||n.kind==='ring'?110:g.max||180),o);s.box=n.box;return s});
 // a name that is first a note and then a frame is the frame
 each(g.edges,function(e,i){if(e.text)e.lab=label(e.text,150,14);var o=(g.ls||{})[i]||g.all;if(o)e.o=o});
 each(g.boxes,function(b){if(b.cls&&cls[b.cls])b.o=cls[b.cls];if(b.name)b.t=label(b.name,260,15,true)});
 return g}

// ---- states
function states(st,dir){
 var g={dir:dir,nodes:[],edges:[],boxes:[]},id={},box={},cur=-1,up=[],note=null,cls={};
 function get(n,end){var k=n,m=/^(.*?):::([\w-]+)$/.exec(n);if(m){n=k=m[1]}if(n==='[*]'){k=(end?'end ':'start ')+cur}if(box[k]!==undefined&&id[k]===undefined)return-1-box[k];if(id[k]===undefined){id[k]=g.nodes.length;g.nodes.push({text:n,kind:n==='[*]'?end?'end':'start':'round',box:cur,more:[],cls:[]})}if(m)g.nodes[id[k]].cls.push(m[2]);return id[k]}
 each(st,function(x){var s=x[0],ln=x[1],m,i;
  if(note){if(/^end note$/i.test(s)){add(note.of,note.l.join('\n'));note=null}else note.l.push(s);return}
  if(m=/^note\s+(?:left|right)\s+of\s+([^\s:]+)\s*(?::\s*([\s\S]*))?$/i.exec(s)){if(m[2])add(m[1],m[2]);else note={of:m[1],l:[]}}
  else if(m=/^state\s+"([^"]*)"\s+as\s+(\S+?)\s*(\{)?$/.exec(s)){if(m[3])enter(m[2],m[1]);else{i=get(m[2]);if(i>=0)g.nodes[i].text=m[1]}}
  else if(m=/^state\s+(\S+)\s+<<(\w+)>>$/.exec(s)){i=get(m[1]);g.nodes[i].kind=/fork|join/.test(m[2])?'bar':m[2]==='choice'?'choice':'round'}
  else if(m=/^state\s+(\S+?)\s*\{$/.exec(s))enter(m[1],m[1]);
  else if(m=/^state\s+(\S+)$/.exec(s))get(m[1]);
  else if(s==='}'){if(!up.length)oops('There is a } too many',ln);cur=up.pop()}
  else if(s==='--'||/^(hide empty|scale|accTitle|accDescr|title)\b/.test(s));
  else if(m=/^direction\s+(\w\w)$/.exec(s)){if(cur>=0)g.boxes[cur].dir=turn(m[1]);else g.dir=turn(m[1],g.dir)}
  else if(m=/^classDef\s+([\w,\s-]+?)\s+([\s\S]+)$/.exec(s))each(m[1].split(','),function(c){cls[c.trim()]=css(m[2])});
  else if(m=/^class\s+([\s\S]+?)\s+([\w-]+)$/.exec(s))each(m[1].split(','),function(c){i=get(c.trim());if(i>=0)g.nodes[i].cls.push(m[2])});
  else if(m=/^(\S+?)\s*-->\s*(\S+?(?::::[\w-]+)?)\s*(?::(?!:)\s*([\s\S]*))?$/.exec(s)){i=get(m[1],false);g.edges.push({a:i,b:get(m[2],true),kind:'',h1:'>',len:1,ln:ln,lab:m[3]?label(m[3],150,14):null})}
  else if(m=/^([^\s:]+)\s*:\s*([\s\S]+)$/.exec(s)){i=get(m[1]);if(i>=0)g.nodes[i].more.push(m[2])}
  else if(/^\S+$/.test(s))get(s);
  else oops('I cannot read this: \u201c'+s.slice(0,40)+'\u201d',ln)});
 function enter(k,name){up.push(cur);if(id[k]!==undefined)g.nodes[id[k]].kind='gone '+k;box[k]=g.boxes.length;g.boxes.push({up:cur,name:name});cur=g.boxes.length-1}
 function add(of,t){var i=get(of);g.nodes.push({text:t,kind:'note',box:i>=0?g.nodes[i].box:cur,more:[],cls:[]});g.edges.push({a:i,b:g.nodes.length-1,kind:'dot',len:1})}
 if(up.length)oops('A } is missing',st[st.length-1][1]);if(note)oops('This note has no \u201cend note\u201d',st[st.length-1][1]);
 var to={};each(g.nodes,function(n,i){var m=/^gone (.*)$/.exec(n.kind);if(m)to[i]=-1-box[m[1]]});each(g.edges,function(e){if(to[e.a]!==undefined)e.a=to[e.a];if(to[e.b]!==undefined)e.b=to[e.b]});
 var map=[],l=[];each(g.nodes,function(n,i){if(to[i]!==undefined)return;map[i]=l.length;var o={},t=n.more.length?(n.more.length>1||n.text!==n.more[0]&&n.named?n.more.join('\n'):n.more[0]):n.text;each(n.cls,function(c){for(var k in cls[c]||{})o[k]=cls[c][k]});var s=node(n.kind,label(/start|end|bar|choice/.test(n.kind)?'':t,180),o);s.box=n.box;l.push(s)});
 each(g.edges,function(e){if(e.a>=0)e.a=map[e.a];if(e.b>=0)e.b=map[e.b]});g.nodes=l;each(g.boxes,function(b){b.t=label(b.name,260,15,true)});return g}

// ---- classes, and entities with their relations: notes with rows
function table(title,over,parts,o){ // parts: lists of rows, each a list of cells
 var px=14,t=label(title,300,FS,true),v=over?label(over,300,13):null,hh=t.h+14+(v?v.h:0),cols=[],w,h=hh,P=parts.map(function(rows){var hs=rows.length*21+(rows.length?10:8);h+=hs;return{h:hs,rows:rows.map(function(r){return r.map(function(c,i){c=label(c,1e4,px);cols[i]=Math.max(cols[i]||0,c.w);return c})})}});
 w=Math.max(t.w+30,v?v.w+30:0,sum(cols,function(c){return c+14})+14,90);
 return{w:w,h:h,pts:rect(w,h),k:.7,draw:function(x,y){var s='<g transform="translate('+r1(x)+' '+r1(y)+')"><path class="n"'+given(o||{})+' d="'+poly(rect(w,h),6)+'"/>',q=-h/2+hh;
  if(v)s+=words(v,0,-h/2+7+v.h/2,'t l');s+=words(t,0,q-7-t.h/2,'t');each(P,function(p){s+='<path class="i" d="M'+r1(-w/2)+' '+r1(q)+'H'+r1(w/2)+'"/>';each(p.rows,function(r,i){var cx=-w/2+12;each(r,function(c,j){s+=words(c,cx,q+5+21*(i+.5),'t'+(j&&r.length>2&&j>1?' l':''),1);cx+=cols[j]+14})});q+=p.h});return s+'</g>'}}}
function classes(st,dir){
 var g={dir:dir,nodes:[],edges:[],boxes:[]},id={},K=[],cur=null,box=-1,notes=[],gen=function(s){return s.replace(/~([^~]*)~/g,'<$1>')};
 function get(n){var m=/^(.*?):::([\w-]+)$/.exec(n);if(m)n=m[1];n=n.replace(/^`|`$/g,'');var k=n.replace(/~.*$/,'');if(id[k]===undefined){id[k]=K.length;K.push({name:n,over:'',f:[],m:[],box:box})}else if(/~/.test(n))K[id[k]].name=n;return id[k]}
 function member(k,s){var m=/^<<\s*(.*?)\s*>>$/.exec(s);if(m)k.over='\u00ab'+m[1]+'\u00bb';else{s=gen(s.replace(/[*$]$/,''));(/\)/.test(s)?k.m:k.f).push([s])}}
 each(st,function(x){var s=x[0],ln=x[1],m;
  if(cur){if(s==='}')cur=null;else{if(/\}$/.test(s)){member(cur,s.slice(0,-1).trim());cur=null}else member(cur,s)}return}
  if(m=/^class\s+([^\s\[{]+)\s*(?:\["([^"]*)"\])?\s*(\{[\s\S]*)?$/.exec(s)){var k=K[get(m[1])];if(m[2])k.name=m[2];if(m[3]){var r=m[3].slice(1).trim();if(/\}$/.test(r)){r=r.slice(0,-1).trim();if(r)member(k,r)}else{if(r)member(k,r);cur=k}}}
  else if(m=/^namespace\s+(\S+?)\s*\{$/.exec(s)){box=g.boxes.length;g.boxes.push({up:-1,name:m[1],t:label(m[1],260,15,true)})}
  else if(s==='}'&&box>=0)box=-1;
  else if(m=/^direction\s+(\w\w)$/.exec(s))g.dir=turn(m[1],g.dir);
  else if(m=/^<<\s*(.*?)\s*>>\s*(\S+)$/.exec(s))K[get(m[2])].over='\u00ab'+m[1]+'\u00bb';
  else if(m=/^note\s+(?:for\s+([^\s"]+)\s+)?"([\s\S]*)"$/.exec(s))notes.push({of:m[1],t:m[2]});
  else if(/^(note|click|link|callback|cssClass|style|classDef|accTitle|accDescr|title)\b/.test(s));
  else if(m=/^(\S+?)\s*(?:"([^"]*)")?\s*(<\||\*|o|<|\(\))?(--|\.\.)(\|>|\*|o|>|\(\))?\s*(?:"([^"]*)")?\s*([^\s:]+)\s*(?::\s*([\s\S]*))?$/.exec(s)){var H={'<|':'tri','|>':'tri','*':'dia',o:'odia','<':'>','>':'>','()':'o'};
   g.edges.push({a:get(m[1]),b:get(m[7]),kind:m[4]==='..'?'dot':'',len:1,h0:m[3]?H[m[3]]:'',h1:m[5]?H[m[5]]:'',lab:m[8]?label(m[8],150,14):null,t0:m[2]?label(m[2],90,13):null,t1:m[6]?label(m[6],90,13):null})}
  else if(m=/^([^\s:]+)\s*:\s*([\s\S]+)$/.exec(s))member(K[get(m[1])],m[2]);
  else if(/^\S+$/.test(s))get(s);else oops('I cannot read this: \u201c'+s.slice(0,40)+'\u201d',ln)});
 if(cur)oops('A } is missing',st[st.length-1][1]);
 each(notes,function(n){n.i=n.of?get(n.of):-1});
 g.nodes=K.map(function(k){var t=table(gen(k.name),k.over,[k.f,k.m].filter(function(l){return l.length}));t.box=k.box;return t});
 each(notes,function(n){var t=node('note',label(n.t,200),{});t.box=n.i<0?-1:K[n.i].box;g.nodes.push(t);if(n.i>=0)g.edges.push({a:n.i,b:g.nodes.length-1,kind:'dot',len:1})});return g}
function entities(st,dir){
 var g={dir:dir,nodes:[],edges:[],boxes:[]},id={},K=[],cur=null,EL={'|o':'maybe','||':'one','}o':'any','}|':'some'},ER={'o|':'maybe','||':'one','o{':'any','|{':'some'};
 function get(n){var m=/^([^\[]+)\[([\s\S]*)\]$/.exec(n),k=unquote(m?m[1]:n);if(id[k]===undefined){id[k]=K.length;K.push({name:k,r:[]})}if(m)K[id[k]].name=unquote(m[2]);return id[k]}
 function row(s,ln){var m=/^(\S+)\s+(\S+)\s*([A-Z]{2}(?:\s*,\s*[A-Z]{2})*)?\s*("[^"]*")?$/.exec(s);if(!m)oops('I cannot read this: \u201c'+s.slice(0,40)+'\u201d',ln);cur.r.push([m[1].replace(/~([^~]*)~/g,'<$1>'),m[2],[m[3]||'',unquote(m[4]||'')].join(' ').trim()])}
 each(st,function(x){var s=x[0],ln=x[1],m;
  if(cur){if(/\}$/.test(s)){s=s.slice(0,-1).trim();if(s)row(s,ln);cur=null}else row(s,ln);return}
  if(m=/^("[^"]*"|\S+?(?:\[[^\]]*\])?)\s*(\|o|\|\||\}o|\}\|)\s*(--|\.\.)\s*(o\||\|\||o\{|\|\{)\s*("[^"]*"|[^\s:]+?(?:\[[^\]]*\])?)\s*(?::\s*([\s\S]*))?$/.exec(s))g.edges.push({a:get(m[1]),b:get(m[5]),kind:m[3]==='..'?'dot':'',len:1,h0:EL[m[2]],h1:ER[m[4]],lab:m[6]&&unquote(m[6])?label(unquote(m[6]),150,14):null});
  else if(m=/^("[^"]*"|\S+?(?:\[[^\]]*\])?)\s*\{([\s\S]*)$/.exec(s)){cur=K[get(m[1])];s=m[2].trim();if(s){if(/\}$/.test(s)){s=s.slice(0,-1).trim();if(s)row(s,ln);cur=null}else row(s,ln)}}
  else if(m=/^direction\s+(\w\w)$/.exec(s))g.dir=turn(m[1],g.dir);
  else if(/^(title|accTitle|accDescr|style|classDef|class)\b/.test(s));
  else if(/^("[^"]*"|\S+)$/.test(s))get(s);else oops('I cannot read this: \u201c'+s.slice(0,40)+'\u201d',ln)});
 if(cur)oops('A } is missing',st[st.length-1][1]);
 g.nodes=K.map(function(k){var three=k.r.some(function(r){return r[2]});return table(k.name,'',k.r.length?[k.r.map(function(r){return three?r:r.slice(0,2)})]:[])});return g}

// ---- who says what to whom
function sequence(st,room){
 var P=[],id={},O=[],deep=0,m,NUM=false,max,out,groups=[],grp=null;
 function get(n){n=n.trim();if(id[n]===undefined){id[n]=P.length;P.push({text:n})}return id[n]}
 each(st,function(x){var s=x[0],ln=x[1],m,a;
  if(m=/^(?:create\s+)?(participant|actor)\s+([\s\S]+?)(?:@\{[^}]*\})?(?:\s+as\s+([\s\S]+))?$/.exec(s)){a=get(m[2]);if(m[3])P[a].text=unquote(m[3]);P[a].actor=m[1]==='actor';if(grp)grp.p.push(a)}
  else if(m=/^box\b\s*([\s\S]*)$/.exec(s)){grp={p:[],t:m[1],o:{}};m=/^((?:rgb|hsl)a?\([^)]*\)|#?\w+)(?:\s+([\s\S]*))?$/i.exec(m[1]);if(m&&hex(m[1])){grp.t=m[2]||'';grp.o={fill:m[1]}}groups.push(grp)}
  else if(grp&&s==='end')grp=null
  else if(/^(destroy|link|links|properties|accTitle|accDescr|title)\b/.test(s));
  else if(m=/^autonumber\b(\s+off)?/.exec(s))O.push({t:'num',on:!m[1]});
  else if(m=/^(activate|deactivate)\s+([\s\S]+)$/.exec(s))O.push({t:'act',p:get(m[2]),on:m[1]==='activate'});
  else if(m=/^note\s+(left of|right of|over)\s+([^:]+?)\s*:\s*([\s\S]*)$/i.exec(s)){a=m[2].split(',').map(get);O.push({t:'note',how:m[1].toLowerCase().split(' ')[0],a:Math.min.apply(null,a),b:Math.max.apply(null,a),text:m[3]})}
  else if(m=/^(loop|alt|opt|par|critical|break|rect)\b\s*([\s\S]*)$/.exec(s)){deep++;O.push({t:'open',kind:m[1],text:m[2]})}
  else if(m=/^(else|and|option)\b\s*([\s\S]*)$/.exec(s))O.push({t:'else',text:m[2]});
  else if(s==='end'){if(!deep--)oops('There is an end here without a beginning',ln);O.push({t:'close'})}
  else if(m=/^([^:]+?)\s*(<<-->>|<<->>|-->>|->>|-->|->|--x|-x|--\)|-\))\s*([+-]?)\s*([^:]+?)\s*(?::\s*([\s\S]*))?$/.exec(s)){a=m[2];O.push({t:'msg',a:get(m[1]),b:get(m[4]),dash:/--/.test(a),h1:/>>$/.test(a)?'>':/x$/.test(a)?'x':/\)$/.test(a)?'half':'',h0:/^<</.test(a)?'>':'',act:m[3],text:m[5]||''})}
  else oops('I cannot read this: \u201c'+s.slice(0,40)+'\u201d',ln)});
 if(deep>0||grp)oops('An end is missing',st[st.length-1][1]);if(!P.length)oops('Nothing is said here yet',1);
 function build(max){
  var G=[],X=[],bx=[0,0],i,o='',lines1='',bars='',top='',y,hh,left=0,right=0,lab=O.map(function(q){return q.t==='msg'?label(q.text,q.a===q.b?max*.9:Math.abs(q.a-q.b)>1?max*1.5:max,14):q.t==='note'?label(q.text,q.b>q.a?max*1.5:max,14):q.t==='open'||q.t==='else'?label(q.text,max*1.6,13):null});
  each(P,function(p){p.l=label(p.text,Math.min(150,max),15,true);p.w=Math.max(64,p.l.w+26);p.h=p.l.h+18+(p.actor?22:0)});
  groups=groups.filter(function(g){g.a=Math.min.apply(null,g.p);g.b=Math.max.apply(null,g.p);return g.p.length});
  each(groups,function(g){if(g.a===g.b)P[g.a].w=Math.max(P[g.a].w,most(g.t.split(/\s+/),function(w){return size(w,true,false,13)},0))});hh=most(P,function(p){return p.h},0);
  for(i=0;i+1<P.length;i++)G[i]=Math.max((P[i].w+P[i+1].w)/2+18+(groups.some(function(g){return g.b===i||g.a===i+1})?22:0),72);
  function room1(a,b,w){var have=0,i;for(i=a;i<b;i++)have+=G[i];if(have<w)for(i=a;i<b;i++)G[i]+=(w-have)/(b-a)}
  each([1,2],function(pass){each(O,function(q,j){var l=lab[j],a,b;if(q.t==='msg'&&q.a!==q.b){a=Math.min(q.a,q.b);b=Math.max(q.a,q.b);if((b-a===1)===(pass===1))room1(a,b,l.w+30+(NUM?16:0))}
   else if(pass===1&&(q.t==='msg'||q.t==='note'&&q.how==='right')){if(q.a<P.length-1)room1(q.a,q.a+1,l.w+50);else right=Math.max(right,l.w+44)}
   else if(pass===1&&q.t==='note'&&q.how==='left'){if(q.a>0)room1(q.a-1,q.a,l.w+44);else left=Math.max(left,l.w+40)}
   else if(q.t==='note'&&pass===2){if(q.b>q.a)room1(q.a,q.b,l.w-16);else{if(q.a>0)room1(q.a-1,q.a,l.w/2+22+P[q.a-1].w*.2);else left=Math.max(left,l.w/2+14);if(q.a<P.length-1)room1(q.a,q.a+1,l.w/2+22);else right=Math.max(right,l.w/2+14)}}})});
  X[0]=Math.max(left,P[0].w/2);for(i=1;i<P.length;i++)X[i]=X[i-1]+G[i-1];var wide=X[P.length-1]+Math.max(right,P[P.length-1].w/2),on=P.map(function(){return[]}),stack=[],num=false,no=0,frames='',notes='',texts='';y=hh+22;
  function side1(p,to){return X[p]+(on[p].length?(to>X[p]?5+3*(on[p].length-1):-5):0)}
  function off(p){var a=on[p].pop();if(a!==undefined)bars+='<rect class="n v" x="'+r1(X[p]-5+3*on[p].length)+'" y="'+r1(a)+'" width="10" height="'+r1(Math.max(8,y-a))+'" rx="3"/>'}
  function touch(a,b){each(stack,function(f){f.a=Math.min(f.a,a);f.b=Math.max(f.b,b)})}
  each(O,function(q,j){var l=lab[j],a,b,s,f,d;
   if(q.t==='num')num=q.on;
   else if(q.t==='act'){if(q.on)on[q.p].push(y-10);else{y-=8;off(q.p);y+=8}}
   else if(q.t==='msg'){if(num)no++;
    if(q.a===q.b){a=side1(q.a,1e9);y+=6;if(q.act==='+')on[q.a].push(y+8);d=Math.max(20,l.h);s='M'+r1(a)+' '+r1(y)+'C'+r1(a+34)+' '+r1(y)+' '+r1(a+34)+' '+r1(y+d)+' '+r1(a+8)+' '+r1(y+d);lines1+='<path class="e'+(q.dash?' dot':'')+'" d="'+s+'"/>'+(q.h1?head(q.h1,a+8,y+d,-1,0):'');texts+=words(l,a+34,y+d/2,'t',1);if(num)texts+=badge(no,a,y);touch(X[q.a]-20,a+40+l.w);y+=d+20;if(q.act==='-')off(q.a)}
    else{y+=l.w?l.h+3:4;if(q.act==='-'){a=side1(q.a,X[q.b])}else a=side1(q.a,X[q.b]);if(q.act==='+')on[q.b].push(y);b=side1(q.b,X[q.a]);d=b>a?1:-1;
     lines1+='<path class="e'+(q.dash?' dot':'')+'" d="M'+r1(a+d*(q.h0?headLen(q.h0):0))+' '+r1(y)+'H'+r1(b-d*headLen(q.h1))+'"/>'+(q.h1?head(q.h1,b-d*headLen(q.h1),y,d,0):'')+(q.h0?head(q.h0,a+d*headLen(q.h0),y,-d,0):'');
     if(l.w)texts+=words(l,(X[q.a]+X[q.b])/2+(num?d*4:0),y-l.h/2-4,Math.abs(q.a-q.b)>1?'t halo':'t');if(num)texts+=badge(no,a,y);if(q.act==='-'){off(q.a)}touch(Math.min(a,b)-14,Math.max(a,b)+14);y+=17}}
   else if(q.t==='note'){var w=l.w+20,h=l.h+12,x;if(q.how==='over'){w=Math.max(w,X[q.b]-X[q.a]+(q.b>q.a?50:0));x=(X[q.a]+X[q.b]-w)/2}else x=q.how==='right'?X[q.a]+14:X[q.a]-14-w;y+=2;notes+='<g transform="translate('+r1(x+w/2)+' '+r1(y+h/2)+')"><path class="note" d="'+poly(rect(w,h),4)+'"/>'+words(l,0,0)+'</g>';touch(x-8,x+w+8);y+=h+14}
   else if(q.t==='open'){s=label(q.kind==='rect'?'':q.kind,99,13,true);y+=4;stack.push({y:y,a:1e9,b:-1e9,k:s,l:l,q:q,cuts:[],d:stack.length});y+=q.kind==='rect'?8:Math.max(s.h,l.h)+16}
   else if(q.t==='else'){f=stack[stack.length-1];if(f){y+=2;f.cuts.push([y,l]);y+=l.w?l.h+12:12}}
   else if(q.t==='close'){f=stack.pop();if(f.a>f.b){f.a=X[0];f.b=X[P.length-1]}var col=f.q.kind==='rect'?/^(rgba?\([\d\s.,%]+\)|#[0-9a-f]{3,8}|[a-z]+)$/i.exec(f.q.text.trim()):null,k0=f.k.w?f.k.w+18:0;f.a=Math.min(f.a,f.b-k0-(col?0:f.l.w)-20);y+=1;touch(f.a-8,f.b+8);bx=[Math.min(bx[0],f.a-2),Math.max(bx[1],f.b+2)];
     frames='<g transform="translate('+r1((f.a+f.b)/2)+' '+r1((f.y+y)/2)+')"><path class="g"'+(col?' style="fill:'+esc(col[1])+';stroke:none;fill-opacity:.35"':'')+' d="'+poly(rect(f.b-f.a,y-f.y),8)+'"/></g>'+frames;
     if(k0){frames+='<g transform="translate('+r1(f.a+k0/2)+' '+r1(f.y+f.k.h/2+4)+')"><path class="tag" d="'+poly([[-k0/2,-f.k.h/2-4],[k0/2,-f.k.h/2-4],[k0/2,f.k.h/2+4],[-k0/2,f.k.h/2+4]],7)+'"/></g>';texts+=words(f.k,f.a+k0/2,f.y+f.k.h/2+4,'t u')}if(!col&&f.l.w)texts+=words(f.l,f.a+k0+8,f.y+f.l.h/2+4,'t l',1);
     each(f.cuts,function(c){frames+='<path class="i dot" d="M'+r1(f.a)+' '+r1(c[0])+'H'+r1(f.b)+'"/>';if(c[1].w)texts+=words(c[1],f.a+10,c[0]+c[1].h/2+4,'t l',1)});left=Math.min(left,0);y+=14}});
  each(P,function(p,i){while(on[i].length)off(i)});y+=6;var last=y,twice=y>560;
  function person(p,i,y0){var h=p.h,yy=y0?y0:hh-h,s='<g transform="translate('+r1(X[i])+' '+r1(yy+h/2)+')">';if(p.actor)s+='<path class="n s" d="'+arc(0,-h/2+7,6,6,0,2*PI,'M')+'Z"/><path class="n s" d="M-12 '+r1(-h/2+26)+arc(0,-h/2+26,12,11,PI,2*PI)+'Z"/>'+words(p.l,0,h/2-p.l.h/2-4);else s+='<path class="n s" d="'+poly(rect(p.w,h),8)+'"/>'+words(p.l,0,0);return s+'</g>'}
  each(P,function(p,i){o+='<path class="i life" d="M'+r1(X[i])+' '+r1(hh)+'V'+r1(last)+'"/>';top+=person(p,i);if(twice)top+=person(p,i,last)});
  bx=[Math.min(bx[0],0),Math.max(bx[1],wide)];var gh=0,back='',tall=last+(twice?hh:0);
  each(groups,function(g){g.x=X[g.a]-P[g.a].w/2-10;g.z=X[g.b]+P[g.b].w/2+10;g.l=label(g.t,g.z-g.x-8,13,true);gh=Math.max(gh,(g.l.w?g.l.h:0)+12);bx=[Math.min(bx[0],g.x),Math.max(bx[1],g.z)]});
  each(groups,function(g){ // those who belong together stand on one ground, with its name above them
   back+='<g transform="translate('+r1((g.x+g.z)/2)+' '+r1((tall+10-gh)/2)+')"><path class="g"'+(g.o.fill?' style="fill:'+esc(g.o.fill)+';fill-opacity:.16;stroke:none"':'')+' d="'+poly(rect(g.z-g.x,tall+10+gh),10)+'"/></g>'+(g.l.w?words(g.l,(g.x+g.z)/2,5-gh+g.l.h/2,'t u'):'')});
  return{w:bx[1]-bx[0],h:tall+gh+(gh?10:0),svg:'<g transform="translate('+r1(-bx[0])+' '+r1(gh)+')">'+back+frames+o+bars+lines1+notes+top+texts+'</g>'}}
 function badge(n,x,y){return'<g transform="translate('+r1(x)+' '+r1(y)+')"><path class="b" d="'+oval(9,9)+'"/><text class="bt" text-anchor="middle" y="4" font-size="11">'+n+'</text></g>'}
 NUM=O.some(function(q){return q.t==='num'});for(max=185;;max-=30){out=build(max);if(out.w<=room||max<110)return out}}

// ---- a map of thoughts, and shares of a whole
function mindmap(text){
 var root=null,stack=[],n=0;each(text.replace(/%%[^\n]*/g,'').split('\n'),function(s,i){if(!i||!s.trim()||/^\s*(:::|::icon)/.test(s))return;var d=/^\s*/.exec(s)[0].replace(/\t/g,'    ').length,t=s.trim(),m,k='round',x;
  each([[/^[^\s(\[{]*\(\(([\s\S]*)\)\)$/,'circle'],[/^[^\s(\[{]*\{\{([\s\S]*)\}\}$/,'hex'],[/^[^\s(\[{]*\)\)([\s\S]*)\(\($/,'hex'],[/^[^\s(\[{]*\)([\s\S]*)\($/,'stadium'],[/^[^\s(\[{]*\[([\s\S]*)\]$/,'rect'],[/^[^\s(\[{]*\(([\s\S]*)\)$/,'round']],function(r){if(!m&&(m=r[0].exec(t))){t=m[1];k=r[1]}});
  x={d:d,t:unquote(t),k:m?k:'',c:[],i:i+1};if(!root){root=x;stack=[x];return}while(stack.length&&stack[stack.length-1].d>=d)stack.pop();if(!stack.length)oops('A map of thoughts has one beginning; this one stands beside it: \u201c'+t.slice(0,30)+'\u201d',i+1);stack[stack.length-1].c.push(x);stack.push(x)});
 if(!root)oops('Nothing is written here yet',1);
 function prep(x,d){x.lv=d;x.n=node(x.k||(d?d>1?'text':'round':'stadium'),label(x.t,d?160:150,d?d>1?15:FS:18,d<1),{});each(x.c,function(c){prep(c,d+1)});x.tall=Math.max(x.n.h+(d>1?4:12),sum(x.c,function(c){return c.tall}))}
 prep(root,0);var L=[],Rr=[],a=0,b=0,all=sum(root.c,function(c){return c.tall}),e='',o='',B=[0,0,0,0];
 each(root.c,function(c){if(a<=0||a+c.tall/2<=all/2){Rr.push(c);a+=c.tall}else{L.push(c);b+=c.tall}});if(!how.both&&root.c.length<3){Rr=root.c;L=[];a=all;b=0}
 function put(x,px,cy,s,i){var w=x.n.w,cx=px+s*w/2;x.x=cx;x.y=cy;B=[Math.min(B[0],cx-w/2),Math.min(B[1],cy-x.n.h/2),Math.max(B[2],cx+w/2),Math.max(B[3],cy+x.n.h/2)];o+='<g class="m'+i%6+'">'+x.n.draw(cx,cy)+'</g>';branch(x,x.c,cx+s*w/2,cy,s,i)}
 function branch(x,l,px,cy,s,i){var y=cy-sum(l,function(c){return c.tall})/2;each(l,function(c,j){var ci=i<0?root.c.indexOf(c):i,q=y+c.tall/2,gx=x.lv?34:48,ex=px+s*gx;e+='<path class="e m'+ci%6+'" style="stroke-width:'+(x.lv?x.lv>1?1.4:1.8:2.6)+'" d="M'+r1(px)+' '+r1(cy)+'C'+r1(px+s*gx*.55)+' '+r1(cy)+' '+r1(px+s*gx*.45)+' '+r1(q)+' '+r1(ex)+' '+r1(q)+'"/>';put(c,ex,q,s,ci);y+=c.tall})}
 branch(root,Rr,root.n.w/2,0,1,-1);branch(root,L,-root.n.w/2,0,-1,-1);o+=root.n.draw(0,0);B=[Math.min(B[0],-root.n.w/2),Math.min(B[1],-root.n.h/2),Math.max(B[2],root.n.w/2),Math.max(B[3],root.n.h/2)];
 return{w:B[2]-B[0],h:B[3]-B[1],svg:'<g transform="translate('+r1(-B[0])+' '+r1(-B[1])+')">'+e+o+'</g>'}}
function pie(st,rest){
 var l=[],data=/showData/.test(rest),title=(/title\s+(.*)$/.exec(rest)||[])[1]||'',all,a=-PI/2,o='',y,r=104,t=null;
 each(st,function(x){var m;if(m=/^title\s+([\s\S]*)$/.exec(x[0])){title=m[1];return}if(x[0]==='showData'){data=true;return}m=/^"([^"]*)"\s*:\s*([\d.]+)$/.exec(x[0]);if(!m)oops('Here should be "a name" : a number, not \u201c'+x[0].slice(0,40)+'\u201d',x[1]);l.push([m[1],+m[2]])});
 all=sum(l,function(x){return x[1]});if(!(all>0))oops('There are no numbers here yet',1);var ks=l.map(function(x){return label(x[0]+(data?'  '+x[1]:''),220,15)}),kw=most(ks,function(k){return k.w},0);if(title)t=label(title,400,17,true);y=t?t.h+16:0;
 each(l,function(x,i){var z=a+x[1]/all*2*PI,mid=(a+z)/2;if(x[1]>0)o+='<path class="s'+i%6+'" d="'+(l.length===1?arc(r,y+r,r,r,0,2*PI,'M'):'M'+r1(r)+' '+r1(y+r)+arc(r,y+r,r,r,a,z,'L'))+'Z"/>';if(x[1]/all>.045)o+='<text class="pt" text-anchor="middle" font-size="14" x="'+r1(r+Math.cos(mid)*r*.68)+'" y="'+r1(y+r+Math.sin(mid)*r*.68+5)+'">'+Math.round(x[1]/all*100)+'%</text>';a=z});
 var ky=y+r-ks.length*26/2+13;each(ks,function(k,i){o+='<rect class="s'+i%6+'" x="'+r1(2*r+34)+'" y="'+r1(ky+i*26-7)+'" width="14" height="14" rx="4"/>'+words(k,2*r+56,ky+i*26,'t',1)});
 var w=2*r+58+kw;if(t)o+=words(t,w/2,t.h/2,'t');return{w:w,h:Math.max(y+2*r,ky+ks.length*26),svg:o}}

W.Diagram=draw1;W.Diagram.sums=SUMS;
function draw1(text,h){
 how=h;var title='',room=h.wide||900,st,m,kind,rest,dir,g,d,skip=0,wide=room;text=String(text).replace(/\r/g,'').replace(/\u00a0/g,' ');
 m=/^\s*---\n([\s\S]*?)\n---[ \t]*\n/.exec(text);if(m){skip=m[0].split('\n').length-1;text=text.slice(m[0].length);m=/^title:\s*(.*)$/m.exec(m[1]);if(m)title=unquote(m[1])}
 try{
 st=lines(text,true);if(!st.length)oops('Nothing is drawn yet. Begin with \u201cflowchart TD\u201d',1);m=/^([\w-]+)\b\s*([\s\S]*)$/.exec(st[0][0]);kind=m?m[1]:'';rest=m?m[2]:'';
 if(kind==='graph'||kind==='flowchart'||kind==='flowchart-elk'){m=/^(TB|TD|BT|RL|LR|[<>^v])(?=\s|$)\s*/i.exec(rest);dir=m?turn(m[1],'TB'):'TB';rest=m?rest.slice(m[0].length):rest;st=st.slice(1);if(rest)st.unshift([rest,1]);g=function(max,to){var z=flowchart(st,room,to||dir);return z};kind='flowchart'}
 else if(/^stateDiagram/.test(kind)){st=lines(text.replace(/[ \t]%%[^\n{][^\n]*/g,''),true).slice(1);g=function(max,to){return states(st,to||'TB')};kind='state'}
 else if(/^classDiagram/.test(kind)){st=lines(text,false).slice(1);g=function(max,to){return classes(st,to||'TB')};kind='class'}
 else if(kind==='erDiagram'){st=lines(text,false).slice(1);g=function(max,to){return entities(st,to||'TB')};kind='er'}
 else if(kind==='sequenceDiagram'){st=lines(text,true).slice(1);d=sequence(st,room);kind='sequence'}
 else if(kind==='mindmap')d=mindmap(text.replace(/^\s*\n/,''));
 else if(kind==='pie')d=pie(st.slice(1),rest);
 else{var e=new Error(/^(gantt|timeline|gitGraph|journey|quadrantChart|xychart|xychart-beta|sankey|sankey-beta|requirementDiagram|C4\w*|block|block-beta|packet|packet-beta|kanban|architecture|architecture-beta|zenuml|radar|radar-beta|treemap|treemap-beta)$/.test(kind)?'This kind of diagram is not drawn yet: '+kind:'It should begin with the kind of diagram, such as \u201cflowchart TD\u201d or \u201csequenceDiagram\u201d');e.line=st[0][1];e.other=true;throw e}
 if(g){d=g();dir=d.dir;if(!d.nodes.length)oops('Nothing is drawn yet',1);if(d.nodes.length>600)oops('This is too large to draw',1);d=graph(d,room);if(/LR|RL/.test(dir)&&d.w>room*1.75){var v=g(0,'TB');v.dir='TB';each(v.boxes,function(b){b.dir=''});v=graph(v,room);if(v.w<=room*1.1)d=v}} // too long for the screen: rather downwards than too small to read
 }catch(e){if(e.line)e.line+=skip;throw e}
 var t=title?label(title,Math.max(d.w,240),18,true):null,th=t?t.h+18:0,w=Math.ceil(Math.max(d.w,t?t.w:0)+4),hh=Math.ceil(d.h+th+4);
 return{kind:kind,w:w,h:hh,svg:'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 '+w+' '+hh+'" role="img">'+(t?words(t,w/2,t.h/2+2,'t'):'')+'<g transform="translate('+r1((w-d.w)/2)+' '+r1(th+2)+')">'+d.svg+'</g></svg>'}}
})(window);
