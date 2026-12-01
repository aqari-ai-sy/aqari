// ==========================================
// --- كود نظام تسجيل الدخول والتحقق (OTP) ---
// ==========================================
const bcrypt = require('bcryptjs'); // استخدمنا bcryptjs لتجنب مشاكل التثبيت
const fs = require('fs');
const path = require('path');

// مسار حفظ ملف المستخدمين
const usersFilePath = path.join(__dirname, 'users.json');

// دالة لقراءة المستخدمين من الملف
function getUsers() {
  if (!fs.existsSync(usersFilePath)) return [];
  const data = fs.readFileSync(usersFilePath, 'utf8');
  return JSON.parse(data || '[]');
}

// دالة لحفظ المستخدمين في الملف
function saveUsers(users) {
  fs.writeFileSync(usersFilePath, JSON.stringify(users, null, 2));
}

// 1. مسار إرسال OTP (يُستخدم للإنشاء وللنسيان)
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

// 2. مسار إنشاء حساب جديد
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

// 3. مسار تسجيل الدخول
app.post('/api/login', async (req, res) => {
  const { phone, password } = req.body;
  const users = getUsers();
  const user = users.find(u => u.phone === phone);

  if (!user) return res.status(400).json({ error: 'رقم الهاتف أو كلمة المرور غير صحيحة' });

  const match = await bcrypt.compare(password, user.password);
  if (!match) return res.status(400).json({ error: 'رقم الهاتف أو كلمة المرور غير صحيحة' });

  res.json({ success: true, message: 'تم تسجيل الدخول', phone: user.phone });
});

// 4. مسار نسيت كلمة السر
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
