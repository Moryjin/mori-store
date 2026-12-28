<div dir="rtl" align="right">

<h1 align="center">موري ستور (<code>Mori Store</code>)</h1>

<p align="center">
  متجر تطبيقات أندرويد مفتوح المصدر يبدأ بتطبيقات موري الموقّعة (سَكينة، فاليث، ظل) ويتيح لك إضافة مصادرك الخاصة بصيغة <code>Mori Repo JSON</code> أو عبر روابط مستودعات <code>GitHub</code> المباشرة، بلا إعلانات ولا حسابات ولا ذكاء اصطناعي.
</p>

## لماذا موري ستور؟

تثبيت التطبيقات مفتوحة المصدر من `GitHub Releases` يمنحك حرية وشفافية، لكنه يتعب المستخدم حين يضطر لمراجعة صفحات الإصدارات يدويًا لكل تطبيق والتأكد من بصمة `SHA-256` بنفسه. بُني **موري ستور** ليجمع تطبيقات موري في مكان واحد على هاتفك، وفي الوقت نفسه يظل متجرًا مفتوحًا يمكنك توسيعه بأي مصدر خارجي أو مستودع `GitHub` تثق به.

## ما الذي يقدمه المتجر؟

- فهرس مفتوح واحد (`registry/mori-repo.json`) يغذّي تطبيق الأندرويد ومتجر الويب معًا، مع مزامنة آلية لإصدارات **سَكينة** و**فاليث** و**ظل** وتثبيت شهادة التوقيع (`Cert Pinning`) في `CI`.
- تطبيق أندرويد أصلي (`Kotlin` و`Jetpack Compose`) يكتشف النسخ المثبّتة، ويعرض التحديثات، ويتحقق من بصمة `SHA-256` وتطابق شهادة التوقيع قبل فتح مثبّت النظام، مع حظر التثبيت الرجعي التلقائي.
- دعم كامل لإضافة المصادر الخارجية من تبويب **المصادر**: إما عبر رابط ملف `mori-repo.json` (`HTTPS`) أو بلصق رابط أي مستودع `https://github.com/owner/repo` لمتابعة أحدث `APK` وقراءة `SHA256SUMS.txt` أو `asset.digest` تلقائيًا مع كاش `ETag`.
- فصل بصري صريح لدرجة الثقة (`رسمي · موري`، `مجتمع موثّق`، `مصدر مضاف`، `GitHub مباشر`)، وروابط عميقة `moristore://add-source?url=...`، وتصدير/استيراد المصادر بصيغة `JSON`.
- واجهة ويب ثابتة (`web/`) تُنشر على `GitHub Pages` لعرض التطبيقات ونسخ بصمات `SHA-256` وتحميل نسخ الأندرويد والويندوز مباشرة.

## إضافة تطبيقك أو مصدرك

- لإضافة مصدرك على هاتفك: افتح تبويب **المصادر** والصق رابط `mori-repo.json` أو `https://github.com/owner/repo`.
- لاقتراح إضافة تطبيق مفتوح المصدر إلى الفهرس الرسمي بشارة `مجتمع موثّق`: راجع [CONTRIBUTING.md](CONTRIBUTING.md) وأرسل `Pull Request` على `registry/mori-repo.json`، وسيتحقق `CI` تلقائيًا من المخطط والروابط والبصمات.

## الأمان والخصوصية

راجع [SECURITY.md](SECURITY.md) لتفاصيل جميع الصلاحيات المستخدمة (بما فيها سبب حاجة متجر مفتوح المصدر إلى `REQUEST_INSTALL_PACKAGES` و`QUERY_ALL_PACKAGES`)، وسياسة منع الاتصالات غير المشفرة (`usesCleartextTraffic="false"`) وفحص التحويلات.

</div>

<details>
<summary>Build and run tests locally</summary>

```bash
# Validate registry and supply-chain tests
python3 registry/scripts/validate_registry.py registry/mori-repo.json
python3 -m unittest discover -s registry/scripts -p "test_*.py" -v

# Run all 6 Android module unit tests
cd android
./gradlew :core:model:test :core:security:test :core:database:testDebugUnitTest :core:data:testDebugUnitTest :core:ui:testDebugUnitTest :app:testDebugUnitTest
./gradlew :app:assembleRelease
```

</details>

<div dir="rtl" align="right">

## الترخيص

مفتوح المصدر برخصة [MIT License](LICENSE).

</div>
