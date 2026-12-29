'use strict';
function registerCoBrokingRoutes(app, { pool, requireSession, requireBusinessAccount, requireAdmin, requireOwnerAdmin, reverseRequestsSchemaReady }) {
  const schemaReady = (async () => {
    if (reverseRequestsSchemaReady) await reverseRequestsSchemaReady;
    await pool.query(`
      CREATE TABLE IF NOT EXISTS aqari_cobroking_properties (
        id BIGSERIAL PRIMARY KEY, owner_phone TEXT NOT NULL, office_name VARCHAR(140) NOT NULL,
        title VARCHAR(180) NOT NULL, property_type VARCHAR(60) NOT NULL,
        deal_type VARCHAR(12) NOT NULL CHECK (deal_type IN ('sale','rent')),
        governorate VARCHAR(80) NOT NULL, city VARCHAR(100) NOT NULL, area VARCHAR(120) NOT NULL,
        area_m2 NUMERIC(12,2) NOT NULL CHECK (area_m2 > 0),
        bedrooms INTEGER CHECK (bedrooms IS NULL OR bedrooms BETWEEN 0 AND 50),
        bathrooms INTEGER CHECK (bathrooms IS NULL OR bathrooms BETWEEN 0 AND 30),
        price_amount NUMERIC(18,2) CHECK (price_amount IS NULL OR price_amount >= 0),
        currency VARCHAR(12) CHECK (currency IS NULL OR currency IN ('SYP_NEW','SYP_OLD')),
        commission_percent NUMERIC(5,2) CHECK (commission_percent IS NULL OR commission_percent BETWEEN 0 AND 100),
        details TEXT NOT NULL DEFAULT '', image_urls JSONB NOT NULL DEFAULT '[]'::jsonb,
        status VARCHAR(12) NOT NULL DEFAULT 'active' CHECK (status IN ('active','paused','closed')),
        created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(), updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
      )
    `);
    await pool.query(`
      CREATE TABLE IF NOT EXISTS aqari_cobroking_requests (
        id BIGSERIAL PRIMARY KEY,
        property_id BIGINT NOT NULL REFERENCES aqari_cobroking_properties(id) ON DELETE CASCADE,
        requester_phone TEXT NOT NULL, message VARCHAR(1200) NOT NULL DEFAULT '',
        status VARCHAR(12) NOT NULL DEFAULT 'pending' CHECK (status IN ('pending','accepted','rejected','cancelled')),
        owner_share_percent NUMERIC(5,2), requester_share_percent NUMERIC(5,2),
        owner_confirmed_at TIMESTAMPTZ, requester_confirmed_at TIMESTAMPTZ,
        created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(), updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
        UNIQUE (property_id, requester_phone)
      )
    `);
    await pool.query(`CREATE INDEX IF NOT EXISTS aqari_cobroking_properties_search_idx ON aqari_cobroking_properties (status, governorate, city, property_type, deal_type, created_at DESC)`);
    await pool.query(`CREATE INDEX IF NOT EXISTS aqari_cobroking_properties_owner_idx ON aqari_cobroking_properties (owner_phone, created_at DESC)`);
    await pool.query(`CREATE INDEX IF NOT EXISTS aqari_cobroking_requests_owner_idx ON aqari_cobroking_requests (status, created_at DESC)`);
    await pool.query(`CREATE INDEX IF NOT EXISTS aqari_cobroking_requests_requester_idx ON aqari_cobroking_requests (requester_phone, created_at DESC)`);
    await pool.query('ALTER TABLE aqari_cobroking_properties ADD COLUMN IF NOT EXISTS admin_suspended BOOLEAN NOT NULL DEFAULT FALSE');
    await pool.query('ALTER TABLE aqari_cobroking_requests ADD COLUMN IF NOT EXISTS admin_suspended BOOLEAN NOT NULL DEFAULT FALSE');
    await pool.query("CREATE TABLE IF NOT EXISTS aqari_cobroking_settings (id SMALLINT PRIMARY KEY DEFAULT 1 CHECK (id=1), enabled BOOLEAN NOT NULL DEFAULT TRUE, coming_soon BOOLEAN NOT NULL DEFAULT FALSE, notice TEXT NOT NULL DEFAULT '', updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW())");
    await pool.query('INSERT INTO aqari_cobroking_settings(id) VALUES(1) ON CONFLICT(id) DO NOTHING');
    await pool.query("CREATE TABLE IF NOT EXISTS aqari_cobroking_office_controls (phone TEXT PRIMARY KEY, suspended BOOLEAN NOT NULL DEFAULT FALSE, reason TEXT NOT NULL DEFAULT '', updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW())");
    await pool.query('SELECT 1 FROM user_notifications LIMIT 0');
  })();
  schemaReady.catch(error => console.error('[Co-Broking] Schema initialization failed:', error.message));

  const clean = (v,max) => String(v == null ? '' : v).trim().slice(0,max);
  const idOf = v => { const n=Number(v); return Number.isSafeInteger(n)&&n>0?n:null; };
  const numOrNull = v => { if(v===''||v==null)return null; const n=Number(v); return Number.isFinite(n)?n:NaN; };
  const officeFor = async phone => {
    const r=await pool.query("SELECT name,governorate FROM users WHERE phone=$1 AND account_type='business' AND is_business_account=TRUE AND (business_subscription_expires_at IS NULL OR business_subscription_expires_at>NOW())",[phone]);
    return r.rows[0]||null;
  };
  const fail = (res,error,label) => {
    console.error('[Co-Broking] '+label+':',error?.message||error);
    return res.status(500).json({success:false,error:'تعذر تنفيذ العملية حالياً. حاول مجدداً بعد قليل.'});
  };
  const ensureOfficeAllowed=async(req,res,next)=>{
    try{
      await schemaReady;
      const settings=await pool.query('SELECT enabled,coming_soon FROM aqari_cobroking_settings WHERE id=1');
      if(!settings.rows[0]?.enabled||settings.rows[0]?.coming_soon)return res.status(503).json({success:false,code:'NETWORK_UNAVAILABLE',error:'شبكة التحالفات غير متاحة حالياً.'});
      const q=await pool.query('SELECT reason FROM aqari_cobroking_office_controls WHERE phone=$1 AND suspended=TRUE',[req.authPhone]);
      if(q.rowCount)return res.status(403).json({success:false,code:'OFFICE_SUSPENDED',error:'مشاركة مكتبك معلّقة إدارياً في شبكة التحالفات. '+(q.rows[0].reason||'راجع الإدارة للتفاصيل.')});
      next();
    }catch(e){return fail(res,e,'office access check');}
  };
  const guard=[requireSession,requireBusinessAccount,ensureOfficeAllowed];
  const noStore=(_req,res,next)=>{res.set('Cache-Control','no-store');next();};
  app.get('/api/co-broking/status',noStore,async(_req,res)=>{
    try{await schemaReady;const q=await pool.query('SELECT enabled,coming_soon,notice FROM aqari_cobroking_settings WHERE id=1');res.json({success:true,...(q.rows[0]||{enabled:true,coming_soon:false,notice:''})});}
    catch(e){return fail(res,e,'public status');}
  });
  app.get('/api/admin/co-broking',requireAdmin,requireOwnerAdmin,noStore,async(_req,res)=>{
    try{
      await schemaReady;
      const [settings,properties,requests,offices]=await Promise.all([
        pool.query('SELECT enabled,coming_soon,notice,updated_at FROM aqari_cobroking_settings WHERE id=1'),
        pool.query('SELECT p.*,u.name AS account_name,u.phone AS contact_phone FROM aqari_cobroking_properties p LEFT JOIN users u ON u.phone=p.owner_phone ORDER BY p.created_at DESC LIMIT 500'),
        pool.query('SELECT q.*,p.title AS property_title,p.owner_phone,p.office_name AS owner_office,p.governorate,p.city,a.name AS owner_name,b.name AS requester_name,b.phone AS requester_phone FROM aqari_cobroking_requests q JOIN aqari_cobroking_properties p ON p.id=q.property_id LEFT JOIN users a ON a.phone=p.owner_phone LEFT JOIN users b ON b.phone=q.requester_phone ORDER BY q.created_at DESC LIMIT 500'),
        pool.query("SELECT u.phone,u.name,u.governorate,u.account_type,u.is_business_account,COUNT(DISTINCT p.id)::int AS property_count,COUNT(DISTINCT q.id)::int AS request_count,COALESCE(c.suspended,FALSE) AS admin_suspended,COALESCE(c.reason,'') AS suspension_reason FROM users u LEFT JOIN aqari_cobroking_properties p ON p.owner_phone=u.phone LEFT JOIN aqari_cobroking_requests q ON q.requester_phone=u.phone LEFT JOIN aqari_cobroking_office_controls c ON c.phone=u.phone WHERE u.account_type='business' OR p.id IS NOT NULL OR q.id IS NOT NULL GROUP BY u.phone,u.name,u.governorate,u.account_type,u.is_business_account,c.suspended,c.reason ORDER BY property_count DESC,request_count DESC LIMIT 500")
      ]);
      res.json({success:true,settings:settings.rows[0]||{},properties:properties.rows,requests:requests.rows,offices:offices.rows});
    }catch(e){return fail(res,e,'admin list');}
  });
  app.post('/api/admin/co-broking/settings',requireAdmin,requireOwnerAdmin,async(req,res)=>{
    try{await schemaReady;const enabled=req.body?.enabled===true,comingSoon=req.body?.comingSoon===true,notice=clean(req.body?.notice,500);const q=await pool.query('UPDATE aqari_cobroking_settings SET enabled=$1,coming_soon=$2,notice=$3,updated_at=NOW() WHERE id=1 RETURNING enabled,coming_soon,notice,updated_at',[enabled,comingSoon,notice]);res.json({success:true,settings:q.rows[0],message:'تم حفظ إعدادات شبكة التحالفات.'});}
    catch(e){return fail(res,e,'admin settings');}
  });
  app.post('/api/admin/co-broking/action',requireAdmin,requireOwnerAdmin,async(req,res)=>{
    try{
      await schemaReady;const type=clean(req.body?.type,20),action=clean(req.body?.action,20),id=idOf(req.body?.id),phone=clean(req.body?.phone,40),reason=clean(req.body?.reason,500);
      if(type==='property'&&id){
        if(action==='delete'){const q=await pool.query('DELETE FROM aqari_cobroking_properties WHERE id=$1 RETURNING id',[id]);if(!q.rowCount)return res.status(404).json({error:'العقار غير موجود.'});}
        else if(action==='suspend'||action==='activate'){const q=await pool.query('UPDATE aqari_cobroking_properties SET admin_suspended=$1,updated_at=NOW() WHERE id=$2 RETURNING id',[action==='suspend',id]);if(!q.rowCount)return res.status(404).json({error:'العقار غير موجود.'});}
        else return res.status(400).json({error:'إجراء العقار غير صالح.'});
      }else if(type==='request'&&id){
        if(action==='delete'){const q=await pool.query('DELETE FROM aqari_cobroking_requests WHERE id=$1 RETURNING id',[id]);if(!q.rowCount)return res.status(404).json({error:'الطلب غير موجود.'});}
        else if(action==='suspend'||action==='activate'){const q=await pool.query('UPDATE aqari_cobroking_requests SET admin_suspended=$1,updated_at=NOW() WHERE id=$2 RETURNING id',[action==='suspend',id]);if(!q.rowCount)return res.status(404).json({error:'الطلب غير موجود.'});}
        else return res.status(400).json({error:'إجراء الطلب غير صالح.'});
      }else if(type==='office'&&phone){
        if(!['suspend','activate'].includes(action))return res.status(400).json({error:'إجراء المكتب غير صالح.'});
        await pool.query("INSERT INTO aqari_cobroking_office_controls(phone,suspended,reason,updated_at) VALUES($1,$2,$3,NOW()) ON CONFLICT(phone) DO UPDATE SET suspended=EXCLUDED.suspended,reason=EXCLUDED.reason,updated_at=NOW()",[phone,action==='suspend',action==='suspend'?reason:'']);
      }else return res.status(400).json({error:'بيانات الإجراء غير مكتملة.'});
      res.json({success:true,message:'تم تنفيذ الإجراء الإداري بنجاح.'});
    }catch(e){return fail(res,e,'admin action');}
  });

  app.get('/api/co-broking/properties',...guard,noStore,async(req,res)=>{
    try {
      await schemaReady;
      const gov=clean(req.query.governorate,80),city=clean(req.query.city,100),type=clean(req.query.propertyType,60);
      const deal=['sale','rent'].includes(req.query.dealType)?req.query.dealType:'';
      const limit=Math.min(50,Math.max(1,Number(req.query.limit)||30));
      const r=await pool.query(`
        SELECT p.id,p.office_name,p.title,p.property_type,p.deal_type,p.governorate,p.city,p.area,p.area_m2,
          p.bedrooms,p.bathrooms,p.price_amount,p.currency,p.commission_percent,p.details,CASE WHEN jsonb_array_length(p.image_urls)>0 THEN jsonb_build_array(p.image_urls->0) ELSE '[]'::jsonb END AS image_urls,p.created_at
        FROM aqari_cobroking_properties p
        WHERE p.status='active' AND p.owner_phone<>$1 AND ($2='' OR p.governorate=$2)
          AND ($3='' OR p.city ILIKE '%'||$3||'%') AND ($4='' OR p.property_type=$4)
          AND ($5='' OR p.deal_type=$5)
        ORDER BY p.created_at DESC LIMIT $6`,[req.authPhone,gov,city,type,deal,limit]);
      res.json({success:true,properties:r.rows});
    } catch(e){return fail(res,e,'search properties');}
  });

  app.get('/api/co-broking/mine',...guard,noStore,async(req,res)=>{
    try {
      await schemaReady;
      const r=await pool.query(`
        SELECT p.id,p.office_name,p.title,p.property_type,p.deal_type,p.governorate,p.city,p.area,p.area_m2,
          p.bedrooms,p.bathrooms,p.price_amount,p.currency,p.commission_percent,p.details,CASE WHEN jsonb_array_length(p.image_urls)>0 THEN jsonb_build_array(p.image_urls->0) ELSE '[]'::jsonb END AS image_urls,p.status,p.created_at,
          (SELECT COUNT(*) FROM aqari_cobroking_requests q WHERE q.property_id=p.id AND q.status='pending')::int AS pending_requests
        FROM aqari_cobroking_properties p WHERE p.owner_phone=$1 ORDER BY p.created_at DESC`,[req.authPhone]);
      res.json({success:true,properties:r.rows});
    } catch(e){return fail(res,e,'my properties');}
  });

  app.post('/api/co-broking/properties',...guard,async(req,res)=>{
    try {
      await schemaReady;
      const b=req.body||{};
      const title=clean(b.title,180),ptype=clean(b.propertyType,60),deal=clean(b.dealType,12);
      const gov=clean(b.governorate,80),city=clean(b.city,100),area=clean(b.area,120);
      const sqm=numOrNull(b.areaM2),beds=numOrNull(b.bedrooms),baths=numOrNull(b.bathrooms);
      const price=numOrNull(b.priceAmount),commission=numOrNull(b.commissionPercent),currency=clean(b.currency,12);
      const details=clean(b.details,1800);
      if(!title||!ptype||!['sale','rent'].includes(deal)||!gov||!city||!area||!Number.isFinite(sqm)||sqm<=0)
        return res.status(400).json({success:false,error:'أكمل عنوان العقار ونوعه والمدينة والمنطقة والمساحة ونوع العملية.'});
      if(price!==null&&(!Number.isFinite(price)||price<0))return res.status(400).json({success:false,error:'السعر غير صالح.'});
      if(price!==null&&!['SYP_NEW','SYP_OLD'].includes(currency))return res.status(400).json({success:false,error:'اختر العملة السورية.'});
      if(commission!==null&&(!Number.isFinite(commission)||commission<0||commission>100))return res.status(400).json({success:false,error:'نسبة العمولة يجب أن تكون بين 0 و100.'});
      if(beds!==null&&(!Number.isInteger(beds)||beds<0||beds>50))return res.status(400).json({success:false,error:'عدد الغرف غير صالح.'});
      if(baths!==null&&(!Number.isInteger(baths)||baths<0||baths>30))return res.status(400).json({success:false,error:'عدد الحمامات غير صالح.'});
      const images=Array.isArray(b.imageUrls)?b.imageUrls.slice(0,6):[];
      let totalImageBytes=0;
      const invalidImage=images.some(item=>{
        const value=String(item||'');
        const data=value.match(/^data:image\/(?:jpeg|png|webp);base64,([A-Za-z0-9+/]+={0,2})$/i);
        if(data){const bytes=Buffer.from(data[1],'base64');totalImageBytes+=bytes.length;return !bytes.length||bytes.length>250000;}
        try{return new URL(value).protocol!=='https:';}catch{return true;}
      });
      if(invalidImage||totalImageBytes>1500000)
        return res.status(400).json({success:false,error:'الصور غير صالحة. استخدم صور JPEG أو PNG أو WEBP أو روابط HTTPS، وبحد أقصى 1.5 ميغابايت إجمالاً.'});
      const office=await officeFor(req.authPhone);
      if(!office)return res.status(403).json({success:false,code:'BUSINESS_ACTIVATION_REQUIRED',error:'الخدمة متاحة للمكاتب ذات الحساب التجاري المفعّل فقط.'});
      const r=await pool.query(`
        INSERT INTO aqari_cobroking_properties
          (owner_phone,office_name,title,property_type,deal_type,governorate,city,area,area_m2,bedrooms,bathrooms,
           price_amount,currency,commission_percent,details,image_urls)
        VALUES($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,$12,$13,$14,$15,$16::jsonb)
        RETURNING id,title,status,created_at`,
        [req.authPhone,office.name||'مكتب عقاري',title,ptype,deal,gov,city,area,sqm,beds,baths,price,price===null?null:currency,commission,details,JSON.stringify(images)]);
      res.status(201).json({success:true,property:r.rows[0],message:'تم إدراج العقار في شبكة التحالفات.'});
    } catch(e){return fail(res,e,'create property');}
  });

  app.put('/api/co-broking/properties/:id/status',...guard,async(req,res)=>{
    const id=idOf(req.params.id),status=clean(req.body?.status,12);
    if(!id||!['active','paused','closed'].includes(status))return res.status(400).json({success:false,error:'البيانات غير صالحة.'});
    try {
      await schemaReady;
      const r=await pool.query("UPDATE aqari_cobroking_properties SET status=$1,updated_at=NOW() WHERE id=$2 AND owner_phone=$3 RETURNING id,status",[status,id,req.authPhone]);
      if(!r.rowCount)return res.status(404).json({success:false,error:'العقار غير موجود أو لا تملك صلاحية تعديله.'});
      res.json({success:true,property:r.rows[0]});
    } catch(e){return fail(res,e,'update property status');}
  });

  app.post('/api/co-broking/properties/:id/requests',...guard,async(req,res)=>{
    const propertyId=idOf(req.params.id),message=clean(req.body?.message,1200);
    if(!propertyId)return res.status(400).json({success:false,error:'رقم العقار غير صالح.'});
    let client;
    try {
      await schemaReady;client=await pool.connect();await client.query('BEGIN');
      await client.query('SELECT id FROM users WHERE phone=$1 FOR UPDATE',[req.authPhone]);
      const p=await client.query('SELECT id,owner_phone,status,admin_suspended FROM aqari_cobroking_properties WHERE id=$1 FOR UPDATE',[propertyId]);
      if(!p.rowCount||p.rows[0].status!=='active'||p.rows[0].admin_suspended){await client.query('ROLLBACK');return res.status(404).json({success:false,error:'العقار لم يعد متاحاً.'});}
      if(p.rows[0].owner_phone===req.authPhone){await client.query('ROLLBACK');return res.status(400).json({success:false,error:'لا يمكنك طلب شراكة على عقارك.'});}
      const count=await client.query("SELECT COUNT(*)::int AS total FROM aqari_cobroking_requests WHERE requester_phone=$1 AND created_at>=date_trunc('day',NOW())",[req.authPhone]);
      if(count.rows[0].total>=3){await client.query('ROLLBACK');return res.status(429).json({success:false,code:'DAILY_LIMIT',error:'وصلت إلى الحد اليومي: 3 طلبات شراكة.'});}
      const exists=await client.query('SELECT id FROM aqari_cobroking_requests WHERE property_id=$1 AND requester_phone=$2',[propertyId,req.authPhone]);
      if(exists.rowCount){await client.query('ROLLBACK');return res.status(409).json({success:false,error:'سبق أن أرسلت طلباً لهذا العقار.'});}
      const ins=await client.query("INSERT INTO aqari_cobroking_requests(property_id,requester_phone,message) VALUES($1,$2,$3) RETURNING id,status,created_at",[propertyId,req.authPhone,message]);
      await client.query('COMMIT');
      await pool.query("INSERT INTO user_notifications(recipient_phone,title,message,notification_type,target_page) VALUES($1,$2,$3,'co_broking_request','coBroking')",[p.rows[0].owner_phone,'طلب شراكة عقارية جديد','وصلك طلب شراكة جديد على أحد العقارات المدرجة في شبكة التحالفات.']).catch(e=>console.error('[Co-Broking] Request notification failed:',e.message));
      res.status(201).json({success:true,request:ins.rows[0],message:'تم إرسال طلب الشراكة إلى المكتب صاحب العقار.'});
    } catch(e) {
      if(client)await client.query('ROLLBACK').catch(()=>{});
      if(e.code==='23505')return res.status(409).json({success:false,error:'سبق أن أرسلت طلباً لهذا العقار.'});
      return fail(res,e,'create partnership request');
    } finally {client?.release();}
  });

  app.get('/api/co-broking/requests',...guard,noStore,async(req,res)=>{
    try {
      await schemaReady;
      const r=await pool.query(`
        SELECT q.id,q.property_id,q.message,q.status,q.owner_share_percent,q.requester_share_percent,
          q.owner_confirmed_at,q.requester_confirmed_at,q.created_at,p.title AS property_title,
          p.office_name AS owner_office,p.governorate,p.city,p.area,requester.name AS requester_office_name,
          CASE WHEN q.owner_confirmed_at IS NOT NULL AND q.requester_confirmed_at IS NOT NULL
            THEN CASE WHEN p.owner_phone=$1 THEN q.requester_phone ELSE p.owner_phone END ELSE NULL END AS revealed_office_phone,
          (q.owner_confirmed_at IS NOT NULL AND q.requester_confirmed_at IS NOT NULL) AS agreement_confirmed,
          CASE WHEN p.owner_phone=$1 THEN 'incoming' ELSE 'outgoing' END AS direction
        FROM aqari_cobroking_requests q JOIN aqari_cobroking_properties p ON p.id=q.property_id
        LEFT JOIN users requester ON requester.phone=q.requester_phone
        WHERE p.owner_phone=$1 OR q.requester_phone=$1 ORDER BY q.created_at DESC LIMIT 100`,[req.authPhone]);
      res.json({success:true,requests:r.rows});
    } catch(e){return fail(res,e,'list requests');}
  });

  app.post('/api/co-broking/requests/:id/decision',...guard,async(req,res)=>{
    const id=idOf(req.params.id),decision=clean(req.body?.decision,12),share=numOrNull(req.body?.requesterSharePercent);
    if(!id||!['accept','reject'].includes(decision))return res.status(400).json({success:false,error:'القرار غير صالح.'});
    if(decision==='accept'&&(!Number.isFinite(share)||share<0||share>100))return res.status(400).json({success:false,error:'حدد حصة المكتب المتعاون من العمولة بين 0 و100%.'});
    try {
      await schemaReady;
      const r=decision==='accept'
        ? await pool.query(`
          UPDATE aqari_cobroking_requests q SET status='accepted',requester_share_percent=$1::numeric,owner_share_percent=100::numeric-$1::numeric,
            owner_confirmed_at=NOW(),requester_confirmed_at=NULL,updated_at=NOW()
          FROM aqari_cobroking_properties p
          WHERE q.id=$2 AND q.property_id=p.id AND p.owner_phone=$3 AND q.status='pending'
          RETURNING q.id,q.status,q.owner_share_percent,q.requester_share_percent,q.owner_confirmed_at`,[share,id,req.authPhone])
        : await pool.query(`
          UPDATE aqari_cobroking_requests q SET status='rejected',updated_at=NOW()
          FROM aqari_cobroking_properties p
          WHERE q.id=$1 AND q.property_id=p.id AND p.owner_phone=$2 AND q.status='pending' AND q.admin_suspended=FALSE AND p.admin_suspended=FALSE
          RETURNING q.id,q.status`,[id,req.authPhone]);
      if(!r.rowCount)return res.status(404).json({success:false,error:'الطلب غير موجود أو تمت معالجته مسبقاً.'});
      const recipient=await pool.query('SELECT requester_phone FROM aqari_cobroking_requests WHERE id=$1',[id]);
      if(recipient.rowCount)await pool.query("INSERT INTO user_notifications(recipient_phone,title,message,notification_type,target_page) VALUES($1,$2,$3,'co_broking_decision','coBroking')",[recipient.rows[0].requester_phone,decision==='accept'?'تم قبول طلب الشراكة':'تم رفض طلب الشراكة',decision==='accept'?'وافق المكتب صاحب العقار على الشراكة وحدد تقسيم العمولة. راجع الطلب لتأكيد الاتفاق.':'قام المكتب صاحب العقار برفض طلب الشراكة.']).catch(e=>console.error('[Co-Broking] Decision notification failed:',e.message));
      res.json({success:true,request:r.rows[0],message:decision==='accept'?'وافقت على الشراكة وأكدت حصة العمولة. بانتظار تأكيد المكتب الآخر.':'تم رفض طلب الشراكة.'});
    } catch(e){return fail(res,e,'decide request');}
  });

  app.post('/api/co-broking/requests/:id/confirm',...guard,async(req,res)=>{
    const id=idOf(req.params.id);
    if(!id)return res.status(400).json({success:false,error:'رقم الطلب غير صالح.'});
    try {
      await schemaReady;
      const r=await pool.query(`
        UPDATE aqari_cobroking_requests q
        SET requester_confirmed_at=COALESCE(q.requester_confirmed_at,NOW()),updated_at=NOW()
        WHERE q.id=$1 AND q.requester_phone=$2 AND q.status='accepted' AND q.admin_suspended=FALSE AND q.owner_confirmed_at IS NOT NULL
        RETURNING q.id,q.status,q.owner_share_percent,q.requester_share_percent,q.owner_confirmed_at,q.requester_confirmed_at`,
        [id,req.authPhone]);
      if(!r.rowCount)return res.status(409).json({success:false,error:'لا يمكن تأكيد الاتفاق حالياً. تأكد أن المكتب صاحب العقار وافق أولاً.'});
      const owner=await pool.query('SELECT p.owner_phone FROM aqari_cobroking_requests q JOIN aqari_cobroking_properties p ON p.id=q.property_id WHERE q.id=$1',[id]);
      if(owner.rowCount)await pool.query("INSERT INTO user_notifications(recipient_phone,title,message,notification_type,target_page) VALUES($1,$2,$3,'co_broking_confirmed','coBroking')",[owner.rows[0].owner_phone,'تم تأكيد اتفاق الشراكة','أكد المكتب المتعاون تقسيم العمولة. أصبحت بيانات المكتبين متاحة داخل طلب الشراكة.']).catch(e=>console.error('[Co-Broking] Confirmation notification failed:',e.message));
      res.json({success:true,request:r.rows[0],agreementConfirmed:true,message:'تم تأكيد اتفاق العمولة من الطرفين. أصبحت بيانات المكتب المقابل متاحة.'});
    } catch(e){return fail(res,e,'confirm agreement');}
  });
}
module.exports={registerCoBrokingRoutes};
