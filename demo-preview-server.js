const express = require('express');
const crypto = require('crypto');
const bcrypt = require('bcryptjs');
const path = require('path');

const app = express();
app.disable('x-powered-by');
app.use(express.json({ limit: '14mb' }));
app.use((req,res,next)=>{res.set('X-Content-Type-Options','nosniff');next();});

// Isolated, disposable in-memory demo data. This preview never connects to production.
const users = new Map();
const properties = [];
const otpChallenges = new Map();
const sessions = new Map();
let nextPropertyId = 1;
const BUSINESS_CODE = String(process.env.DEMO_BUSINESS_CODE || 'AQARI7965+');

function phoneOf(value) { return String(value || '').replace(/[^\d+]/g,'').slice(0,20); }
function issueToken(phone) {
  const token = crypto.randomBytes(32).toString('hex');
  sessions.set(token, { phone, expires: Date.now() + 30*86400000 });
  return token;
}
function auth(req,res,next) {
  const token = String(req.headers.authorization || '').replace(/^Bearer\s+/i,'');
  const session = sessions.get(token);
  if (!session || session.expires < Date.now()) return res.status(401).json({error:'سجّل الدخول لمتابعة هذه العملية'});
  req.userPhone = session.phone;
  next();
}
function cleanProperty(p) {
  return {
    id:p.id, property_type:p.property_type, deal_type:p.deal_type, address:p.address,
    city:p.city || '', floor:p.floor || '', rooms:p.rooms || '', area:p.area || '',
    finish:p.finish || '', deed:p.deed || '', price:Number(p.price),
    contact_phone:p.contact_phone, details:p.details || '', images:p.images || [],
    created_at:p.created_at, owner_phone:p.owner_phone
  };
}
app.get('/health', (_req,res)=>res.json({ok:true,api:'online',mode:'isolated-demo-memory',database:'not-required',ai:'not-configured'}));

app.post('/api/send-otp', (req,res)=>{
  const phone=phoneOf(req.body?.phone), purpose=String(req.body?.purpose||'register');
  if(phone.replace(/\D/g,'').length<8) return res.status(400).json({error:'رقم الهاتف غير صالح'});
  if(!['register','password_reset','phone_change'].includes(purpose)) return res.status(400).json({error:'الغرض غير صالح'});
  const verificationId=crypto.randomUUID();
  otpChallenges.set(verificationId,{phone,purpose,code:'123456',expires:Date.now()+10*60*1000});
  res.json({success:true,verificationId,expiresIn:600,demoMode:true});
});

