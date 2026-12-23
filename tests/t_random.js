var seed=+(PART||1)+1;function rnd(n){seed=(seed*1103515245+12345)%2147483648;return Math.floor(seed/65536)%n}
var BITS=['word — żółć „x”','# Head ż','- item\n- two','> quote','$$\nx\n$$','a $y$ b','| a | b |\n|---|---|\n| 1 | 2 |','```\ncode\n```','- [ ] job','1. x\n2. y','**b** *i*','<div>raw</div>','---','[l](#x)','','[^1]: note','text[^1]','[r]: http://x.y','    code'],i,k,l,j,s,log=[],steps=0;
for(i=0;i<12;i++){s='';for(j=rnd(8);j>=0;j--)s+=BITS[rnd(BITS.length)]+(rnd(4)?'\n\n':'\n');rpc('write','r'+i+'.md',s);App.open(rpc('path','r'+i+'.md'));tick();write(true);if(ed)leave();log=[];
 for(k=0;k<14;k++){l=page().children.filter(function(c){return c.b&&c.b[3]!=='x'});if(!ed&&l.length)tap(l[rnd(l.length)]);if(!area()){tap(page());if(!area())break}
  var t=area();j=rnd(9);t.setSelectionRange(rnd(t.value.length+1),t.value.length);t.setSelectionRange(t.selectionStart,t.selectionStart);log.push(j);steps++;
  if(j<2)typ(BITS[rnd(BITS.length)]);else if(j===2)key('Enter');else if(j===3){t.setSelectionRange(0,0);key('Backspace')}else if(j===4){t.setSelectionRange(0,0);key('ArrowUp')}else if(j===5){t.setSelectionRange(t.value.length,t.value.length);key('ArrowDown')}else if(j===6)id('kit').children[rnd(7)].fire('click');else if(j===7)key('z',{ctrlKey:true});else{t.value='';t.fire('input')}
  if(rnd(3)===0)tick();if(rnd(2)){key('Escape');if(area()||!same('note '+i+' step '+k+' ('+log+')')){ok('source',false,{open:!!area(),src:App.source(0,-1)});break}}}
 key('Escape');App.save(true);tick();if(doc&&!doc.dirty)ok('saved as shown '+i,file().replace(/\r\n?/g,'\n')===App.source(0,-1))}

print('part '+PART+', steps: '+steps);
