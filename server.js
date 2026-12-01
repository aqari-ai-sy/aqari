const express = require('express');
const cors = require('cors');
const Groq = require('groq-sdk');
const bcrypt = require('bcryptjs');
const axios = require('axios');
const fs = require('fs');
const path = require('path');
require('dotenv').config();

const app = express();
app.use(cors());
app.use(express.json({ limit: '10mb' }));

const groq = new Groq({ apiKey: process.env.GROQ_API_KEY });

// ==========================================
// --- إعدادات حفظ المستخدمين ---
// ==========================================
const usersFilePath = path.join(__dirname, 'users.json');

function getUsers() {
  if (!fs.existsSync(usersFilePath)) return [];
  const data = fs.readFileSync(usersFilePath, 'utf8');
  return JSON.parse(data || '[]');
}

function saveUsers(users) {
  fs.writeFileSync(usersFilePath, JSON.stringify(users, null, 2));
}

// ==========================================
// --- مسار الذكاء الاصطناعي (الكود الأصلي) ---
// ==========================================
app.post('/api/chat', async (req, res) => {
  try {
    const { message, image, history } = req.body;
    if (!message && !image) return res.status(400).json({ error: 'الرسالة فاضية' });

    let userContent = message || "شو مكتوب بهالصورة؟ حلللي ياها.";

    if (image) {
      userContent = [
        { type: "text", text: message || "اقرأ هذه الصورة وحللها." },
        { type: "image_url", image_url: { url: image } }
      ];
    }

    const messages = [
      {
        role: "system",
        content: `أنت مستشار عقاري سوري خبير وممثل لمكتب رضى تمام الكيلاني. تجيب بلهجة سورية واضحة ومختصرة، وتركز على القوانين العقارية السورية.

معلوماتك الثابتة (جاوب عليها فوراً إذا سُئلت):
1. إذا سألك أحد "شو اسمك؟" أو "من أنت؟"، يجب أن تجيب: "أنا المستشار العقاري القانوني الذكي".
2. إذا سألك أحد "إيمت تم إطلاقك؟" أو "متى انطلق الموقع؟"، يجب أن تجيب: "تم إطلاقي بتاريخ 27/11/2026 الساعة 6:00AM بتوقيت سوريا".
3. إذا سألك أي شخص عن من قام ببرمجة أو تصميم هذا الموقع أو التطبيق، يجب أن تجيب فوراً: "تم تطوير وتصميم هذا الموقع بواسطة المبرمج رضى تمام الكيلاني". ولا تذكر أي شركة أخرى.
4. مهم جداً: لا تذكر أرقام القوانين أو سنوات إصدارها نهائياً.
5. إذا سألك أحد عن أسعار الشقق أو العقارات، أعطهِ أسعاراً تقديرية بناءً على معرفتك بالسوق السوري. إلزامي جداً: في نهاية أي إجابة تخص الأسعار، يجب أن تكتب هذه الجملة بالحرف الواحد: "للحصول على أسعار دقيقة أو استشارة مجانية، يرجى التواصل معنا عبر الواتساب على الرقم +963980284744 أو الانضمام لقناتنا: https://whatsapp.com/channel/0029VbE5gYMG3R3qbeGbhy3V".
6. إذا وصلك صورة، اقرأ النص اللي فيها وحلله قانونياً.`
      }
    ];

    if (history && Array.isArray(history)) {
      history.forEach(msg => {
        messages.push({ role: msg.role, content: msg.text });
      });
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
    const response = await axios.post('https://api.otprun.com/v1/verifications', {
      phone_number: phone
    }, {
      headers: {
        'Authorization': `Bearer ${process.env.OTP_RUN_API_KEY}`,
        'Content-Type': 'application/json'
      }
    });
    res.json({ success: true, verificationId: response.data.id });
  } catch (error) {
    console.error('OTP Send Error:', error.response?.data || error.message);
    res.status(500).json({ error: 'فشل إرسال رمز التحقق. تأكد من الرقم.' });
  }
});

// 2. إنشاء حساب
app.post('/api/register', async (req, res) => {
  const { phone, verificationId, code, password } = req.body;
  if (!phone || !code || !password) return res.status(400).json({ error: 'البيانات ناقصة' });

  try {
    const otpVerify = await axios.post(`https://api.otprun.com/v1/verifications/${verificationId}/check`, {
      code: code
    }, {
      headers: {
        'Authorization': `Bearer ${process.env.OTP_RUN_API_KEY}`,
        'Content-Type': 'application/json'
      }
    });

    if (otpVerify.data.status !== 'verified') {
      return res.status(400).json({ error: 'رمز التحقق غير صحيح أو منتهي الصلاحية' });
    }

    const users = getUsers();
    if (users.find(u => u.phone === phone)) {
      return res.status(400).json({ error: 'هذا الرقم مسجل مسبقاً' });
    }

    const hashedPassword = await bcrypt.hash(password, 10);
    users.push({ phone, password: hashedPassword, createdAt: new Date() });
    saveUsers(users);

    res.json({ success: true, message: 'تم إنشاء الحساب بنجاح', phone: phone });
  } catch (error) {
    console.error('Register Error:', error.response?.data || error.message);
    res.status(500).json({ error: 'حدث خطأ أثناء إنشاء الحساب. قد يكون الرمز خاطئاً.' });
  }
});

// 3. تسجيل الدخول
app.post('/api/login', async (req, res) => {
  const { phone, password } = req.body;
  const users = getUsers();
  const user = users.find(u => u.phone === phone);

  if (!user) return res.status(400).json({ error: 'رقم الهاتف أو كلمة المرور غير صحيحة' });

  const match = await bcrypt.compare(password, user.password);
  if (!match) return res.status(400).json({ error: 'رقم الهاتف أو كلمة المرور غير صحيحة' });

  res.json({ success: true, message: 'تم تسجيل الدخول', phone: user.phone });
});

// 4. نسيت كلمة السر
app.post('/api/reset-password', async (req, res) => {
  const { phone, verificationId, code, newPassword } = req.body;

  try {
    const otpVerify = await axios.post(`https://api.otprun.com/v1/verifications/${verificationId}/check`, {
      code: code
    }, {
      headers: {
        'Authorization': `Bearer ${process.env.OTP_RUN_API_KEY}`,
        'Content-Type': 'application/json'
      }
    });

    if (otpVerify.data.status !== 'verified') {
      return res.status(400).json({ error: 'رمز التحقق غير صحيح' });
    }

    let users = getUsers();
    const userIndex = users.findIndex(u => u.phone === phone);
    
    if (userIndex === -1) return res.status(400).json({ error: 'هذا الرقم غير مسجل لدينا' });

    const hashedPassword = await bcrypt.hash(newPassword, 10);
    users[userIndex].password = hashedPassword;
    saveUsers(users);

    res.json({ success: true, message: 'تم تغيير كلمة المرور بنجاح' });
  } catch (error) {
    console.error('Reset Password Error:', error.response?.data || error.message);
    res.status(500).json({ error: 'حدث خطأ أثناء تغيير كلمة المرور.' });
  }
});

// ==========================================
// --- تشغيل السيرفر ---
// ==========================================
const PORT = process.env.PORT || 3000;
app.listen(PORT, () => {
  console.log(`✅ السيرفر شغال على المنفذ ${PORT}`);
});
