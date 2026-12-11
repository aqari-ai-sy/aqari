# عقاري AI — Android

هذا مجلد تطبيق Android مستقل داخل المستودع. التطبيق يستخدم **Capacitor 8** كغلاف Android أصلي، ويحمّل نسخة محلية من ملف الموقع الحالي `../index.html` داخل WebView مدمج. لذلك تبقى صفحات الموقع وتصميمه وسلوك الواجهة هي المصدر نفسه، ولا يعتمد التطبيق على فتح موقع خارجي في Chrome.

## ما تم توصيله

- نسخ `index.html` تلقائياً كما هو إلى `www/index.html` عند البناء.
- ربط زر الصور بمنتقي الصور الأصلي في Android عبر Capacitor Camera.
- ربط زر الصوت بالتعرف على الكلام الأصلي عبر Capacitor Speech Recognition، مع طلب إذن الميكروفون وقت الاستخدام.
- إبقاء API على خادم Render الحالي؛ لا توجد مفاتيح Gemini أو مفاتيح قاعدة بيانات داخل تطبيق Android.
- جلسات المستخدم والمحادثات تظل متصلة بالخادم الحالي وفق منطق الموقع.

## البناء محلياً

المتطلبات: Node.js 22+ وAndroid Studio مع Android SDK.

```bash
cd mobile
npm install
npm run build
npx cap add android
npx cap sync android
cd android
./gradlew assembleDebug
```

ملف APK التجريبي يظهر في:
`mobile/android/app/build/outputs/apk/debug/app-debug.apk`

## ملاحظات الإطلاق

- هذا تطبيق Android هجين مبني بتقنيات Android الأصلية + WebView محلي عبر Capacitor؛ ليس إعادة كتابة لكل شاشة بمكوّنات Jetpack Compose. هذا الاختيار يحافظ على تطابق الواجهة مع الموقع.
- يجب اختبار تسجيل الدخول، رفع الصور، التعرف على الصوت، التنقل، لوحة المفاتيح، والرجوع على جهاز Android فعلي قبل نشر نسخة إنتاجية.
- لا تضع مفاتيح الخدمة السرية أو `service_role` داخل التطبيق.
