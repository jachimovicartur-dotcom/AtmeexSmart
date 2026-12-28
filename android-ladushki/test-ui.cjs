const fs=require('fs'),path=require('path'),cp=require('child_process'),assert=require('assert');
const dir=path.join(__dirname,'app/src/main/assets'),file=path.join(dir,'index-test.html');
const test=`<script>
try{
 window.Ladushki={say:s=>window.lastSpeech=s,stop:()=>{}};
 for(let i=0;i<4;i++){
  document.querySelectorAll('.mode')[i].click();
  if(lastSpeech!==q.prompt)throw Error('no prompt');
  for(let n=0;n<5;n++){
   const buttons=document.querySelectorAll('.answer');
   if(buttons.length!==3)throw Error('choice count');
   if(mode==='count'){
    const apples=document.querySelectorAll('#art .apple');
    if(apples.length!==Number(q.answer[0]))throw Error('incorrect apple count');
    for(const a of apples){
      const body=a.querySelector('.apple-body');
      if(!body||body.getAttribute('fill')!=='#E83E34'||getComputedStyle(body).fill!=='rgb(232, 62, 52)'||a.querySelector('[id]')||a.innerHTML.includes('url(#'))throw Error('apple body fill regression');
    }
   }
   buttons[q.choices.findIndex(x=>x[0]!==q.answer[0])].click();
   if(stars!==n)throw Error('wrong choice scored');
   buttons[q.choices.findIndex(x=>x[0]===q.answer[0])].click();
   if(stars!==n+1)throw Error('correct choice not scored');
   document.getElementById('next').click();
  }
  if(showing!=='finish')throw Error('no reward');
  document.getElementById('choose').click();
  if(showing!=='home')throw Error('navigation failed');
 }
 document.getElementById('sound').click();
 if(!muted)throw Error('mute failed');
 document.body.setAttribute('data-ui-test','passed');
}catch(e){document.body.setAttribute('data-ui-test','failed: '+e.message);}
</script>`;
try{
 fs.writeFileSync(file,fs.readFileSync(path.join(dir,'index.html'),'utf8').replace('</body>',test+'</body>'));
 const out=cp.execFileSync(process.env.CHROME || 'google-chrome',['--headless','--no-sandbox','--disable-gpu','--virtual-time-budget=1000','--dump-dom','file://'+file],{encoding:'utf8',timeout:20000,stdio:['ignore','pipe','ignore']});
 assert(out.includes('data-ui-test="passed"'),out.match(/data-ui-test="[^"]+"/)?.[0]||'UI test did not run');
 console.log('Browser UI tests passed all four modes');
}finally{fs.rmSync(file,{force:true});}
