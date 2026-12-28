<div dir="rtl" align="right">

# وثيقة تصميم مشروع «موري ستور» (`Mori Store`)

- **التاريخ**: `2026-12-28`
- **المسار المقترح للمشروع**: `C:\Users\mori\.gemini\antigravity\scratch\mori-store`
- **مستودع GitHub المستهدف**: `Moryjin/mori-store`
- **معرّف الحزمة (`applicationId`)**: `com.moryjin.moristore`
- **الحالة**: مسودة تصميم قيد المراجعة قبل إعداد خطة التنفيذ

---

## ١. الهدف ولماذا نبني «موري ستور» (`Intent & Why`)

يملك المطور (`Moryjin`) اليوم عدة تطبيقات أندرويد مفتوحة المصدر وموقّعة بمفاتيح دائمة (مثل **سَكينة** و**فاليث** و**ظل**)، ولكل منها إصداراته على `GitHub Releases` إضافة إلى بوابة ويب تعريفية (`Moryjin.github.io`). لكن تجربة المستخدم على الهاتف لا تزال ناقصة: عليه أن يزور المتصفح يدويًا لكل تطبيق، يتحقق من وجود إصدار جديد بنفسه، ويحمّل الـ `APK` ويعيد تثبيته كل مرة.

**موري ستور (`Mori Store`)** يحل هذه المشكلة ويوسّعها إلى منصة مفتوحة:
- يكون من اليوم الأول **المتجر الرسمي** لتثبيت وتحديث تطبيقات `Moryjin` بضغطة واحدة مع التحقق الآلي من `SHA-256` وتطابق شهادة التوقيع.
- يُصمَّم منذ السطر الأول كـ **متجر مفتوح** يقبل لاحقًا تطبيقات مطورين آخرين (عبر `PR` للفهرس الرسمي) ويتيح لكل مستخدم **إضافة مصادر خارجية** بحرية: سواء فهارس كاملة بصيغة `Mori Repo JSON` أو روابط مستودعات `GitHub` مباشرة (على طريقة `Obtainium`).
- يجمع بين **تطبيق أندرويد أصلي** لإدارة التثبيت والتحديثات، و**متجر ويب** للزوار الجدد يعمل من نفس ملف الفهرس الواحد.

---

## ٢. الأهداف، وغير الأهداف، وما يُعدّ فشلًا

### الأهداف (`Goals`)
1. **فهرس مفتوح واحد (`registry/mori-repo.json`)** يغذّي تطبيق الأندرويد ومتجر الويب معًا دون تكرار يدوي، مع تحديث آلي لإصدارات `سَكينة` و`فاليث` و`ظل` و`موري ستور` عبر `GitHub Actions`.
2. **تثبيت وتحديث آمن وموثّق على أندرويد**: كشف التطبيقات المثبّتة، عرض التحديثات المتاحة، تنزيل `APK` مع تتبع التقدم والإلغاء، التحقق من بصمة `SHA-256`، التحقق من تطابق شهادة التوقيع قبل الترقية، وتثبيت سلس عبر `PackageInstaller`.
3. **دعم نوعين من المصادر الخارجية**:
   - مصادر فهارس `Mori Repo JSON` عبر `HTTPS` (لإضافة متجر كامل أو مجموعة تطبيقات لمطور).
   - روابط مستودعات `GitHub` المباشرة (`https://github.com/{owner}/{repo}`) لمتابعة أحدث `APK` في `GitHub Releases` تلقائيًا.
4. **شفافية كاملة في الثقة والأمان**: فصل بصري صريح بين `مصدر موري الرسمي` و`مصدر خارجي مضاف` و`مستودع GitHub مباشر`، وتحذير واضح إذا غابت بصمة `SHA-256`.
5. **تكلفة استضافة `\$0` وخصوصية كاملة**: لا سيرفر وسيط، لا حسابات مستخدمين، لا إعلانات، لا تتبع، ولا ذكاء اصطناعي (`0% AI`).
6. **تحديث ذاتي للمتجر نفسه**: يظهر `موري ستور` داخل الفهرس الرسمي حتى يتمكن المستخدم من تحديث المتجر نفسه من داخله.

