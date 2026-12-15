# تطبيق المحامي.محمد الخيواني وشركاؤه — Android

تطبيق أندرويد (Kotlin + Jetpack Compose) لإدارة مكتب المحامي.محمد الخيواني وشركاؤه، متصل بـ Supabase Auth وPostgREST.

## المتطلبات

- JDK 17
- Android SDK Platform 34 + Build Tools 34.0.0
- Gradle 8.7 (عبر الـ wrapper)

## البناء

```powershell
cd android-app
.\gradlew.bat :app:assembleDebug --offline
```

الناتج:

```
app\build\outputs\apk\debug\app-debug.apk
```

## إعدادات الجهاز

- `local.properties` يحتوي `sdk.dir=C:/Android/Sdk` (غير مرفوع للمستودع).
- `gradle.properties` يحتوي:
  - `android.overridePathCheck=true`
  - `android.aapt2FromMavenOverride=C:/Android/Sdk/build-tools/34.0.0/aapt2.exe`
- `local-repo/` مستودع Maven محلي لمكتبات AndroidX/Kotlin لتتمكن من البناء دون اتصال.

## بنية الكود

- `data/SupabaseClient.kt`: عميل REST خفيف لـ Supabase (تسجيل الدخول/التسجيل، الجلسة، رفع الملفات).
- `data/LawRepository.kt`: تحميل بيانات البوابة (القضايا، الجلسات، المستندات، الفواتير، الاستشارات…).
- `MainActivity.kt`: كل شاشات Compose والثيم الفضي والتصدير PDF.

## الهوية

- `applicationId`: `com.alkhiwani.office`
- التطبيق: المحامي.محمد الخيواني وشركاؤه
- English: Lawyer Mohammed Al-Khiwani & Partners
- الخط: Cairo من `res/font/` عبر `AppTypography`.
