# دفتر الصوت – VoiceLedger

تطبيق أندرويد محلي لإدارة حسابات العملاء والديون، مع إدخال صوتي باللغة العربية، مراجعة العملية قبل حفظها، وتصدير التقارير إلى PDF وExcel وWord.

## المتطلبات
- Android Studio حديث يدعم Android Gradle Plugin 9.1.1.
- JDK 17.
- Android SDK Platform 37 وBuild Tools 37.0.0.
- Android 7.0 (API 24) أو أحدث للتشغيل.

## فتح المشروع وبناؤه
1. فك ضغط المشروع.
2. افتح مجلد المشروع نفسه في Android Studio، وليس مجلد `app`.
3. استخدم JDK 17 من إعدادات Gradle في Android Studio.
4. انتظر اكتمال Gradle Sync.
5. اختر `Build > Build Bundle(s) / APK(s) > Build APK(s)`.
6. ملف الاختبار الناتج يكون في `app/build/outputs/apk/debug/app-debug.apk`.

## البناء عبر GitHub Actions
يوجد سير عمل في `.github/workflows/android-apk.yml`. ارفع المشروع إلى مستودع GitHub، ثم افتح تبويب **Actions** وشغّل **Build Android APK**. بعد نجاح المهمة نزّل artifact باسم `VoiceLedger-debug-apk`، ثم فك ضغطه للحصول على APK.

## ملاحظات مهمة قبل الاستخدام الفعلي
- قاعدة البيانات محلية على الجهاز (Room). لا يوجد في هذا المشروع ربط مُعدّ مع Supabase أو Firebase.
- التعرف الصوتي يعتمد على خدمة التعرف على الكلام المثبتة في جهاز Android؛ قد يحتاج اتصال إنترنت أو تنزيل حزمة اللغة العربية. وجود ميزة الصوت لا يعني أنها تعمل دون إنترنت على كل الأجهزة.
- اطلب إذن الميكروفون عند أول استخدام.
- APK الناتج من `assembleDebug` مخصص للاختبار، وليس إصدار نشر موقّع بمفتاح إنتاج.
- لا يوجد ملف `.env` أو مفتاح Gemini مطلوب ضمن إعداد المشروع الحالي؛ لا تضف مفاتيح سرية إلى GitHub.

## هوية التطبيق
- Application ID: `com.aistudio.voiceledger.krmqzp`
- Version: `1.0` (versionCode 1)
- Minimum Android: API 24