### غير الأهداف (`Non-Goals`)
- لا نظام حسابات مستخدمين، ولا تقييمات/تعليقات سحابية، ولا مدفوعات أو تطبيقات مدفوعة.
- لا استضافة لملفات `APK` داخل مستودع `mori-store` نفسه (تُحمَّل دائمًا من `GitHub Releases` أو رابط `HTTPS` الخاص بالمصدر).
- لا دعم لتثبيت `Split APKs (.apks/.xapk)` أو تطبيقات `iOS` في الإصدار الأول (`v1.0.0`).
- لا قارئ لصيغة `F-Droid index-v2` في `v1.0.0` (يُترك لترقية لاحقة إن احتيج).

### ما يُعدّ فشلًا (`Anti-Goals`)
- تثبيت `APK` فشل في فحص `SHA-256` أو تغيّرت شهادة توقيعه عن النسخة المثبّتة دون إيقاف وتحذير واضح.
- السماح بروابط `http://` غير مشفرة أو تحويلات (`HTTP Redirects`) تنزل من `HTTPS` إلى `HTTP`.
- خلط التطبيقات الخارجية بتطبيقات `Moryjin` الرسمية دون شارة مصدر واضحة.
- استنزاف حد `GitHub API` (`60` طلبًا/ساعة) بسبب تكرار الفحص دون `ETag` أو كاش محلي.
- وجود أي أذونات إعلانات (`AD_ID`) أو مكتبات تتبع أو ذكاء اصطناعي.

---

## ٣. القيود التقنية والثابتة (`Constraints`)

- **الأندرويد**: `Kotlin 2.1.20`، `Jetpack Compose Material 3`، `minSdk = 24` (`Android 7.0+`)، `targetSdk = 35`، `compileSdk = 35`، `JDK 17`، وتوافق صفحات `16 KB`.
- **اللغة والاتجاه**: عربي `RTL` أصيل أولًا (خطوط `IBM Plex Sans Arabic` و`Readex Pro` مضمّنة محليًا، `0` طلبات لـ `Google Fonts`) مع دعم الإنجليزية للأسماء والأوصاف التقنية.
- **الشبكة والأمان**: `android:usesCleartextTraffic="false"`، وعميل `OkHttp` مشترك يوقف `followSslRedirects(false)` ويرفض أي رابط غير `https://` أو يحتوي `userInfo` أو منفذًا غير `443` في كل قفزة شبكة.
- **قناة التوزيع الرسمية**: التوزيع حصريًا كملف **`APK` موقّع مباشر عبر `GitHub Releases` ومتجر الويب** (وليس عبر `Google Play`، لأن سياسة `Google Play` تحظر متاجر التطبيقات الخارجية واستخدام `REQUEST_INSTALL_PACKAGES` + `QUERY_ALL_PACKAGES`). لذلك يبني `ci.yml` حزمة `assembleRelease` (`APK`) فقط دون `bundleRelease (AAB)`.
- **الصلاحيات المصرّح بها فقط** (تُوثّق كاملةً في `SECURITY.md`، مع فحص حظر صارم في `CI` ضد `AD_ID` و`RECORD_AUDIO` و`gms.ads` ومكتبات الذكاء الاصطناعي):
  - `INTERNET` و`ACCESS_NETWORK_STATE` (لجلب الفهارس وتنزيل حزم `APK`).
  - `REQUEST_INSTALL_PACKAGES` (لطلب تثبيت الـ `APK` من النظام).
  - `REQUEST_DELETE_PACKAGES` (لإلغاء تثبيت تطبيق من صفحة تفاصيله إن رغب المستخدم).
  - `QUERY_ALL_PACKAGES` (ضروري على `Android 11+` لأن المستخدم يستطيع إضافة أي مستودع خارجي بمعرّف حزمة غير معروف وقت البناء، ولا يمكن رصد النسخة المثبّتة والتحديثات بدونه).
  - `POST_NOTIFICATIONS` (اختياري على `Android 13+` لإشعارات التحديثات الجديدة).
  - `FOREGROUND_SERVICE` و`FOREGROUND_SERVICE_DATA_SYNC` (لضمان استمرار تنزيل حزم `APK` التي بدأها المستخدم دون إلغاء من النظام في `Android 14/15` عند الانتقال لتطبيق آخر)، إضافةً لصلاحيات `WorkManager` القياسية المدمجة (`WAKE_LOCK` و`RECEIVE_BOOT_COMPLETED`). ويعمل فحص `WorkManager` في الخلفية **للكشف والإشعار فقط** دون تنزيل تلقائي صامت للـ `APK`.
