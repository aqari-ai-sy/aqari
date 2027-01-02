(async function loadAqariRoute(){
 const loading=document.querySelector('body main');
 if(loading)loading.textContent='جارٍ تحميل القسم…';
 const showError=message=>{
  document.body.innerHTML='';
  const box=document.createElement('main');
  box.style.cssText='min-height:100vh;display:grid;place-items:center;padding:24px;background:#09090b;color:#f0d49b;font:16px Tahoma,Arial,sans-serif;text-align:center;direction:rtl';
  box.textContent=message;
  document.body.append(box);
 };
 try{
  const response=await fetch('/aqari/index.html',{cache:'no-store'});
  if(!response.ok)throw new Error('HTTP '+response.status);
  let html=await response.text();
  if(!/<base\b/i.test(html))html=html.replace(/<head(\s[^>]*)?>/i,head=>head+'<base href="/aqari/">');
  if(!/<base\b/i.test(html))throw new Error('تعذر ضبط المسار الأساسي لملفات الموقع.');
  document.open();
  document.write(html);
  document.close();
 }catch(error){
  showError('تعذر تحميل القسم حالياً. أعد المحاولة بعد قليل. '+(error.message||''));
 }
})();