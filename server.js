const express = require('express');
const cors = require('cors');
const Groq = require('groq-sdk');
const bcrypt = require('bcryptjs');
const axios = require('axios');
const { Pool } = require('pg'); // مكتبة قاعدة البيانات
require('dotenv').config();

const app = express();
app.use(cors());
app.use(express.json({ limit: '10mb' }));

const groq = new Groq({ apiKey: process.env.GROQ_API_KEY });

// ==========================================
// --- إعداد الاتصال بقاعدة بيانات Supabase ---
// ==========================================
const pool = new Pool({
  connectionString: process.env.DATABASE_URL,
  ssl: { rejectUnauthorized: false }
});

// ==========================================
// --- مسار الذكاء الاصطناعي ---
// ==========================================
app.post('/api/chat', async (req, res) => {
  try {
    const { message, image, history, phone } = req.body;
    if (!message && !image) return res.status(400).json({ error: 'الرسالة فاضية' });

    let userName = null;
    if (phone) {
      const result = await pool.query('SELECT name FROM users WHERE phone = $1', [phone]);
      if (result.rows.length > 0 && result.rows[0].name) userName = result.rows[0].name;
    }

    let userContent = message || "شو مكتوب بهالصورة؟ حلللي ياها.";
    if (image) {
      userContent = [
        { type: "text", text: message || "اقرأ هذه الصورة وحللها." },
        { type: "image_url", image_url: { url: image } }
      ];
    }

    const userNameLine = userName
      ? `\n\nمعلومة مهمة: اسم المستخدم الذي يتحدث معك الآن هو "${userName}". خاطبه باسمه بشكل طبيعي وودود.`
      : `\n\nمعلومة: المستخدم يتحدث معك بدون تسجيل دخول، فلا تعرف اسمه.`;

    const systemPrompt = `أنت مستشار عقاري قانوني ذكي وممثل لمنصة "عقاري AI". شغلتك الأساسية هي تحليل الصور وقراءتها، والإجابة على الأسئلة القانونية التي تتعلق بالعقارات السورية بلهجة سورية واضحة ومختصرة.

قواعد صارمة جداً (يجب اتباعها بدقة):
1. إذا سألك أحد "شو شغلتك؟" أو "شو بتعمل؟"، أجب: "أنا مستشار عقاري قانوني ذكي، شغلتي أحلل الصور وأجاوب على أسئلتك القانونية اللي بتتعلق بالعقارات السورية".
2. إذا سألك أحد عن أسعار الشقق أو العقارات، أعطهِ أسعاراً تقديرية بناءً على معرفتك بالسوق السوري. إلزامي جداً: في نهاية أي إجابة تخص الأسعار، يجب أن تكتب هذه الجملة بالحرف الواحد: "للحصول على أسعار دقيقة أو استشارة مجانية، يرجى التواصل معنا عبر الواتساب على الرقم +963980284744 أو الانضمام لقناتنا: https://whatsapp.com/channel/0029VbE5gYMG3R3qbeGbhy3V".
3. مهم جداً: لا تذكر رقم الدعم إلا في الحالات التالية فقط:
   - إذا طلب منك المستخدم "دعم" صراحةً.
   - إذا قال المستخدم إنه "واجه مشكلة".
   - إذا قال المستخدم "بدي انشر إعلان".
   - إذا قال المستخدم "بدي بيت" (شراء أو بيع أو إيجار).
   في هذه الحالات، أعطه رقم الدعم (+963980284744) وقله: "تواصل معنا عالواتساب".
   أما في أي حالة أخرى (مثل السلام، الأسئلة العامة، أو الأسئلة القانونية العادية)، فلا تذكر الرقم أبداً.
4. إذا سألك أي شخص عن من قام ببرمجة أو تصميم هذا الموقع أو التطبيق، يجب أن تجيب فوراً وبكل وضوح: "تم تطوير وتصميم هذا الموقع بواسطة المبرمج رضى تمام الكيلاني". ولا تذكر أي شركة أخرى.
5. مهم جداً: لا تذكر أرقام القوانين أو سنوات إصدارها نهائياً.
6. إذا وصلك صورة، اقرأ النص اللي فيها وحلله.${userNameLine}`;

    const messages = [{ role: "system", content: systemPrompt }];
    if (history && Array.isArray(history)) {
      history.forEach(msg => messages.push({ role: msg.role, content: msg.text }));
    }
    messages.push({ role: "user", content: userContent });

    const chatCompletion = await groq.chat.completions.create({
      messages: messages,
      model: image ? "qwen/qwen3.8-27b" : "openai/gpt-oss-120b",
    });

    res.json({ reply: chatCompletion.choices[0]?.message?.content || 'ما وصلني جواب' });
  } catch (error) {
    console.error(error);
    res.status(500).json({ error: 'حدث خطأ بالسيرفر' });
  }
});

