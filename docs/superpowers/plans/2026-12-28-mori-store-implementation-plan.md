# Mori Store (`موري ستور`) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build the complete zero-server `Mori Store` monorepo (`registry/`, `android/`, `web/`, `.github/workflows/`) supporting `Moryjin`'s official signed Android apps, user-added `Mori Repo JSON` sources, direct `GitHub Releases` repositories, mandatory `HTTPS` + `SHA-256` + signing-certificate verification, background update notifications, and a matching `GitHub Pages` web storefront.

**Architecture:** One canonical open JSON registry (`registry/mori-repo.json`) feeds both a 6-module native Kotlin + Jetpack Compose Android app (`android/`) and a static Arabic-first RTL web storefront (`web/`). The Android app persists sources, cached apps, and HTTP `ETag`s in `Room`, settings and optional GitHub token in `DataStore`, checks updates via `WorkManager`, and installs verified APKs through `PackageInstaller`.

**Tech Stack:** Kotlin `2.1.20`, AGP `8.9.1`, Gradle `8.13`, Jetpack Compose Material 3 (`BOM 2025.04.01`), Room `2.7.1`, DataStore `1.1.4`, OkHttp `4.12.0`, WorkManager `2.10.0`, kotlinx.serialization `1.8.1`, Python 3 (registry validation & CI sync), vanilla HTML/CSS/JS (`web/`).

**Spec:** `docs/superpowers/specs/2026-12-28-mori-store-design.md`

## Global Constraints

- Android `applicationId = "com.moryjin.moristore"`, `minSdk = 24`, `targetSdk = 35`, `compileSdk = 35`, `JDK 17`, `versionCode = 10000`, `versionName = "1.0.0"`.
- Zero ads (`AD_ID`, `gms.ads`), zero `RECORD_AUDIO`, zero AI SDKs or LLM API endpoints (`0% AI`), `android:usesCleartextTraffic="false"`.
- Direct APK distribution only via GitHub Releases & GitHub Pages (`assembleRelease`; no `bundleRelease`).
- Arabic RTL-first UI with locally bundled `IBM Plex Sans Arabic` and `Readex Pro` (`OFL-1.1`, 0 Google Fonts requests in Android); WCAG AA contrast (`>= 4.5:1` text, `>= 3.0:1` interactive borders).
- Network security: shared `MoriTrustedHttp` with `followSslRedirects(false)` and `NetworkInterceptor` enforcing `https://`, no `userInfo`, and port `-1` or `443` on every hop.
- Supply-chain safety: `SHA-256` verification mandatory when provided; `signingCertSha256` pinned in CI sync and verified against installed app certificates prior to update; downgrades hard-blocked with clear Arabic guidance.
- Trust tiers strictly separated: `OFFICIAL_MORYJIN` (`رسمي · موري`), `COMMUNITY_VERIFIED` (`مجتمع موثّق`), `MORI_REPO` (`مصدر مضاف`), `GITHUB_REPO` (`GitHub مباشر`).

## Review Focus

- **Malformed or HTTP redirect URLs in user-added sources**: `MoriSecurityPolicy.isValidSourceUrl` and `MoriTrustedHttp` must reject `http://`, embedded credentials (`user@host`), non-443 ports, and HTTPS-to-HTTP redirects.
- **English-only external `Mori Repo JSON` sources**: parsing must succeed when `*Ar` fields are absent and fall back cleanly to `*En` fields.
- **GitHub Releases multi-asset selection & missing checksums**: `GitHubReleaseParser` must prefer matching ABI / universal `.apk`, extract `SHA-256` from `asset.digest` or `SHA256SUMS.txt`, and surface `NO_CHECKSUM` warning when neither exists.
- **SemVer & downgrade edge cases**: comparing `v4.1.0` vs `4.1.0-beta.1` vs `v10.0.0` vs `v2.0.0` and blocking downgrades when installed `versionCode` is greater than candidate `versionCode`.
- **Signing-certificate mismatch on update**: `MoriSecurityPolicy.verifySigningContinuity` must block upgrades when installed cert SHA-256 differs from candidate APK cert SHA-256 (case/colon-normalized).

---

### Task 1: Open Registry (`registry/mori-repo.json`), Validator, Sync Script & Tests

**Files:**
- Create: `registry/mori-repo.json`
- Create: `registry/scripts/validate_registry.py`
- Create: `registry/scripts/sync_official_releases.py`
- Test: `registry/scripts/test_registry.py`

**Interfaces:**
- Produces: Canonical `registry/mori-repo.json` (`schemaVersion: 1`) seeded with verified `Sakinah v4.1.0`, `Vaelith v1.1.1`, `Zill v9.0.0`.
- Produces: `python registry/scripts/validate_registry.py registry/mori-repo.json` (exit 0 on valid, non-zero on schema/HTTPS/SHA-256/trustTier/antiFeature violation).

