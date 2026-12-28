<div dir="rtl" align="right">

# المساهمة في موري ستور (`CONTRIBUTING.md`)

نرحب بالمساهمات في الشيفرة البرمجية، وتحسين الواجهة، وإضافة تطبيقات مفتوحة المصدر موثّقة إلى الفهرس الرسمي.

## إضافة تطبيق مفتوح المصدر إلى الفهرس الرسمي
1. تأكد أن التطبيق مفتوح المصدر، خالٍ من البرمجيات الخبيثة، ويوفّر رابط تنزيل `APK` عبر `HTTPS` وبصمة `SHA-256` صحيحة.
2. أضف مدخل تطبيقك إلى `registry/mori-repo.json` مع تعيين `"trustTier": "COMMUNITY_VERIFIED"` (حقل `OFFICIAL_MORYJIN` محجوز لتطبيقات `Moryjin` فقط).
3. افحص الملف محليًا قبل فتح `Pull Request`:
   ```bash
   python3 registry/scripts/validate_registry.py registry/mori-repo.json
   ```
4. افتح `Pull Request` وسيجري فحص `CI` تلقائيًا.

## إنشاء مصدر خارجي مستقل (`Mori Repo JSON`)
يمكنك استضافة ملف `mori-repo.json` على موقعك أو `GitHub Pages` باتباع `schemaVersion: 1` الموجود في `registry/mori-repo.json`، ومشاركة الرابط مع المستخدمين ليضيفوه مباشرة من تبويب **المصادر** أو عبر الرابط العميق `moristore://add-source?url=<encoded-https-url>`.

</div>