- **التخزين المحلي**: `Room SQLite` لحفظ المصادر المضافة وكاش التطبيقات ووسوم `ETag` وسجل التنزيلات، و`DataStore` للإعدادات.
- **توقيع الإصدار والتهيئة الأولى (`Bootstrap`)**: مفتاح `RSA-2048` دائم لـ `موري ستور` (عبر `GitHub Actions Secrets`: `MORISTORE_KEYSTORE_BASE64` و`MORISTORE_KEYSTORE_PASSWORD` و`MORISTORE_KEY_ALIAS` و`MORISTORE_KEY_PASSWORD`). يبدأ `mori-repo.json` بالتطبيقات الثلاثة المنشورة فعليًا (`سَكينة` و`فاليث` و`ظل`) لضمان نجاح `validate_registry.py` من أول يوم، وبمجرد نشر أول إصدار موقّع لـ `موري ستور v1.0.0` على `GitHub Releases` يضيفه سكربت المزامنة تلقائيًا إلى الفهرس لتفعيل التحديث الذاتي.

---

## ٤. الأساليب المعمارية المدروسة والنهج المختار (`Approaches`)

دُرست ثلاثة مسارات بناء قبل اعتماد هذا التصميم:
1. **مستودع موحّد بدون سيرفر (`Zero-Server GitHub Monorepo`) — المختار**: فهرس `registry/mori-repo.json` + تطبيق أندرويد أصلي (`android/`) + متجر ويب (`web/` على `GitHub Pages`) + أتمتة `GitHub Actions`. يحقق تكلفة `\$0` وخصوصية كاملة وبنية مطابقة لتطبيقات `Moryjin` مع معالجة حد `GitHub API` بـ `ETag` وكاش محلي وخيار `Token` شخصي اختياري.
2. **واجهة خلفية سحابية (`Cloudflare Workers / Supabase`)**: رُفض في المرحلة الأولى لأنه يضيف إدارة خوادم وحسابات وتكلفة صيانة دون ضرورة قبل الإطلاق الأول.
3. **الاعتماد الكامل على صيغة `F-Droid Index v2`**: رُفض في `v1.0.0` لتعقيد الصيغة وصعوبة إنشاء مصدر جديد لمطور مستقل مقارنةً بملف `mori-repo.json` البسيط، مع بقاء الباب مفتوحًا لإضافته لاحقًا كمحول مصدر مستقل.

---

## ٥. مواصفات الفهرس المفتوح (`Mori Repo JSON v1`)

يستضيف كل مصدر قياسي ملف `JSON` عبر `HTTPS` (الرابط الرسمي الافتراضي: `https://moryjin.github.io/mori-store/registry/mori-repo.json` مع احتياطي `https://raw.githubusercontent.com/Moryjin/mori-store/main/registry/mori-repo.json`).

