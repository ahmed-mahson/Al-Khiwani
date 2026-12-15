# المحامي.محمد الخيواني وشركاؤه

**Lawyer Mohammed Al-Khiwani & Partners**

تطبيق أندرويد لإدارة مكتب المحاماة والبوابة الإلكترونية للموكلين، مبني بـ Kotlin + Jetpack Compose ومتصل بـ Supabase.

## المزايا

- إدارة القضايا والجلسات والقرارات والموكلين.
- المستندات والأرشيف مع رفع الملفات وتخزينها في Supabase Storage.
- الاستشارات القانونية وردود المكتب عليها.
- الملف المالي: الفواتير والمدفوعات وكشوف الحساب.
- إدارة المستخدمين والصلاحيات (مدير النظام، محامي/مساعد، موكل).
- إشعارات داخلية وتنبيهات الجلسات.
- نسخ احتياطي ومزامنة اختيارية مع Google Drive.
- تصدير كشوف الفواتير PDF ومشاركتها.
- واجهة عربية كاملة (RTL) بخط Cairo.

## بنية المستودع

```
android-app/        تطبيق الأندرويد (Kotlin + Jetpack Compose)
supabase/
  migrations/       كود قاعدة البيانات (SQL) لسيرفر Supabase
design/             الشعار والأصول التصميمية
```

## متطلبات البناء

- JDK 17
- Android SDK Platform 34 + Build Tools 34.0.0
- Gradle 8.7 (عبر الـ wrapper المرفق)

```powershell
cd android-app
.\gradlew.bat :app:assembleDebug --offline
```

الناتج:

```
android-app\app\build\outputs\apk\debug\app-debug.apk
```

ملاحظات الإعداد:

- `android-app\local.properties` يحتوي `sdk.dir` الخاص بجهاز البناء (غير مرفوع للمستودع).
- `android-app\gradle.properties` يفعّل `android.overridePathCheck` و`android.aapt2FromMavenOverride` للبناء دون اتصال.
- `android-app\local-repo/` مستودع Maven محلي لمكتبات AndroidX/Kotlin اللازمة للبناء دون اتصال.
- إعدادات Supabase (الرابط والمفتاح) في `android-app\app\src\main\java\com\alkhiwani\office\data\SupabaseClient.kt`.

## قاعدة البيانات (Supabase)

ملفات الترحيل في `supabase/migrations/` تُنفَّذ بالترتيب على مشروع Supabase جديد لإنشاء الجداول والدوال وسياسات الوصول ومستودع المستندات، ثم يُنفَّذ `supabase/seed_admin.sql` لتهيئة حساب مدير النظام (بيانات الدخول تُمرَّر وقت التنفيذ ولا تُحفظ في المستودع).

## الهوية

- **اسم التطبيق:** المحامي.محمد الخيواني وشركاؤه
- **الاسم الإنجليزي:** Lawyer Mohammed Al-Khiwani & Partners
- **الثيم:** الفضي (Silver)
- **معرّف التطبيق:** `com.alkhiwani.office`
- **minSdk:** 24 · **targetSdk/compileSdk:** 34

## التصميم والبرمجة

م/ أحمد حسين محسون