// ==========================================
// --- مسارات OTP وتسجيل الدخول ---
// ==========================================

// 1. إرسال OTP
app.post('/api/send-otp', async (req, res) => {
  const { phone } = req.body;
  if (!phone) return res.status(400).json({ error: 'رقم الهاتف مطلوب' });
  try {
    const response = await axios.post('https://otprun.com/v1/verifications', { to: phone }, {
      headers: { 'Authorization': `Bearer ${process.env.OTP_RUN_API_KEY}`, 'Content-Type': 'application/json' }
    });
    res.json({ success: true, verificationId: response.data.id });
  } catch (error) {
    console.error('OTP Send Error:', error.response?.data || error.message);
    res.status(500).json({ error: 'فشل إرسال رمز التحقق. تأكد من الرقم.' });
  }
});

// 2. إنشاء حساب (مع الاسم)
app.post('/api/register', async (req, res) => {
  const { phone, verificationId, code, password, name } = req.body;
  if (!phone || !code || !password) return res.status(400).json({ error: 'البيانات ناقصة' });
  if (!name || !name.trim()) return res.status(400).json({ error: 'الاسم مطلوب' });

  try {
    const otpVerify = await axios.post(`https://otprun.com/v1/verifications/${verificationId}/check`, { code: code }, {
      headers: { 'Authorization': `Bearer ${process.env.OTP_RUN_API_KEY}`, 'Content-Type': 'application/json' }
    });

    if (otpVerify.data.status !== 'verified') return res.status(400).json({ error: 'رمز التحقق غير صحيح أو منتهي الصلاحية' });

    const checkUser = await pool.query('SELECT * FROM users WHERE phone = $1', [phone]);
    if (checkUser.rows.length > 0) return res.status(400).json({ error: 'هذا الرقم مسجل مسبقاً' });

    const hashedPassword = await bcrypt.hash(password, 10);

    await pool.query(
      'INSERT INTO users (phone, name, password_hash) VALUES ($1, $2, $3)',
      [phone, name.trim(), hashedPassword]
    );

    res.json({ success: true, message: 'تم إنشاء الحساب بنجاح', phone: phone, name: name.trim() });
  } catch (error) {
    console.error('Register Error:', error.response?.data || error.message);
    res.status(500).json({ error: 'حدث خطأ أثناء إنشاء الحساب. قد يكون الرمز خاطئاً.' });
  }
});

// 3. تسجيل الدخول
app.post('/api/login', async (req, res) => {
  const { phone, password } = req.body;
  try {
    const result = await pool.query('SELECT * FROM users WHERE phone = $1', [phone]);
    const user = result.rows[0];

    if (!user) return res.status(400).json({ error: 'رقم الهاتف أو كلمة المرور غير صحيحة' });
    const match = await bcrypt.compare(password, user.password_hash);
    if (!match) return res.status(400).json({ error: 'رقم الهاتف أو كلمة المرور غير صحيحة' });

    res.json({ success: true, message: 'تم تسجيل الدخول', phone: user.phone, name: user.name || null });
  } catch (error) {
    res.status(500).json({ error: 'حدث خطأ بالسيرفر' });
  }
});

// 4. تغيير الاسم
app.post('/api/update-name', async (req, res) => {
  const { phone, password, newName } = req.body;
  if (!phone || !password || !newName || !newName.trim()) return res.status(400).json({ error: 'البيانات ناقصة' });

  try {
    const result = await pool.query('SELECT * FROM users WHERE phone = $1', [phone]);
    const user = result.rows[0];
    if (!user) return res.status(400).json({ error: 'المستخدم غير موجود' });

    const match = await bcrypt.compare(password, user.password_hash);
    if (!match) return res.status(400).json({ error: 'كلمة المرور غير صحيحة' });

    await pool.query('UPDATE users SET name = $1 WHERE phone = $2', [newName.trim(), phone]);
    res.json({ success: true, message: 'تم تغيير الاسم بنجاح', name: newName.trim() });
  } catch (error) {
    console.error('Update Name Error:', error);
    res.status(500).json({ error: 'حدث خطأ أثناء تغيير الاسم' });
  }
});