```json
{
  "schemaVersion": 1,
  "repoId": "moryjin-official",
  "nameAr": "مصدر موري الرسمي",
  "nameEn": "Moryjin Official",
  "descriptionAr": "التطبيقات الرسمية الموقّعة ومفتوحة المصدر من منظومة موري.",
  "descriptionEn": "Signed open-source Android apps from Moryjin.",
  "maintainer": "Moryjin",
  "website": "https://moryjin.github.io/mori-store/",
  "updatedAt": "2026-12-28T20:00:00Z",
  "apps": [
    {
      "id": "sakinah",
      "packageName": "com.app.sakinah",
      "developer": "Moryjin",
      "trustTier": "OFFICIAL_MORYJIN",
      "nameAr": "سَكينة",
      "nameEn": "Sakinah",
      "taglineAr": "مكتبة إسلامية عربية بقاعدة لا سند لا نص وخطوط Amiri ومواقيت صلاة أوفلاين.",
      "taglineEn": "Arabic Islamic library with mandatory source attribution, Amiri fonts, and offline prayer times.",
      "category": "knowledge",
      "accentHex": "#174E4F",
      "iconUrl": "https://moryjin.github.io/sakinah-islamic-library/assets/icon.png",
      "bannerUrl": "https://moryjin.github.io/sakinah-islamic-library/assets/sakinah-v4-showcase.png",
      "screenshots": [
        "https://moryjin.github.io/sakinah-islamic-library/assets/sakinah-v4-showcase.png",
        "https://moryjin.github.io/sakinah-islamic-library/assets/sakinah-v22-screens-showcase.png"
      ],
      "repoUrl": "https://github.com/Moryjin/sakinah-islamic-library",
      "websiteUrl": "https://moryjin.github.io/sakinah-islamic-library/",
      "license": "MIT",
      "minSdk": 24,
      "antiFeatures": [],
      "highlightsAr": [
        "المصحف الكريم (114 سورة) بخط Amiri Quran وأسطح قراءة مخصصة",
        "قارئ داخلي لـ 48 كتاباً من الشاملة + الصحيحان وحصن المسلم",
        "مواقيت الصلاة وبوصلة القبلة دون إنترنت و0% AI"
      ],
      "latestRelease": {
        "versionName": "4.1.0",
        "versionCode": 40100,
        "publishedAt": "2026-12-28T20:02:26Z",
        "changelogAr": "تضمين خطوط Amiri، أسطح القراءة الأربعة، وتقوية أمان الشبكة والنسخ الاحتياطي.",
        "apkUrl": "https://github.com/Moryjin/sakinah-islamic-library/releases/download/v4.1.0/sakinah-v4.1.0-kotlin.apk",
        "apkSizeBytes": 5157628,
        "apkSha256": "a6816d62f25f592395cbed110a8e9f94a5eb6a847318c3070b05977e3e77d7e3",
        "signingCertSha256": "09:98:54:CA:88:D1:4E:4B:BD:14:5C:3C:C6:17:33:24:C7:CF:A4:31:CD:89:6A:DD:CA:04:18:85:08:ED:C8:2F"
      },
      "desktopAssets": [
        {
          "platform": "windows",
          "labelAr": "مثبّت ويندوز (x64)",
          "labelEn": "Windows Installer (x64)",
          "fileName": "Example-Setup.exe",
          "downloadUrl": "https://github.com/Moryjin/Vaelith/releases/download/v1.1.0/Vaelith-1.1.0-Ren-Setup.exe",
          "sizeBytes": 107413965,
          "sha256": "6704f6efbab62ee6ebe7dca3b060f20e90084383212ac76e47d01a35d9698d89"
        }
      ]
    }
  ]
}
```