- [ ] **Step 1:** Author `registry/mori-repo.json` with verified real metadata for `Sakinah`, `Vaelith` (incl. `desktopAssets`), and `Zill`.
- [ ] **Step 2:** Implement `registry/scripts/validate_registry.py` validating `schemaVersion`, HTTPS-only URLs, 64-hex `sha256`, `trustTier` enum, `antiFeatures` enum, `desktopAssets` contract, and unique `id`/`packageName`.
- [ ] **Step 3:** Implement `registry/scripts/sync_official_releases.py` syncing `OFFICIAL_MORYJIN` repos from GitHub Releases with `aapt2`/`apksigner` inspection and `signingCertSha256` pinning.
- [ ] **Step 4:** Write and run `python -m unittest registry/scripts/test_registry.py` plus `python registry/scripts/validate_registry.py registry/mori-repo.json`. Expected: PASS (exit 0).

---

### Task 2: Android Build Scaffolding + `:core:model` + `:core:security` + Tests

**Files:**
- Create: `android/settings.gradle.kts`, `android/build.gradle.kts`, `android/gradle.properties`, `android/gradle/libs.versions.toml`, Gradle wrapper files (`gradlew`, `gradlew.bat`, `gradle/wrapper/*`)
- Create: `android/core/model/build.gradle.kts`, `android/core/model/src/main/kotlin/com/moryjin/moristore/core/model/MoriStoreModels.kt`
- Create: `android/core/security/build.gradle.kts`, `android/core/security/src/main/kotlin/com/moryjin/moristore/core/security/MoriSecurityPolicy.kt`
- Test: `android/core/security/src/test/kotlin/com/moryjin/moristore/core/security/MoriSecurityUnitTest.kt`

**Interfaces:**
- Produces: Serializable models `MoriRepoDocument`, `StoreAppEntry`, `AppReleaseInfo`, `DesktopAssetInfo`, `TrustTier`, `AntiFeature`, `SourceKind`, `SourceRecord`, `InstalledAppInfo`, `UpdateComparisonResult`.
- Produces: `MoriSecurityPolicy` (`isTrustedHttpsUrl`, `parseGitHubRepoSlug`, `normalizeFingerprint`, `verifySha256Hex`, `verifySigningContinuity`, `compareVersions`, `contrastRatio`).

- [ ] **Step 1:** Scaffold Gradle 8.13 + AGP 8.9.1 + Kotlin 2.1.20 multi-module structure (`:core:model`, `:core:security`, `:core:database`, `:core:data`, `:core:ui`, `:app`).
- [ ] **Step 2:** Implement `:core:model` DTOs including localization fallback helpers (`displayNameAr()`, `displayTaglineAr()`, `displayChangelogAr()`).
- [ ] **Step 3:** Implement `:core:security` (`MoriSecurityPolicy`) covering URL validation, GitHub URL/slug parsing, SemVer + versionCode comparison with downgrade detection, SHA-256 verification, cert continuity matching, and WCAG AA contrast ratio.
- [ ] **Step 4:** Write unit tests in `MoriSecurityUnitTest.kt` covering all Review Focus cases and run `.\gradlew.bat :core:model:test :core:security:test`.

---

### Task 3: `:core:database` + `:core:data` (Sources, GitHub Releases, ETag Cache, APK Downloader) + Tests

**Files:**
- Create: `android/core/database/build.gradle.kts`, `android/core/database/src/main/kotlin/com/moryjin/moristore/core/database/MoriStoreDatabase.kt`, `MoriStorePreferences.kt`
- Create: `android/core/data/build.gradle.kts`, `android/core/data/src/main/kotlin/com/moryjin/moristore/core/data/MoriTrustedHttp.kt`, `GitHubReleaseParser.kt`, `MoriStoreRepository.kt`, `ApkDownloadManager.kt`
- Test: `android/core/data/src/test/kotlin/com/moryjin/moristore/core/data/MoriDataUnitTest.kt`

**Interfaces:**
- Consumes: `:core:model`, `:core:security`, `:core:database`.
- Produces: `MoriTrustedHttp.newClient(...)`, `GitHubReleaseParser.parseLatestRelease(...)`, `MoriStoreRepository` (`syncAllSources`, `addSourceUrl`, `removeSource`, `toggleSource`, `exportSourcesJson`, `importSourcesJson`), `ApkDownloadManager` (`downloadAndVerifyApk`, `cancelDownload`).

