<div dir="rtl" align="right">

# الدروس المستفادة (`Lessons_Learned.md`) — مشروع موري ستور

---

## ١. دروس استباقية منقولة من مراجعة التصميم (`2026-12-28`)
- **النقطة / الوقاية (`Prevention`)**:
  1. منع تسلّل `Google Play AAB` لمشروع متجر تطبيقات خارجي (`REQUEST_INSTALL_PACKAGES` + `QUERY_ALL_PACKAGES` محظوران في سياسة Play).
  2. تثبيت بصمة شهادة التوقيع (`signingCertSha256`) في سكربت المزامنة `sync_official_releases.py` وفحص تطابقها مع التطبيق المثبّت قبل `PackageInstaller` لمنع هجمات سلسلة الإمداد وأخطاء `INSTALL_FAILED_UPDATE_INCOMPATIBLE`.
  3. فصل `trustTier` (`OFFICIAL_MORYJIN` مقابل `COMMUNITY_VERIFIED`) داخل الفهرس الرسمي منذ `v1` حتى لا تختلط تطبيقات المجتمع بتطبيقات موري الرسمية.
  4. استخدام `MoriTrustedHttp` بـ `NetworkInterceptor` و`followSslRedirects(false)` في كل عميل `OkHttp` منذ اليوم الأول، وإدراج `:core:ui:testDebugUnitTest` في `ci.yml`.

</div>
