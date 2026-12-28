<div dir="rtl" align="right">

# الدروس المستفادة (`Lessons_Learned.md`) — مشروع موري ستور

---

## ١. دروس استباقية منقولة من مراجعة التصميم (`2026-12-28`)
- **النقطة / الوقاية (`Prevention`)**:
  1. منع تسلّل `Google Play AAB` لمشروع متجر تطبيقات خارجي (`REQUEST_INSTALL_PACKAGES` + `QUERY_ALL_PACKAGES` محظوران في سياسة Play).
  2. تثبيت بصمة شهادة التوقيع (`signingCertSha256`) في سكربت المزامنة `sync_official_releases.py` وفحص تطابقها مع التطبيق المثبّت قبل `PackageInstaller` لمنع هجمات سلسلة الإمداد وأخطاء `INSTALL_FAILED_UPDATE_INCOMPATIBLE`.
  3. فصل `trustTier` (`OFFICIAL_MORYJIN` مقابل `COMMUNITY_VERIFIED`) داخل الفهرس الرسمي منذ `v1` حتى لا تختلط تطبيقات المجتمع بتطبيقات موري الرسمية.
  4. استخدام `MoriTrustedHttp` بـ `NetworkInterceptor` و`followSslRedirects(false)` في كل عميل `OkHttp` منذ اليوم الأول، وإدراج `:core:ui:testDebugUnitTest` في `ci.yml`.

---

## ٢. تمرير أسرار `GitHub Secrets` من `Windows PowerShell 5.1` (`2026-12-28`)
- **الخطأ / التصحيح (`Mistake`)**: فشلت خطوة فك تشفير مفتاح التوقيع (`Decode Permanent Release Signing Keystore`) في أول تشغيل `CI` برسالة `base64: error: invalid input`.
- **السبب الجذري (`Root Cause — لماذا حدث؟`)**: عند تمرير نص عبر الأنبوب (`$val | gh secret set ...`) في `Windows PowerShell 5.1` مع `OutputEncoding = System.Text.UTF8Encoding`، يسبق النصّ تلقائيًا بعلامة `UTF-8 BOM` (`EF BB BF`)، ما يفسد نص `Base64` والأسرار الأخرى.
- **كيف نتجنبه مستقبلاً (`Future Prevention Protocol`)**: عدم تمرير أسرار عبر أنبوب `PowerShell 5.1` أبدًا؛ بل كتابة ملف `.env` مؤقت باستخدام `[System.Text.UTF8Encoding]::new($false)` (بدون `BOM`) ورفع الأسرار عبر `gh secret set -f <tmpfile>` مع حذفه فورًا داخل كتلة `finally`، والتحقق من أول `3` بايتات قبل الرفع.

---

## ٣. قواعد `R8/ProGuard` لمحللات `kotlinx.serialization` الجديدة (`2026-12-28`)
- **الخطأ / التصحيح (`Mistake`)**: إضافة فئات `@Serializable` خاصة (`FDroidIndexV2Dto`) داخل `:core:data` بينما كانت `proguard-rules.pro` تحفظ حزمة `:core:model` فقط (تم تداركها قبل بناء `v1.1.0`).
- **السبب الجذري (`Root Cause — لماذا حدث؟`)**: اختبارات `Debug` لا تشغّل `R8`، فتمرّ فئات `@Serializable` خارج حزمة `core.model` دون خطأ حتى وقت تشغيل نسخة `Release` الموقّعة.
- **كيف نتجنبه مستقبلاً (`Future Prevention Protocol`)**: عند إضافة أي `@Serializable` DTO في أي وحدة، إضافة قاعدة `-keep` الخاصة به في `android/app/proguard-rules.pro` قبل دفع التحديث للـ `CI`.

---

## ٤. أحجام فهارس `F-Droid` الحقيقية (`77–123 MB`) وتعليق المزامنة المتسلسلة (`2026-12-29`)
- **الخطأ / التصحيح (`Mistake`)**: في `v1.1.0` علّق مؤشر التحميل عند تفعيل مستودعات `F-Droid` ولم تظهر التطبيقات.
- **السبب الجذري (`Root Cause — لماذا حدث؟`)**: فهرس `f-droid.org/repo/index-v2.json` حجمه الحقيقي `77.48 MB` (`24.82 MB` مضغوط بـ `5,221` تطبيق) و`archive` حجمه `123.33 MB`. استخدام `Json.decodeFromStream` لتكوين `Map` كامل في الذاكرة مع مزامنة متسلسلة دون حفظ تدريجي ودون استدعاء مزامنة عند `toggleSource(true)` تسبّب في بطء هائل ونفاد ذاكرة `OOM` وتجمّد `isSyncing`.
- **كيف نتجنبه مستقبلاً (`Future Prevention Protocol`)**: قراءة الفهارس الضخمة دائمًا بقارئ متدفق (`StreamingJsonReader`) بذاكرة `O(1)` مع حفظ دفعات تدريجية إلى `Room` فور وصول أول `40` تطبيقًا، ومزامنة كل مصدر بالتوازي مع تتبع حالة حيّ وإلغاء فوري، وقياس الحجم الحقيقي للفهارس الحية قبل اعتماد أي محلل.

</div>
