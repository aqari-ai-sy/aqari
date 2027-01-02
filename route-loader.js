(function loadAqariRoute(){
 const basePath='/aqari/';
 const section=location.pathname.replace(/\\/+$/,'').split('/').pop();
 if(!section||section==='aqari')return;
 location.replace(basePath+'?aqariPage='+encodeURIComponent(section));
})();