### قواعد عقد الفهرس المفتوح (`Schema Contract v1`)
- **فصل مستويات الثقة داخل الفهرس الرسمي**: يحمل كل تطبيق حقل `developer` وحقل `trustTier` بقيمتين قياسيتين فقط: `OFFICIAL_MORYJIN` (شارة `رسمي · موري`، محصور بتطبيقات `Moryjin` فقط) أو `COMMUNITY_VERIFIED` (شارة `مجتمع موثّق` لتطبيقات المطورين الخارجيين المقبولة لاحقًا عبر `PR`) — فلا تُخلط التطبيقات الخارجية أبدًا بشارة موري الرسمية.
- **مرونة التعريب للمصادر الخارجية**: في الفهرس الرسمي حقول `*Ar` إلزامية؛ أما في المصادر الخارجية المضافة (`MORI_REPO`) فحقول `nameAr`/`taglineAr`/`changelogAr` اختيارية، ويُعتمد `nameEn`/`taglineEn`/`changelogEn` تلقائيًا عند غيابها لتعمل المصادر العالمية بسلاسة.
- **قائمة `antiFeatures` القياسية**: قيم ثابتة فقط (`NON_FREE_NET`، `NON_FREE_DEP`، `TRACKING`، `ADS`، `PROPRIETARY_ASSETS`، `NO_CHECKSUM`) تُعرض كشارات تنبيه شفافة داخل صفحة التطبيق (وفارغة `[]` لجميع تطبيقات `Moryjin`).
- **حقل `desktopAssets`**: قائمة اختيارية (تُعرض على متجر الويب لنسخ `Windows/Linux/macOS` مثل `VÆLITH`)، وكل عنصر فيها يلتزم بـ `{ platform, labelAr, labelEn, fileName, downloadUrl, sizeBytes, sha256 }`.

### سياسة المزامنة الآلية وأمان سلسلة الإمداد (`sync_official_releases.py`)
- يعمل سكربت المزامنة في `GitHub Actions (ubuntu-latest)` فقط على التطبيقات ذات `trustTier == "OFFICIAL_MORYJIN"`.
- يجلب أحدث إصدار من `GitHub Releases API`، يطابق ملف الأندرويد عبر الامتداد `.apk` (وملفات ويندوز عبر `.exe`/`.zip` إن وُجدت)، يحسب `SHA-256` الفعلي، ويستخرج `versionCode` و`signingCertSha256` مباشرةً من الـ `APK` المنزّل عبر أدوات `Android SDK` (`aapt2` و`apksigner`).
- **تثبيت شهادة التوقيع (`Cert Pinning`)**: إذا كان للتطبيق `signingCertSha256` مسجل مسبقًا في `mori-repo.json` وجاء الإصدار الجديد بتوقيع مختلف، **يفشل السكربت فورًا ويوقف التحديث** لحماية سلسلة الإمداد ومنع تسرب أي حزمة غير أصلية.
- يستخلص `changelogAr` تلقائيًا من نص ملاحظات الإصدار على `GitHub` (تنظيف `HTML` وأخذ أول فقرة ملخصة، دون أي ذكاء اصطناعي) مع نص احتياطي `"إصدار جديد <versionName>"`.
- بعد اجتياز `validate_registry.py` وفحص تثبيت الشهادة، يدفع التحديث مباشرة إلى `main` (ليتحدث `GitHub Pages` تلقائيًا).

### التطبيقات الرسمية المبدئية في الفهرس (بيانات فعلية موثّقة)
1. **سَكينة (`Sakinah`)**: `com.app.sakinah` · `v4.1.0` (`40100`) · `Moryjin/sakinah-islamic-library`
2. **فاليث (`VÆLITH`)**: `com.moryjin.moriyumi` · `v1.1.1` (`80003`) · `Moryjin/Vaelith` *(مع عرض روابط نسخة ويندوز في `desktopAssets` على متجر الويب)*
3. **ظل (`Zill`)**: `com.app.sirajmessenger` · `v9.0.0` (`90000`) · `Moryjin/Zill`
4. **موري ستور (`Mori Store`)**: `com.moryjin.moristore` · يُضاف آليًا إلى الفهرس فور نشر أول إصدار موقّع `v1.0.0` على `GitHub Releases` لتفعيل التحديث الذاتي.