- [ ] **Step 1:** Implement `Room` entities/DAOs (`SourceEntity`, `CachedAppEntity`) and `DataStore` (`StoreSettings`: theme, auto-check interval hours, Wi-Fi-only flag, optional GitHub PAT).
- [ ] **Step 2:** Implement `MoriTrustedHttp` (no SSL downgrade + `NetworkInterceptor` HTTPS-only hop check), `GitHubReleaseParser` (ABI-aware APK selection + `asset.digest` + `SHA256SUMS.txt` parsing), and `MoriStoreRepository` (ETag conditional caching + bundled fallback official registry).
- [ ] **Step 3:** Implement `ApkDownloadManager` with streaming progress, `.part` cleanup, mandatory SHA-256 verification when expected hash is present, and stale APK cache pruning.
- [ ] **Step 4:** Write unit tests in `MoriDataUnitTest.kt` covering English-only Mori Repo fallback, GitHub multi-ABI APK picking, `SHA256SUMS.txt` extraction, `NO_CHECKSUM` tagging, and `MoriTrustedHttp` hardening.

---

### Task 4: `:core:ui` + `:app` (Theme, Screens, PackageInstaller, Foreground Service, WorkManager, Deep Links) + Tests

**Files:**
- Create: `android/core/ui/build.gradle.kts`, `MoriTheme.kt`, `MoriComponents.kt`, bundled `IBM Plex Sans Arabic` & `Readex Pro` fonts, `MoriThemeContrastUnitTest.kt`
- Create: `android/app/build.gradle.kts`, `AndroidManifest.xml`, `proguard-rules.pro`, `res/xml/mori_file_paths.xml`, `res/values/themes.xml`, launcher vector/mipmap icons
- Create: `android/app/src/main/kotlin/com/moryjin/moristore/MainActivity.kt`, `MoriStoreViewModel.kt`, `install/MoriPackageInstaller.kt`, `install/ApkDownloadForegroundService.kt`, `work/MoriUpdateCheckWorker.kt`, `ui/screens/ExploreScreen.kt`, `UpdatesScreen.kt`, `SourcesScreen.kt`, `SettingsScreen.kt`, `AppDetailScreen.kt`
- Test: `android/app/src/test/kotlin/com/moryjin/moristore/MoriAppUnitTest.kt`

**Interfaces:**
- Consumes: `:core:model`, `:core:security`, `:core:database`, `:core:data`, `:core:ui`.
- Produces: Complete native Android app with 4 bottom tabs / tablet `NavigationRail`, app detail screen, trust badges, `PackageInstaller` + signing-cert check + downgrade guard, `moristore://add-source?url=...` deep links, and `WorkManager` update notifier.

- [ ] **Step 1:** Implement `:core:ui` theme (`DARK`, `LIGHT`, `AMOLED`) with WCAG AA unit tests and reusable RTL components (`MoriCard`, `TrustBadge`, `MoriTopBar`, `MoriBottomBar`, `MoriTabletRail`).
- [ ] **Step 2:** Implement `MoriPackageInstaller` (installed apps scanner, `getPackageArchiveInfo` cert & `packageName` inspector, cert continuity guard, `PackageInstaller` session + uninstall intent) and `ApkDownloadForegroundService` + `MoriUpdateCheckWorker`.
- [ ] **Step 3:** Implement `MoriStoreViewModel`, `MainActivity` (with `SplashScreen` + `moristore://add-source` deep link handler), and all 5 screens (`Explore`, `Updates`, `Sources`, `Settings`, `AppDetail`).
- [ ] **Step 4:** Write `MoriAppUnitTest.kt` testing deep link parsing, source deduplication/priority, and export/import source filtering.

---

### Task 5: Web Storefront (`web/`), CI/CD Workflows (`.github/workflows/`), Docs & Full Verification

**Files:**
- Create: `web/index.html`, `web/styles.css`, `web/app.js`
- Create: `.github/workflows/ci.yml`, `.github/workflows/sync-registry.yml`, `.github/workflows/deploy-pages.yml`
- Create: `README.md`, `README_EN.md`, `SECURITY.md`, `CONTRIBUTING.md`, `LICENSE`

- [ ] **Step 1:** Build responsive Arabic RTL web storefront (`web/`) loading `../registry/mori-repo.json` with live search, category filters, dark/light switcher, official Mori Store APK hero, app cards, desktop downloads (`Vaelith` Windows), and 1-click `SHA-256` copy.
- [ ] **Step 2:** Author `.github/workflows/ci.yml` (Zero-Ads/Zero-AI gate + registry validation + 6-module unit tests + signed APK build), `sync-registry.yml`, and `deploy-pages.yml`.
- [ ] **Step 3:** Author clean human-voiced `README.md`, `README_EN.md`, `SECURITY.md`, `CONTRIBUTING.md`, and `LICENSE`.
- [ ] **Step 4:** Run full verification: Python registry validator + tests + full 6-module Gradle test suite + `:app:assembleDebug` + privacy/zero-AI checks!