app.post('/api/demo/register', async (req,res)=>{
  const b=req.body||{}, phone=phoneOf(b.phone), id=String(b.verificationId||''), otp=otpChallenges.get(id);
  const name=String(b.name||'').trim(), password=String(b.password||''), type=String(b.accountType||'personal');
  if(!phone || name.length<2 || password.length<6 || !['personal','business'].includes(type)) return res.status(400).json({error:'أكمل بيانات التسجيل بشكل صحيح'});
  if(!otp || otp.phone!==phone || otp.purpose!=='register' || otp.expires<Date.now() || String(b.code||'')!==otp.code) return res.status(400).json({error:'رمز التجربة غير صحيح أو منتهي الصلاحية. استخدم 123456'});
  if(users.has(phone)) return res.status(409).json({error:'هذا الرقم مسجل مسبقاً في النسخة التجريبية'});
  const user={phone,name,passwordHash:await bcrypt.hash(password,10),accountType:type,businessVerified:false,createdAt:new Date().toISOString()};
  users.set(phone,user); otpChallenges.delete(id);
  res.json({success:true,phone,name,accountType:type,businessVerified:false,token:issueToken(phone)});
});
app.post('/api/demo/login', async (req,res)=>{
  const phone=phoneOf(req.body?.phone), user=users.get(phone);
  if(!user) return res.status(404).json({error:'هذا الرقم غير مسجل في النسخة التجريبية'});
  if(!await bcrypt.compare(String(req.body?.password||''),user.passwordHash)) return res.status(400).json({error:'رقم الهاتف أو كلمة المرور غير صحيحة'});
  res.json({success:true,phone,name:user.name,accountType:user.accountType,businessVerified:user.businessVerified,token:issueToken(phone)});
});
app.get('/api/demo/account',auth,(req,res)=>{
  const u=users.get(req.userPhone); if(!u)return res.status(404).json({error:'الحساب التجريبي غير موجود'});
  res.json({success:true,accountType:u.accountType,businessVerified:u.businessVerified});
});
app.post('/api/demo/account',auth,(req,res)=>{
  const u=users.get(req.userPhone), type=String(req.body?.accountType||'');
  if(!u)return res.status(404).json({error:'الحساب التجريبي غير موجود'});
  if(!['personal','business'].includes(type))return res.status(400).json({error:'نوع الحساب غير صالح'});
  u.accountType=type;
  res.json({success:true,accountType:u.accountType,businessVerified:u.businessVerified});
});
app.post('/api/demo/verify-business',auth,(req,res)=>{
  const u=users.get(req.userPhone), provided=Buffer.from(String(req.body?.code||'')), expected=Buffer.from(BUSINESS_CODE);
  if(!u)return res.status(404).json({error:'الحساب التجريبي غير موجود'});
  if(provided.length!==expected.length || !crypto.timingSafeEqual(provided,expected))return res.status(400).json({error:'كود التوثيق غير صحيح'});
  u.accountType='business';u.businessVerified=true;
  res.json({success:true,accountType:u.accountType,businessVerified:true});
});
app.get('/api/demo/properties',(_req,res)=>{
  res.set('Cache-Control','no-store');
  res.json({success:true,properties:properties.slice().sort((a,b)=>b.created_at.localeCompare(a.created_at)).map(cleanProperty)});
});
app.post('/api/demo/properties',auth,(req,res)=>{
  const u=users.get(req.userPhone), b=req.body||{}, type=String(b.property_type||''), deal=String(b.deal_type||''), val=k=>String(b[k]??'').trim();
  if(!u)return res.status(404).json({error:'الحساب التجريبي غير موجود'});
  if(u.accountType!=='business')return res.status(403).json({error:'النشر متاح للحساب التجاري فقط'});
  if(!u.businessVerified)return res.status(403).json({error:'يجب توثيق الحساب التجاري قبل النشر'});
  if(!['apartment','shop','land_build','land_agri','office'].includes(type)||!['sale','rent'].includes(deal))return res.status(400).json({error:'نوع العقار أو العملية غير صالح'});
  if(['land_build','land_agri'].includes(type)&&deal!=='sale')return res.status(400).json({error:'الأراضي متاحة للبيع فقط'});
  const required=['address','price','contact_phone'];
  if(['apartment','shop'].includes(type))required.push('city');
  if(type==='apartment'){required.push('floor','rooms','finish');if(deal==='sale')required.push('area','deed')}
  if(type==='shop'){required.push('area','finish');if(deal==='sale')required.push('deed')}
  if(['land_build','land_agri'].includes(type))required.push('area','deed');
  if(type==='office')required.push('floor','rooms','area','finish');
  if(required.some(k=>!val(k)))return res.status(400).json({error:'يرجى تعبئة جميع الحقول المطلوبة لهذا النوع من العقارات'});
  const price=Number(val('price')); if(!Number.isFinite(price)||price<=0)return res.status(400).json({error:'أدخل سعراً صحيحاً أكبر من صفر'});
  const phone=val('contact_phone').replace(/[\s()-]/g,'');if(!/^\+?[0-9]{8,16}$/.test(phone))return res.status(400).json({error:'رقم التواصل غير صالح'});
  const imgs=Array.isArray(b.images)?b.images:[];if(imgs.length>8||imgs.some(x=>typeof x!=='string'||!/^data:image\/(jpeg|jpg|png|webp);base64,/i.test(x)))return res.status(400).json({error:'صور العقار غير صالحة'});
  if(imgs.reduce((n,x)=>n+x.length,0)>11*1024*1024)return res.status(413).json({error:'حجم الصور الإجمالي أكبر من المسموح'});
  const p={id:nextPropertyId++,owner_phone:u.phone,property_type:type,deal_type:deal,address:val('address'),city:val('city'),floor:val('floor'),rooms:val('rooms'),area:val('area'),finish:val('finish'),deed:val('deed'),price,contact_phone:phone,details:val('details'),images:imgs,created_at:new Date().toISOString()};
  properties.push(p);res.status(201).json({success:true,property:cleanProperty(p)});
});

app.post('/api/reset-password', async (req,res)=>{
  const b=req.body||{}, phone=phoneOf(b.phone), id=String(b.verificationId||''), otp=otpChallenges.get(id), next=String(b.newPassword||'');
  if(!otp||otp.phone!==phone||otp.purpose!=='password_reset'||otp.expires<Date.now()||String(b.code||'')!==otp.code)return res.status(400).json({error:'رمز التحقق غير صحيح أو منتهي الصلاحية. استخدم 123456'});
  const u=users.get(phone);if(!u)return res.status(404).json({error:'هذا الرقم غير مسجل في النسخة التجريبية'});
  if(next.length<6)return res.status(400).json({error:'كلمة المرور يجب ألا تقل عن 6 أحرف'});
  u.passwordHash=await bcrypt.hash(next,10);otpChallenges.delete(id);
  res.json({success:true});
});

// Other public endpoints used by the original shell. Return safe demo defaults.
app.get('/api/agencies',(_req,res)=>res.json({success:true,agencies:[]}));
app.get('/api/ads',(_req,res)=>res.json({success:true,ads:[]}));
app.get('/api/popups',(_req,res)=>res.json({success:true,popups:[]}));
app.get('/api/banner',(_req,res)=>res.json({success:true,banner:{enabled:false}}));
app.get('/api/get-rate',(_req,res)=>res.status(503).json({error:'سعر الصرف غير متاح في وضع المعاينة'}));
app.post('/api/chat',(_req,res)=>res.json({reply:'وضع المعاينة التجريبية لا يشغّل نموذج الذكاء الاصطناعي حالياً. سوق العقارات والتسجيل والتوثيق والنشر تعمل محلياً ضمن بيانات التجربة.'}));
app.post('/api/referrals/visit',(_req,res)=>res.json({success:true}));

app.use(express.static(__dirname,{index:'index.html',dotfiles:'deny'}));
app.get('*',(req,res)=>res.sendFile(path.join(__dirname,'index.html')));
const port=process.env.PORT||3000;
app.listen(port,'0.0.0.0',()=>console.log('Aqari isolated demo preview listening on '+port));
