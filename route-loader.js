(function loadAqariRoute(){
 const basePath='/aqari/';
 const showError=message=>{
  document.body.innerHTML='';
  const box=document.createElement('main');
  box.style.cssText='min-height:100vh;display:grid;place-items:center;padding:24px;background:#09090b;color:#f0d49b;font:16px Tahoma,Arial,sans-serif;text-align:center;direction:rtl';
  box.textContent=message;
  document.body.append(box);
 };
 const loading=document.querySelector('body main');
 if(loading)loading.textContent='جارٍ تحميل القسم…';
 (async()=>{
  try{
   const indexUrl=new URL('index.html',new URL(basePath,location.origin)).href;
   const response=await fetch(indexUrl,{cache:'no-store',credentials:'same-origin'});
   if(!response.ok)throw new Error('HTTP '+response.status);
   let html=await response.text();
   if(!/<head\b[^>]*>/i.test(html))throw new Error('ملف الصفحة الرئيسية لا يحتوي على head صالح.');
   html=html.replace(/<base\b[^>]*>/gi,'');
   html=html.replace(/<head\b[^>]*>/i,head=>head+'\n<base href="'+basePath+'">');
   document.open();
   document.write(html);
   document.close();
  }catch(error){
   showError('تعذر تحميل القسم حالياً. أعد المحاولة بعد قليل. '+(error&&error.message?error.message:''));
  }
 })();
})();