---

## ٦. محرك المصادر الخارجية والسياسة الأمنية (`External Sources & Trust`)

يدعم **موري ستور** ثلاثة أنواع من المصادر داخل جدول `sources` في `Room`:

| نوع المصدر | مثال الإدخال | الشارة الظاهرة للمستخدم | كيف يُجلب ويُتحقق منه؟ |
| :--- | :--- | :--- | :--- |
| **مصدر موري الرسمي (`OFFICIAL`)** | مثبّت مسبقًا (لا يُحذف، يُحدّث تلقائيًا) | `رسمي · موري` (زمردي) | يجلب `mori-repo.json` مع `ETag`؛ التحقق من `apkSha256` إلزامي (`100%`). |
| **مصدر `Mori Repo JSON` مضاف (`MORI_REPO`)** | `https://example.com/mori-repo.json` | `مصدر مضاف` (ذهبي) | يتحقق من `HTTPS` وصلاحية `schemaVersion == 1` ووجود `packageName` و`apkUrl` (`HTTPS`). إذا وُجد `apkSha256` فالتحقق إلزامي؛ وإن غاب يُعرض تنبيه واضح قبل التثبيت. |
| **مستودع `GitHub` مباشر (`GITHUB_REPO`)** | `https://github.com/owner/repo` أو `owner/repo` | `GitHub مباشر` (سماوي) | يستعلم `https://api.github.com/repos/{owner}/{repo}/releases/latest` مع `If-None-Match` (`ETag`). يختار أنسب ملف `.apk` (يفضّل `universal` أو `arm64-v8a` حسب `Build.SUPPORTED_ABIS` للمعالج، مع خيار للمستخدم لاختيار ملف `APK` آخر إن وُجدت عدة ملفات). يستخرج `SHA-256` تلقائيًا من حقل `asset.digest` في `GitHub API` أو من ملف `SHA256SUMS.txt` المرفق في نفس الإصدار. |

### قواعد الأمان وحل التعارضات
- **كشف `packageName` لروابط `GitHub` المباشرة**: قبل أول تثبيت لمستودع `GitHub` خارجي قد لا يكون `packageName` معروفًا من API وحده؛ بمجرد تنزيل الـ `APK` وقبل التثبيت يقرأ التطبيق `packageName` و`versionCode` وبصمة الشهادة محليًا عبر `PackageManager.getPackageArchiveInfo(...)` ويحفظها في `Room` لربط التحديثات المستقبلية تلقائيًا!
- **مقارنة الإصدارات ومنع الرجوع لإصدار أقدم (`Downgrade Guard`)**: تُقارن الإصدارات عبر `versionCode` عند توفره (لـ `Mori Repo` والتطبيقات المثبّتة)، وعبر مقارنة دلالية للإصدارات (`SemVer` مثل `v4.1.0 > v4.0.0`) لروابط `GitHub` المباشرة. ونظرًا لأن `PackageInstaller` في أندرويد يرفض التثبيت الرجعي لإصدارات `Release`، يُحظر الرجوع لإصدار أقدم تلقائيًا داخل التطبيق مع رسالة توجيه واضحة للمستخدم (حذف النسخة الحالية يدويًا بعد حفظ بياناته إن أراد الرجوع).
- **تطابق شهادة التوقيع (`Signing Cert Continuity`)**: قبل إرسال أي تحديث إلى `PackageInstaller`، يقارن التطبيق بصمة `SHA-256` لشهادة الـ `APK` المنزّل مع شهادة التطبيق المثبّت حاليًا على الجهاز؛ إذا اختلفت الشهادة يوقف التثبيت فورًا ويعرض رسالة عربية واضحة تشرح أن التوقيع مختلف (مما يحمي من استبدال التطبيق بحزمة مزورة ويمنع فشل أندرويد الغامض).
- **تعارض نفس `packageName` بين مصدرين**: لا تُدمج الحزم عشوائيًا؛ يعرض المتجر المصدر الرسمي افتراضيًا مع قائمة تبديل المصدر داخل صفحة التطبيق إذا أضاف المستخدم مصدرًا آخر يحتوي نفس الحزمة.
- **مشاركة واستيراد المصادر**: يمكن للمستخدم تصدير/استيراد قائمة مصادره بصيغة `JSON`، أو إضافة مصدر عبر رابط عميق `moristore://add-source?url=...`.

