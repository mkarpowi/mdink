rpc('folder');var L=JSON.parse(rpc('call','files').slice(1)).files,n=0,from=PART,STEP=24,i,at=0,pieces=0;
for(i=from;i<L.length;i+=STEP){App.open(L[i][0]);tick();if(!doc||doc.id!==L[i][0]){ok('opens '+L[i][1],false,id('say').textContent);continue}n++;pieces+=page().children.length;if(!page().textContent.trim()&&file().trim())ok('shows '+L[i][1],false);same(L[i][1]);
 if(n%10===0){id('pen').fire('click');var c=page().children[Math.floor(page().children.length/2)],b=c.b,s=App.source(b[1],b[2]),w=file();tap(c);if(area()){ok('Markdown of a piece of '+L[i][1],area().value===App.source(ed.a,ed.z)||ed.a!==b[1]);key('Escape')}ok('looking changes nothing in '+L[i][1],App.source(0,-1)===w.replace(/\r\n?/g,'\n')&&id('sv').hidden)}}
print('real notes: '+n+', pieces: '+pieces);
