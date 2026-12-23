var HERE=scriptArgs[3],TEST=scriptArgs[4],PART=+scriptArgs[5]||0,LOAD=load;
LOAD(HERE+'/tests/dom.js');LOAD(HERE+'/assets/page.js');
try{LOAD(HERE+'/tests/'+TEST)}catch(e){print('FAIL error '+e+'\n'+(e.stack||'').slice(0,900))}
print('BAD '+BAD);