---

## ٧. بنية المشروع (`Monorepo Architecture`)

```text
mori-store/
├── registry/
│   ├── mori-repo.json                  # الفهرس الرسمي الموحّد (مصدر الحقيقة الواحد)
│   └── scripts/
│       ├── validate_registry.py        # فحص صارم للبنية والروابط وSHA-256 في CI
│       └── sync_official_releases.py   # مزامنة تلقائية لأحدث إصدارات Moryjin من GitHub Releases
├── android/                            # تطبيق أندرويد أصلي (Kotlin 2.1.20 + Compose Material 3)
│   ├── app/                            # MainActivity، الشاشات، PackageInstaller، WorkManager
│   └── core/
│       ├── model/                      # نماذج MoriRepo، StoreApp، SourceEntry، DownloadState
│       ├── security/                   # HTTPS-only، Redirect Guard، SHA-256 Verifier، Cert Matcher، SemVer
│       ├── database/                   # Room (Sources, CachedApps, Downloads) + DataStore (Prefs, Optional GH Token)
│       ├── data/                       # MoriRepoClient، GitHubReleaseClient (ETag)، ApkDownloadManager، InstalledAppsScanner
│       └── ui/                         # ثيم موري ستور (داكن/نهاري/AMOLED)، خطوط عربية مضمّنة، مكونات وشارات الثقة
├── web/                                # متجر الويب الثابت على GitHub Pages
│   ├── index.html                      # واجهة المتجر (RTL، بحث، تصنيفات، بطاقات، تحميل APK + نسخ SHA-256)
│   ├── styles.css                      # تصميم داكن/فاتح متجاوب
│   └── app.js                          # يقرأ ../registry/mori-repo.json + يعرض روابط Android وWindows
├── .github/workflows/
│   ├── ci.yml                          # Privacy/Zero-AI gate + Registry validation + 6-module tests + Signed APK Build
│   ├── sync-registry.yml               # تحديث آلي يومي/يدوي للفهرس الرسمي من GitHub Releases
│   └── deploy-pages.yml                # نشر web/ + registry/ على GitHub Pages
├── docs/superpowers/specs/             # وثائق التصميم وخطط التنفيذ
├── README.md / README_EN.md / SECURITY.md / LICENSE
└── الذكريات.md / Lessons_Learned.md
```

---

## ٨. تصميم الشاشات وتدفق المستخدم (`UX & Text Sketch`)

