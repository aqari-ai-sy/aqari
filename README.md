# Aqari AI — Native User App 2.0.0

A new Android application built with Kotlin and Jetpack Compose. This branch is isolated from the existing app and admin projects.

## Marketplace account permissions
- Personal accounts may browse property listings and contact offices, but cannot create a property listing or publish an advertisement.
- Attempting to publish from a personal account displays a clear explanation and a WhatsApp support action with a prepared request to activate a commercial account.
- Commercial accounts may publish only after the backend confirms a valid commercial activation. A local account-type selection never grants publishing permission.
- The server must enforce the same role and activation checks on every create/update/publish endpoint; hiding a button is not authorization.

## Support message for commercial activation
"مرحباً فريق دعم عقاري AI، أرغب بتفعيل حسابي التجاري حتى أتمكن من نشر العقارات والإعلانات في السوق العقاري. يرجى توضيح متطلبات التفعيل والخطوات اللازمة."

Support WhatsApp contact is taken from the official page's existing login/OTP support links.

## Existing official-page messages reviewed
- Login support: "واجهت مشكلة؟ تواصل معنا"
- OTP support: "لم يصلك الرمز؟ تواصل معنا"
- Login support message: "واجهت مشكلة في تسجيل الدخول"
- OTP support message: "واجهت مشكلة في استلام رمز التحقق"
- OTP resend confirmation: "تم إعادة إرسال الرمز بنجاح! سيصلك الرمز على الواتساب."
- Clipboard success/failure: "تم النسخ بنجاح!" / "فشل النسخ، يرجى المحاولة يدوياً."
- Office directory empty state: "لا توجد مكاتب معتمدة بهذه المنطقة حالياً."
- Directory fetch error: "تعذر جلب البيانات"
- Advisor welcome: "مرحباً بك في عقاري AI. أنا مستشارك القانوني العقاري. كيف فيني ساعدك اليوم؟"

These messages are captured as copy guidance; screens should use the exact matching text when implementing those flows rather than generic placeholder alerts.

## Visual behavior
- Arabic RTL, dark/gold identity, moving ticker, subtle falling snow, and light/dark appearance preference.
- Effects must remain optional and lightweight. Music and fireworks should only be enabled after adding actual assets and a user-visible control.

## Integration boundary
Authentication, commercial activation, listing creation, marketplace feeds, offices, advisor chat/live voice, notifications, saved profile data and exchange rates require verified backend contracts. No client-side fake activation or false success state is allowed.

## Build
- Version: 2.0.0 (versionCode 20000)
- Kotlin + Jetpack Compose
- Java/Kotlin target 17
