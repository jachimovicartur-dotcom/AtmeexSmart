const assert=require('node:assert/strict'), G=require('./app/src/main/assets/game.js');
for(const mode of ['color','shape','animal','count']){
 let prev=null; const seen=new Set();
 for(let i=0;i<500;i++){
  const q=G.makeRound(mode,prev);assert.equal(q.choices.length,3);assert.equal(new Set(q.choices.map(x=>x[0])).size,3);assert.notEqual(q.answer[0],prev);
  assert.equal(q.choices.filter(x=>G.judge(q,x[0])).length,1);assert(!G.judge(q,'invalid'));assert(q.prompt.length>0);prev=q.answer[0];seen.add(prev);
 }
 assert.equal(seen.size,mode==='count'?5:6);
}
console.log('All four quiz modes passed 2000 random rounds');