يعمل التطبيق بـ `4` تبويبات رئيسية في الشريط السفلي (أو `NavigationRail` على التابلت `>= 600dp`):
1. **الاستكشاف (`Explore`)**: شريط بحث فوري، فلاتر التصنيف (`الكل / المعرفة / الإنتاجية / المراسلة / الأدوات / مصادر خارجية`)، بطاقة مميزة لأحدث إصدار رسمي، وقائمة التطبيقات بشارة المصدر والحالة (`تثبيت` / `تحديث` / `مثبّت`).
2. **التحديثات (`Updates`)**: يعرض التطبيقات المثبّتة التي لها إصدار أحدث مع زر `تحديث` لكل تطبيق وزر `فحص التحديثات الآن`، وقسم `التطبيقات المثبّتة` لمتابعة ما يديره المتجر.
3. **المصادر (`Sources`)**: يعرض «مصدر موري الرسمي» بالأعلى، وتحته قائمة المصادر المضافة (`Mori Repo JSON` و`مستودعات GitHub المباشرة`) مع زر `+ إضافة مصدر` (حقل لصق رابط يكتشف تلقائيًا هل هو `mori-repo.json` أم `github.com/owner/repo`، مع زر تفعيل/تعطيل وحذف وتحديث يدوي).
4. **الإعدادات (`Settings`)**: اختيار المظهر (`داكن / نهاري / AMOLED`)، فترة الفحص التلقائي بالخلفية (`كل 6 / 12 / 24 ساعة` أو يدوي)، خيار تنزيل عبر `Wi-Fi` فقط، حقل اختياري لـ `GitHub Personal Access Token` (محلي فقط لتوسيع حد الطلبات لمن يتابع عشرات المستودعات)، تصدير/استيراد المصادر، وملخص الخصوصية والصلاحيات.

### رسم نصي للشاشة الرئيسية وصفحة التطبيق

```text
┌──────────────────────────────────────────┐
│  موري ستور              [🔍 بحث...] [↻]  │
├──────────────────────────────────────────┤
│  [الكل] [المعرفة] [الإنتاجية] [المراسلة] │
│  ┌────────────────────────────────────┐  │
│  │ ✦ رسمي · موري              v4.1.0  │  │
│  │ [أيقونة]  سَكينة                   │  │
│  │ مكتبة إسلامية عربية بقاعدة لا سند  │  │
│  │ 4.92 MB · SHA-256 موثّق   [ تثبيت ]│  │
│  └────────────────────────────────────┘  │
│  ┌────────────────────────────────────┐  │
│  │ ✦ رسمي · موري              v1.1.1  │  │
│  │ [أيقونة]  فاليث (VÆLITH)           │  │
│  │ استوديو كتابة أوفلاين بـ 12 لغة    │  │
│  │ 13.11 MB · SHA-256 موثّق  [ تحديث ]│  │
│  └────────────────────────────────────┘  │
├──────────────────────────────────────────┤
│ [الاستكشاف] [التحديثات(1)] [المصادر] [⚙] │
└──────────────────────────────────────────┘
```

### شاشة تفاصيل التطبيق (`App Detail`)
- أيقونة التطبيق، الاسم، المطور، شارة الثقة (`رسمي · موري` / `مصدر مضاف` / `GitHub مباشر`)، زر الإجراء الأساسي (`تثبيت` / `تحديث` / `فتح` + `إلغاء التثبيت` إذا كان مثبّتًا)، وشريط تقدم التحميل مع زر إلغاء.
- معرض لقطات الشاشة (تمرير أفقي)، سجل التغييرات (`Changelog`)، أبرز المزايا، ومربع **التحقق والأمان**: بصمة `SHA-256` قابلة للنسخ، بصمة شهادة التوقيع، رابط الكود المصدري (`HTTPS`)، واختيار ملف `APK` بديل لروابط `GitHub` متعددة المعماريات.

---

## ٩. ما يُترك للمنفّذ (`Left to the Builder`)

- تفصيل جداول `Room` وأسماء الأعمدة الدقيقة وإصدار قاعدة البيانات (`v1`).
- تفاصيل الرسوم الانتقالية والمسافات الدقيقة وأحجام الأيقونات داخل مكونات `Jetpack Compose` و`CSS` متجر الويب (مع الالتزام بتباين `WCAG AA` و`RTL`).
- تقسيم الحالات والملفات الداخلية لكل شاشة، وصيغة رسائل الخطأ التفصيلية بالعربية عند انقطاع الشبكة أو تجاوز حد `GitHub API` (`HTTP 403/429`).
- اختيار أيقونة موري ستور وتوليد أحجام `mipmap` الخاصة بها.

</div>
