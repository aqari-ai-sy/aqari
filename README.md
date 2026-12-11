# عقاري AI

منصة استشارات عقارية وقانونية سورية. الواجهة الأمامية في `index.html`، والخادم في `index.js`.

## إعداد Render

- Build command: `npm install`
- Start command: `npm start`
- Root directory: `.`

متغيرات البيئة المطلوبة:

- `GEMINI_API_KEY`: مفتاح Google Gemini.
- `DATABASE_URL`: رابط PostgreSQL. يمكن أن يكون رابط قاعدة PostgreSQL المستضافة على Supabase.
- `OTP_RUN_API_KEY`: مفتاح خدمة OTP لإرسال رموز التسجيل واستعادة كلمة المرور.
- `SESSION_SECRET`: سر طويل وعشوائي لتوقيع جلسات المستخدم. عند عدم ضبطه يستخدم الخادم `DATABASE_URL` كسر بديل.
- `FRONTEND_ORIGIN`: أصل الواجهة المسموح به عبر CORS. القيمة الافتراضية `https://aqari-ai-sy.github.io`. يمكن إضافة عدة أصول مفصولة بفواصل.

## الخدمات

- Gemini: المحادثة وتحليل الصور وتوليد الإعلانات ومسودات العقود.
- PostgreSQL: المستخدمون والمحادثات والمكاتب الموثقة.
- Supabase: يمكن استخدام قاعدة PostgreSQL التابعة له عبر `DATABASE_URL`؛ لا يستخدم هذا المشروع Supabase JavaScript SDK.
- LiraScope: مصدر أسعار الصرف عبر الخادم.
- GoatCounter: إحصاءات الزيارات في الواجهة.

## مسارات الخادم

- `GET /health`: حالة API واتصال قاعدة البيانات.
- `POST /api/chat`: المساعد الذكي.
- `POST /api/generate-ad`: توليد الإعلانات.
- `POST /api/generate-contract`: إنشاء مسودات العقود.
- `GET /api/agencies`: دليل المكاتب الموثقة.
- `GET /api/get-rate`: أسعار الصرف.
- `POST /api/login`, `/api/register`, `/api/send-otp`, `/api/reset-password`: الحسابات والتحقق.
- مسارات المحادثات المحفوظة تتطلب رمز جلسة صالحاً في ترويسة Authorization.

لا تضع مفاتيح الخدمات أو كلمات المرور في ملفات الواجهة أو المستودع. احتفظ بها في Environment Variables على Render.
