(function(){
'use strict';
const $=id=>document.getElementById(id);
const esc=value=>String(value==null?'':value).replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const money=(amount,currency)=>{
 if(amount==null||amount==='')return 'السعر عند التواصل';
 const unit=currency==='SYP_OLD'?'ليرة سورية قديمة':'ليرة سورية جديدة';
 return Number(amount).toLocaleString('ar-SY')+' '+unit;
};
let currentTab='network';
let cbPreviewUrls=[];
let cached={properties:[],mine:[],requests:[]};
const currentUser=()=>{try{return JSON.parse(localStorage.getItem('aqari_user')||'null')}catch{return null}};
const show=(id,on)=>{const e=$(id);if(e)e.hidden=!on;};
const notice=(message)=>{const e=$('cbNotice');if(e)e.textContent=message||'';};
async function cbLoad(){
 try{const state=await api('/api/co-broking/status');const unavailable=state.coming_soon||!state.enabled;show('cbHero',!unavailable);if(unavailable){show('cbComingSoonGate',true);show('cbLoginGate',false);show('cbBusinessGate',false);show('cbApp',false);const title=$('cbComingSoonTitle'),msg=$('cbComingSoonNotice');if(title)title.textContent=state.coming_soon?'شبكة التحالفات قريباً':'شبكة التحالفات متوقفة مؤقتاً';if(msg)msg.textContent=state.notice||'نعمل على تجهيز الشبكة لتقديم تجربة أفضل للمكاتب العقارية.';return;}show('cbComingSoonGate',false);}catch(e){notice('تعذر التحقق من حالة الشبكة. حاول تحديث الصفحة.');return;}
 const user=currentUser();
 if(!user||!user.token){show('cbLoginGate',true);show('cbApp',false);return;}
 show('cbLoginGate',false);show('cbBusinessGate',false);show('cbApp',true);notice('جارٍ تحميل بيانات الشبكة...');
 try{
  const [network,mine,requests]=await Promise.all([
   api('/api/co-broking/properties'),api('/api/co-broking/mine'),api('/api/co-broking/requests')
  ]);
  cached.properties=network.properties||[];cached.mine=mine.properties||[];cached.requests=requests.requests||[];
  notice('');renderAll();
 }catch(error){
  notice(error.message||'تعذر تحميل الشبكة.');
  if(error.code==='BUSINESS_ACTIVATION_REQUIRED'){
   show('cbApp',false);const gate=$('cbBusinessGate');if(gate){gate.hidden=false;gate.textContent=error.message;}
  }
 }
}
function renderAll(){renderProperties();renderMine();renderRequests();updateTab();}
function updateTab(){
 document.querySelectorAll('[data-cb-tab]').forEach(b=>b.classList.toggle('active',b.dataset.cbTab===currentTab));
 document.querySelectorAll('[data-cb-view]').forEach(v=>v.hidden=v.dataset.cbView!==currentTab);
}
function cbSwitchTab(tab){currentTab=tab;updateTab();if(tab==='requests')loadRequestsOnly();}
async function loadRequestsOnly(){
 try{const d=await api('/api/co-broking/requests');cached.requests=d.requests||[];renderRequests();}
 catch(e){notice(e.message||'تعذر تحميل الطلبات.');}
}
function propertyCard(p,mine){
 const image=Array.isArray(p.image_urls)?p.image_urls.find(u=>/^(?:https:\/\/|data:image\/(?:jpeg|png|webp);base64,)/i.test(String(u))):'';
 const deal=p.deal_type==='rent'?'إيجار':'بيع';
 const status=p.status==='paused'?'متوقف مؤقتاً':p.status==='closed'?'مغلق':'نشط';
 const imageHtml=image?'<img src="'+esc(image)+'" alt="صورة العقار" loading="lazy" style="width:100%;height:155px;object-fit:cover;display:block">':'<div style="height:105px;display:grid;place-items:center;background:linear-gradient(135deg,#282216,#171a1b);color:#d7ad62;font-size:34px">⌂</div>';
 const controls=mine
  ? '<div class="cb-property-foot"><span class="cb-office">طلبات معلّقة: '+Number(p.pending_requests||0)+'</span><select aria-label="حالة العقار" onchange="cbChangeStatus('+Number(p.id)+',this.value)" style="background:#101214;color:#e8d8b7;border:1px solid #50432e;border-radius:9px;padding:8px"><option value="active" '+(p.status==='active'?'selected':'')+'>نشط</option><option value="paused" '+(p.status==='paused'?'selected':'')+'>إيقاف مؤقت</option><option value="closed" '+(p.status==='closed'?'selected':'')+'>إغلاق</option></select></div>'
  : '<div class="cb-property-foot"><span class="cb-office">'+esc(p.office_name||'مكتب عقاري')+'</span><span class="cb-chip">'+deal+'</span></div><textarea class="cb-request-message" id="cbmsg-'+Number(p.id)+'" rows="2" maxlength="1200" placeholder="رسالة مختصرة للمكتب (اختياري)"></textarea><div class="cb-form-actions"><button class="cb-btn primary" type="button" onclick="cbSendRequest('+Number(p.id)+')">طلب شراكة</button></div>';
 return '<article class="cb-property">'+imageHtml+'<div class="cb-property-top"><span class="cb-chip">'+esc(p.property_type)+'</span><h4>'+esc(p.title)+'</h4><div class="cb-property-meta"><span>📍 '+esc(p.governorate)+' · '+esc(p.city)+' · '+esc(p.area)+'</span><span>المساحة '+esc(p.area_m2)+' م²</span></div></div><div class="cb-property-body"><div class="cb-price">'+money(p.price_amount,p.currency)+'</div><div class="cb-details">'+esc(p.details||'لا توجد تفاصيل إضافية.')+'</div><div class="cb-property-foot"><span class="cb-office">'+(mine?status:'عمولة المكتب: '+(p.commission_percent==null?'تُناقش بين المكتبين':esc(p.commission_percent)+'%'))+'</span><span class="cb-chip">'+(Number.isInteger(Number(p.bedrooms))&&p.bedrooms!==null?'غرف '+esc(p.bedrooms):'')+'</span></div>'+controls+'</div></article>';
}
function renderProperties(){
 const root=$('cbNetworkList');if(!root)return;
 root.innerHTML=cached.properties.length?'<div class="cb-grid">'+cached.properties.map(p=>propertyCard(p,false)).join('')+'</div>':'<div class="cb-empty">لا توجد عقارات مطابقة حالياً.<br>جرّب تغيير الفلاتر أو ارجع لاحقاً.</div>';
}
function renderMine(){
 const root=$('cbMineList');if(!root)return;
 root.innerHTML=cached.mine.length?'<div class="cb-grid">'+cached.mine.map(p=>propertyCard(p,true)).join('')+'</div>':'<div class="cb-empty">لم تُدرج أي عقارات بعد. أضف أول عقار إلى شبكة التحالفات.</div>';
}
function renderRequests(){
 const root=$('cbRequestsList');if(!root)return;
 if(!cached.requests.length){root.innerHTML='<div class="cb-empty">لا توجد طلبات شراكة حتى الآن.</div>';return;}
 root.innerHTML=cached.requests.map(r=>{
  const incoming=r.direction==='incoming';
  const other= incoming?(r.requester_office_name||'مكتب متعاون'):(r.owner_office||'المكتب صاحب العقار');
  let action='';
  if(incoming&&r.status==='pending'){
   action='<div class="cb-request-actions"><label class="cb-muted">حصة المكتب المتعاون من العمولة</label><select id="cbshare-'+Number(r.id)+'"><option value="50">50%</option><option value="40">40%</option><option value="45">45%</option><option value="60">60%</option><option value="70">70%</option><option value="30">30%</option></select><button class="cb-btn primary" onclick="cbDecision('+Number(r.id)+',\'accept\')">قبول وتأكيد النسبة</button><button class="cb-btn danger" onclick="cbDecision('+Number(r.id)+',\'reject\')">رفض</button></div>';
  }else if(!incoming&&r.status==='accepted'&&!r.agreement_confirmed){
   action='<div class="cb-request-actions"><button class="cb-btn primary" onclick="cbConfirm('+Number(r.id)+')">تأكيد اتفاق العمولة</button></div>';
  }else if(r.agreement_confirmed){
   action='<div class="cb-confirmed">✓ تم تأكيد الاتفاق من الطرفين · حصتك '+(incoming?esc(r.owner_share_percent):esc(r.requester_share_percent))+'%</div><div class="cb-hidden-contact">بيانات المكتب المقابل: <a href="tel:'+esc(r.revealed_office_phone)+'" style="color:#f0d49b">'+esc(r.revealed_office_phone)+'</a></div>';
  }
  const state={pending:'بانتظار الرد',accepted:'مقبول',rejected:'مرفوض',cancelled:'ملغى'}[r.status]||r.status;
  return '<article class="cb-request"><h4>'+esc(r.property_title)+' · '+(incoming?'طلب وارد':'طلب مرسل')+'</h4><p>المكتب: '+esc(other)+' · الحالة: '+state+'</p><p>المنطقة: '+esc(r.governorate)+' / '+esc(r.city)+' / '+esc(r.area)+'</p>'+(r.message?'<p>رسالة المكتب: '+esc(r.message)+'</p>':'')+(r.status==='accepted'?'<p>تقسيم العمولة: المكتب صاحب العقار '+esc(r.owner_share_percent)+'% · المكتب المتعاون '+esc(r.requester_share_percent)+'%</p>':'')+action+'</article>';
 }).join('');
}
async function cbRefresh(){
 notice('جارٍ تحديث البيانات...');
 try{
  const [n,m,q]=await Promise.all([api('/api/co-broking/properties'),api('/api/co-broking/mine'),api('/api/co-broking/requests')]);
  cached.properties=n.properties||[];cached.mine=m.properties||[];cached.requests=q.requests||[];notice('تم تحديث البيانات.');renderAll();
 }catch(e){notice(e.message||'تعذر تحديث البيانات.');}
}
async function cbApplyFilters(){
 const params=new URLSearchParams();
 const gov=$('cbFilterGovernorate')?.value.trim(),city=$('cbFilterCity')?.value.trim(),type=$('cbFilterType')?.value,deal=$('cbFilterDeal')?.value;
 if(gov)params.set('governorate',gov);if(city)params.set('city',city);if(type)params.set('propertyType',type);if(deal)params.set('dealType',deal);
 try{notice('جارٍ البحث...');const d=await api('/api/co-broking/properties?'+params.toString());cached.properties=d.properties||[];notice('');renderProperties();}
 catch(e){notice(e.message||'تعذر البحث.');}
}
async function cbSendRequest(id){
 const box=$('cbmsg-'+id);const message=box?box.value:'';
 try{const d=await apiOnce('/api/co-broking/properties/'+id+'/requests',{method:'POST',body:JSON.stringify({message})});notice(d.message||'تم إرسال الطلب.');await cbRefresh();}
 catch(e){notice(e.message||'تعذر إرسال طلب الشراكة.');}
}
async function cbChangeStatus(id,status){
 try{await apiOnce('/api/co-broking/properties/'+id+'/status',{method:'PUT',body:JSON.stringify({status})});notice('تم تحديث حالة العقار.');await cbRefresh();}
 catch(e){notice(e.message||'تعذر تحديث حالة العقار.');await cbRefresh();}
}
async function cbDecision(id,decision){
 try{
  const share=$('cbshare-'+id);
  const body={decision};if(decision==='accept')body.requesterSharePercent=Number(share?.value??50);
  const d=await apiOnce('/api/co-broking/requests/'+id+'/decision',{method:'POST',body:JSON.stringify(body)});
  notice(d.message||'تم تحديث الطلب.');await cbRefresh();
 }catch(e){notice(e.message||'تعذر تنفيذ القرار.');}
}
async function cbConfirm(id){
 try{const d=await apiOnce('/api/co-broking/requests/'+id+'/confirm',{method:'POST',body:JSON.stringify({})});notice(d.message||'تم تأكيد الاتفاق.');await cbRefresh();}
 catch(e){notice(e.message||'تعذر تأكيد الاتفاق.');}
}
async function cbCompressImage(file){
 if(!/^image\/(?:jpeg|png|webp)$/i.test(file.type))throw new Error('اختر صور JPEG أو PNG أو WEBP فقط.');
 if(file.size>15*1024*1024)throw new Error('حجم الصورة الواحدة كبير جداً.');
 const url=URL.createObjectURL(file);
 try{
  const img=await new Promise((resolve,reject)=>{const el=new Image();el.onload=()=>resolve(el);el.onerror=()=>reject(new Error('تعذر قراءة إحدى الصور.'));el.src=url;});
  const scale=Math.min(1,900/img.width,700/img.height);
  const canvas=document.createElement('canvas');canvas.width=Math.max(1,Math.round(img.width*scale));canvas.height=Math.max(1,Math.round(img.height*scale));
  const ctx=canvas.getContext('2d');if(!ctx)throw new Error('تعذر تجهيز الصور على هذا الجهاز.');
  ctx.drawImage(img,0,0,canvas.width,canvas.height);
  const data=canvas.toDataURL('image/jpeg',0.68);
  if(data.length>360000)throw new Error('إحدى الصور أكبر من الحد المسموح بعد الضغط.');
  return data;
 }finally{URL.revokeObjectURL(url);}
}
async function cbCreateProperty(event){
 event.preventDefault();
 const val=id=>$(id)?.value?.trim()||'';
 const body={
  title:val('cbTitle'),propertyType:val('cbPropertyType'),dealType:val('cbDealType'),
  governorate:val('cbGovernorate'),city:val('cbCity'),area:val('cbArea'),areaM2:val('cbAreaM2'),
  bedrooms:val('cbBedrooms')||null,bathrooms:val('cbBathrooms')||null,
  priceAmount:val('cbPrice')||null,currency:val('cbCurrency')||null,
  commissionPercent:val('cbCommission')||null,details:val('cbDetails'),imageUrls:[]
 };
 const externalImages=val('cbImageUrls').split(/\r?\n/).map(x=>x.trim()).filter(Boolean);
 const files=Array.from($('cbImageFiles')?.files||[]).slice(0,6);
 if(externalImages.length+files.length>6){notice('الحد الأقصى 6 صور للعقار.');return;}
 try{body.imageUrls=[...externalImages,...await Promise.all(files.map(cbCompressImage))];}
 catch(imageError){notice(imageError.message||'تعذر تجهيز الصور.');return;}
 const btn=$('cbCreateButton');if(btn)btn.disabled=true;
 try{
  const d=await apiOnce('/api/co-broking/properties',{method:'POST',body:JSON.stringify(body)});
  notice(d.message||'تم إدراج العقار.');$('cbPropertyForm')?.reset();cbClearImagePreview();cbSwitchTab('mine');await cbRefresh();
 }catch(e){notice(e.message||'تعذر إدراج العقار.');}
 finally{if(btn)btn.disabled=false;}
}
window.cbSwitchTab=cbSwitchTab;
window.cbRefresh=cbRefresh;
window.cbApplyFilters=cbApplyFilters;
window.cbSendRequest=cbSendRequest;
window.cbChangeStatus=cbChangeStatus;
window.cbDecision=cbDecision;
window.cbConfirm=cbConfirm;
window.cbCreateProperty=cbCreateProperty;
window.loadCoBroking=cbLoad;
function cbClearImagePreview(){cbPreviewUrls.forEach(URL.revokeObjectURL);cbPreviewUrls=[];const root=$('cbImagePreview');if(root)root.innerHTML='';}
document.addEventListener('DOMContentLoaded',()=>{
 const form=$('cbPropertyForm');if(form)form.addEventListener('submit',cbCreateProperty);
 const input=$('cbImageFiles'),preview=$('cbImagePreview');
 if(input&&preview)input.addEventListener('change',()=>{cbClearImagePreview();Array.from(input.files||[]).slice(0,6).forEach(file=>{const url=URL.createObjectURL(file);cbPreviewUrls.push(url);const img=document.createElement('img');img.src=url;img.alt=file.name;img.loading='lazy';preview.append(img);});});
});
})();
