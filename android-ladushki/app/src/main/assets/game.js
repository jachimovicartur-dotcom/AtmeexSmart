(function(g){
 const COLORS=[['red','красный','#e84242'],['blue','синий','#2584ef'],['yellow','жёлтый','#ffcf23'],['green','зелёный','#41a84a'],['orange','оранжевый','#f78d32'],['purple','фиолетовый','#a263cd']];
 const SHAPES=[['circle','круг'],['square','квадрат'],['triangle','треугольник'],['star','звезду'],['heart','сердечко'],['oval','овал']];
 const ANIMALS=[['cow','корову','му-у','корова'],['cat','кошку','мяу','кошка'],['dog','собаку','гав-гав','собака'],['sheep','овечку','бе-е','овечка'],['horse','лошадку','и-го-го','лошадка'],['duck','уточку','кря-кря','уточка']];
 const COUNTS=[1,2,3,4,5];
 function shuffle(xs,rng=Math.random){let a=xs.slice();for(let i=a.length-1;i>0;i--){let j=Math.floor(rng()*(i+1));[a[i],a[j]]=[a[j],a[i]]}return a;}
 function makeRound(mode,previous=null,rng=Math.random){
  let pool=mode==='color'?COLORS:mode==='shape'?SHAPES:mode==='animal'?ANIMALS:COUNTS.map(n=>[String(n),String(n)]);
  const candidates=pool.filter(x=>x[0]!==previous), answer=shuffle(candidates,rng)[0];
  const choices=shuffle([answer,...shuffle(pool.filter(x=>x[0]!==answer[0]),rng).slice(0,2)],rng);
  let prompt=mode==='color'?'Найди '+answer[1]+' цвет':mode==='shape'?'Найди '+answer[1]:mode==='animal'?(rng()<.4?'Кто говорит «'+answer[2]+'»?':'Найди '+answer[1]):'Сколько яблок?';
  return {mode,prompt,answer,choices};
 }
 function judge(round,choice){return round.choices.some(x=>x[0]===choice)&&choice===round.answer[0];}
 const api={COLORS,SHAPES,ANIMALS,makeRound,judge,shuffle};
 if(typeof module==='object')module.exports=api;else g.Game=api;
})(typeof window!=='undefined'?window:globalThis);