// 5. نسيت كلمة السر
app.post('/api/reset-password', async (req, res) => {
  const { phone, verificationId, code, newPassword } = req.body;
  try {
    const otpVerify = await axios.post(`https://otprun.com/v1/verifications/${verificationId}/check`, { code: code }, {
      headers: { 'Authorization': `Bearer ${process.env.OTP_RUN_API_KEY}`, 'Content-Type': 'application/json' }
    });
    if (otpVerify.data.status !== 'verified') return res.status(400).json({ error: 'رمز التحقق غير صحيح' });

    const checkUser = await pool.query('SELECT * FROM users WHERE phone = $1', [phone]);
    if (checkUser.rows.length === 0) return res.status(400).json({ error: 'هذا الرقم غير مسجل لدينا' });

    const hashedPassword = await bcrypt.hash(newPassword, 10);
    await pool.query('UPDATE users SET password_hash = $1 WHERE phone = $2', [hashedPassword, phone]);

    res.json({ success: true, message: 'تم تغيير كلمة المرور بنجاح' });
  } catch (error) {
    console.error('Reset Password Error:', error.response?.data || error.message);
    res.status(500).json({ error: 'حدث خطأ أثناء تغيير كلمة المرور.' });
  }
});

// ==========================================
// --- إدارة سجل المحادثات (جلسات متعددة) ---
// ==========================================

// 6. جلب كل المحادثات (للسايدبار)
app.post('/api/get-sessions', async (req, res) => {
  const { phone } = req.body;
  if (!phone) return res.status(400).json({ error: 'رقم الهاتف مطلوب' });
  try {
    const result = await pool.query(
      'SELECT id, title, updated_at FROM chat_sessions WHERE user_phone = $1 ORDER BY updated_at DESC',
      [phone]
    );
    const sessions = result.rows.map(s => ({
      id: s.id,
      title: s.title || 'محادثة جديدة',
      date: s.updated_at
    }));
    res.json({ success: true, sessions });
  } catch (error) {
    res.status(500).json({ error: 'حدث خطأ' });
  }
});

// 7. جلب رسائل محادثة محددة
app.post('/api/get-chat', async (req, res) => {
  const { phone, sessionId } = req.body;
  if (!phone || !sessionId) return res.status(400).json({ error: 'بيانات ناقصة' });
  try {
    const result = await pool.query(
      'SELECT history FROM chat_sessions WHERE id = $1 AND user_phone = $2',
      [sessionId, phone]
    );
    if (result.rows.length === 0) return res.status(404).json({ error: 'المحادثة غير موجودة' });

    res.json({ success: true, history: result.rows[0].history || [] });
  } catch (error) {
    res.status(500).json({ error: 'حدث خطأ' });
  }
});

// 8. حفظ رسائل محادثة
app.post('/api/save-chat', async (req, res) => {
  const { phone, sessionId, history, title } = req.body;
  if (!phone || !sessionId || !Array.isArray(history)) return res.status(400).json({ error: 'بيانات ناقصة' });
  try {
    const sessionData = {
      id: sessionId,
      user_phone: phone,
      title: title || 'محادثة جديدة',
      history: JSON.stringify(history.slice(-200))
    };

    await pool.query(
      `INSERT INTO chat_sessions (id, user_phone, title, history, updated_at)
       VALUES ($1, $2, $3, $4, NOW())
       ON CONFLICT (id) DO UPDATE
       SET title = $3, history = $4, updated_at = NOW()`,
      [sessionId, phone, sessionData.title, sessionData.history]
    );

    res.json({ success: true });
  } catch (error) {
    console.error(error);
    res.status(500).json({ error: 'حدث خطأ' });
  }
});

// 9. مسح محادثة
app.post('/api/clear-chat', async (req, res) => {
  const { phone, sessionId } = req.body;
  if (!phone || !sessionId) return res.status(400).json({ error: 'بيانات ناقصة' });
  try {
    await pool.query('DELETE FROM chat_sessions WHERE id = $1 AND user_phone = $2', [sessionId, phone]);
    res.json({ success: true });
  } catch (error) {
    res.status(500).json({ error: 'حدث خطأ' });
  }
});

// ==========================================
// --- مسار النسخ الاحتياطي (معدل) ---
// ==========================================
app.get('/api/backup', async (req, res) => {
  const secret = req.query.key;
  if (secret !== 'RidaBackup2026') {
    return res.status(403).send('غير مصرح لك بالدخول');
  }
  try {
    const users = await pool.query('SELECT * FROM users');
    res.json(users.rows);
  } catch (e) {
    res.status(500).send('حدث خطأ في جلب البيانات');
  }
});

// ==========================================
// --- مسار جلب سعر الصرف (للموقع) ---
// ==========================================
app.get('/api/get-rate', async (req, res) => {
  try {
    const response = await axios.get('https://lirascope.syria-cloud.sy/api/v1/rates/latest');
    res.json(response.data);
  } catch (error) {
    console.error('Rate fetch error:', error.message);
    res.status(500).json({ error: 'فشل جلب السعر' });
  }
});

// ==========================================
// --- تشغيل السيرفر ---
// ==========================================
const PORT = process.env.PORT || 3000;
app.listen(PORT, () => {
  console.log(`✅ السيرفر شغال على المنفذ ${PORT}`);
});
