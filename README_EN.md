<h1 align="center">Mori Store (<code>موري ستور</code>)</h1>

<p align="center">
  An open-source Android app store starting with Moryjin's signed apps (Sakinah, VÆLITH, Zill) and expandable with any HTTPS <code>Mori Repo JSON</code> feed or direct <code>GitHub</code> repository. No ads, no accounts, and no AI.
</p>

## Why Mori Store

Installing open-source Android apps directly from GitHub Releases gives you transparency, but checking each repo for updates and verifying SHA-256 hashes by hand gets old fast. Mori Store handles update tracking, checksum verification, and signing-certificate checks in one native Android app, backed by a zero-server GitHub registry and a matching web storefront.

## What it includes

- A single open catalog (`registry/mori-repo.json`) powering both the Android app and the static GitHub Pages storefront, with automated release syncing and signing-certificate pinning in CI.
- A 6-module native Kotlin + Jetpack Compose Android app (`android/`) that detects installed apps, downloads APKs over HTTPS-only with redirect verification, validates SHA-256 hashes and signing continuity, and blocks accidental downgrades.
- Two external source modes out of the box: add any HTTPS `mori-repo.json` repository or paste any `https://github.com/owner/repo` link to track its latest GitHub Release APK with `ETag` caching and automatic `SHA256SUMS.txt` / `asset.digest` extraction.
- Clear trust badges separating first-party `Moryjin` apps from community-verified apps, external JSON feeds, and direct GitHub repos, plus JSON source export/import and `moristore://add-source?url=...` deep links.

## Build and test locally

```bash
python3 registry/scripts/validate_registry.py registry/mori-repo.json
python3 -m unittest discover -s registry/scripts -p "test_*.py" -v

cd android
./gradlew :core:model:test :core:security:test :core:database:testDebugUnitTest :core:data:testDebugUnitTest :core:ui:testDebugUnitTest :app:testDebugUnitTest
./gradlew :app:assembleRelease
```

## Security and license

Permission disclosures, signing-certificate pinning details, and privacy boundaries are documented in [SECURITY.md](SECURITY.md). Released under the [MIT License](LICENSE).
