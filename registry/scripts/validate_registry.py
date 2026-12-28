#!/usr/bin/env python3
"""Strict schema and security validator for Mori Repo JSON v1 files."""

from __future__ import annotations

import json
import re
import sys
from pathlib import Path
from typing import Any
from urllib.parse import urlparse

VALID_TRUST_TIERS = {"OFFICIAL_MORYJIN", "COMMUNITY_VERIFIED"}
VALID_ANTI_FEATURES = {
    "NON_FREE_NET",
    "NON_FREE_DEP",
    "TRACKING",
    "ADS",
    "PROPRIETARY_ASSETS",
    "NO_CHECKSUM",
}
VALID_DESKTOP_PLATFORMS = {"windows", "linux", "macos"}
VALID_CATEGORIES = {"knowledge", "productivity", "messaging", "tools", "media", "privacy", "other"}

SHA256_RE = re.compile(r"^[0-9a-f]{64}$")
CERT_SHA256_RE = re.compile(r"^([0-9A-Fa-f]{2}:){31}[0-9A-Fa-f]{2}$")
HEX_COLOR_RE = re.compile(r"^#[0-9A-Fa-f]{6}$")
PKG_NAME_RE = re.compile(r"^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z0-9_]+)+$")
APP_ID_RE = re.compile(r"^[a-z0-9][a-z0-9_-]{1,63}$")


def is_safe_https_url(url: Any) -> bool:
    if not isinstance(url, str):
        return False
    raw = url.strip()
    if not raw.startswith("https://"):
        return False
    try:
        parsed = urlparse(raw)
    except ValueError:
        return False
    if parsed.scheme != "https" or not parsed.hostname:
        return False
    if parsed.username is not None or parsed.password is not None:
        return False
    if parsed.port not in (None, 443):
        return False
    return True


def validate_repo_document(doc: Any, *, require_arabic: bool = True) -> list[str]:
    errors: list[str] = []
    if not isinstance(doc, dict):
        return ["Root JSON must be an object."]

    if doc.get("schemaVersion") != 1:
        errors.append(f"schemaVersion must be 1, got {doc.get('schemaVersion')!r}")

    for field in ("repoId", "maintainer", "updatedAt"):
        if not isinstance(doc.get(field), str) or not doc[field].strip():
            errors.append(f"Missing or empty top-level field: {field}")

    if require_arabic and (not isinstance(doc.get("nameAr"), str) or not doc["nameAr"].strip()):
        errors.append("Missing or empty top-level field: nameAr")
    if not (isinstance(doc.get("nameAr"), str) and doc["nameAr"].strip()) and not (
        isinstance(doc.get("nameEn"), str) and doc["nameEn"].strip()
    ):
        errors.append("Repository must provide nameAr or nameEn.")

    website = doc.get("website")
    if website and not is_safe_https_url(website):
        errors.append(f"Invalid HTTPS website URL: {website!r}")

    apps = doc.get("apps")
    if not isinstance(apps, list) or len(apps) == 0:
        errors.append("apps must be a non-empty list.")
        return errors

    seen_ids: set[str] = set()
    seen_pkgs: set[str] = set()

    for idx, app in enumerate(apps):
        prefix = f"apps[{idx}]"
        if not isinstance(app, dict):
            errors.append(f"{prefix}: entry must be an object.")
            continue

        app_id = app.get("id")
        if not isinstance(app_id, str) or not APP_ID_RE.match(app_id):
            errors.append(f"{prefix}: invalid id {app_id!r}")
        elif app_id in seen_ids:
            errors.append(f"{prefix}: duplicate id {app_id!r}")
        else:
            seen_ids.add(app_id)

        pkg = app.get("packageName")
        if not isinstance(pkg, str) or not PKG_NAME_RE.match(pkg):
            errors.append(f"{prefix}: invalid packageName {pkg!r}")
        elif pkg in seen_pkgs:
            errors.append(f"{prefix}: duplicate packageName {pkg!r}")
        else:
            seen_pkgs.add(pkg)

        if not isinstance(app.get("developer"), str) or not app["developer"].strip():
            errors.append(f"{prefix}: missing developer")

        tier = app.get("trustTier")
        if tier not in VALID_TRUST_TIERS:
            errors.append(f"{prefix}: invalid trustTier {tier!r} (allowed: {sorted(VALID_TRUST_TIERS)})")

        if require_arabic:
            for ar_field in ("nameAr", "taglineAr"):
                if not isinstance(app.get(ar_field), str) or not app[ar_field].strip():
                    errors.append(f"{prefix}: missing {ar_field}")
        else:
            if not (app.get("nameAr") or app.get("nameEn")):
                errors.append(f"{prefix}: must provide nameAr or nameEn")

        cat = app.get("category")
        if cat not in VALID_CATEGORIES:
            errors.append(f"{prefix}: invalid category {cat!r}")

        accent = app.get("accentHex")
        if accent and (not isinstance(accent, str) or not HEX_COLOR_RE.match(accent)):
            errors.append(f"{prefix}: invalid accentHex {accent!r}")

        for url_field in ("iconUrl", "repoUrl"):
            if not is_safe_https_url(app.get(url_field)):
                errors.append(f"{prefix}: {url_field} must be a valid HTTPS URL")

        for opt_url in ("bannerUrl", "websiteUrl"):
            val = app.get(opt_url)
            if val and not is_safe_https_url(val):
                errors.append(f"{prefix}: {opt_url} must be a valid HTTPS URL")

        screenshots = app.get("screenshots", [])
        if not isinstance(screenshots, list) or any(not is_safe_https_url(s) for s in screenshots):
            errors.append(f"{prefix}: screenshots must be a list of valid HTTPS URLs")

        anti = app.get("antiFeatures", [])
        if not isinstance(anti, list) or any(a not in VALID_ANTI_FEATURES for a in anti):
            errors.append(f"{prefix}: antiFeatures contains unknown value(s): {anti!r}")

        min_sdk = app.get("minSdk")
        if not isinstance(min_sdk, int) or not (21 <= min_sdk <= 36):
            errors.append(f"{prefix}: minSdk must be an integer in [21, 36]")

        rel = app.get("latestRelease")
        if not isinstance(rel, dict):
            errors.append(f"{prefix}: missing latestRelease object")
        else:
            if not isinstance(rel.get("versionName"), str) or not rel["versionName"].strip():
                errors.append(f"{prefix}.latestRelease: missing versionName")
            vc = rel.get("versionCode")
            if not isinstance(vc, int) or vc <= 0:
                errors.append(f"{prefix}.latestRelease: versionCode must be a positive int")
            if not is_safe_https_url(rel.get("apkUrl")):
                errors.append(f"{prefix}.latestRelease: apkUrl must be a valid HTTPS URL")
            size = rel.get("apkSizeBytes")
            if not isinstance(size, int) or size <= 0:
                errors.append(f"{prefix}.latestRelease: apkSizeBytes must be a positive int")
            sha = rel.get("apkSha256", "")
            if tier == "OFFICIAL_MORYJIN":
                if not isinstance(sha, str) or not SHA256_RE.match(sha):
                    errors.append(f"{prefix}.latestRelease: OFFICIAL_MORYJIN requires 64-hex lowercase apkSha256")
            elif sha and (not isinstance(sha, str) or not SHA256_RE.match(sha)):
                errors.append(f"{prefix}.latestRelease: apkSha256 must be 64-hex lowercase when present")
            cert = rel.get("signingCertSha256", "")
            if cert and (not isinstance(cert, str) or not CERT_SHA256_RE.match(cert)):
                errors.append(f"{prefix}.latestRelease: signingCertSha256 must be 32 colon-separated hex octets")

        desktop_assets = app.get("desktopAssets", [])
        if not isinstance(desktop_assets, list):
            errors.append(f"{prefix}: desktopAssets must be a list")
        else:
            for d_idx, asset in enumerate(desktop_assets):
                d_pre = f"{prefix}.desktopAssets[{d_idx}]"
                if not isinstance(asset, dict):
                    errors.append(f"{d_pre}: must be an object")
                    continue
                if asset.get("platform") not in VALID_DESKTOP_PLATFORMS:
                    errors.append(f"{d_pre}: invalid platform {asset.get('platform')!r}")
                if not is_safe_https_url(asset.get("downloadUrl")):
                    errors.append(f"{d_pre}: downloadUrl must be a valid HTTPS URL")
                if not isinstance(asset.get("sizeBytes"), int) or asset["sizeBytes"] <= 0:
                    errors.append(f"{d_pre}: sizeBytes must be positive int")
                if not isinstance(asset.get("sha256"), str) or not SHA256_RE.match(asset["sha256"]):
                    errors.append(f"{d_pre}: sha256 must be 64-hex lowercase")

    return errors


def main(argv: list[str]) -> int:
    path = Path(argv[1]) if len(argv) > 1 else Path("registry/mori-repo.json")
    try:
        doc = json.loads(path.read_text(encoding="utf-8"))
    except Exception as exc:
        print(f"ERROR: Could not parse {path}: {exc}", file=sys.stderr)
        return 1

    errors = validate_repo_document(doc, require_arabic=True)
    if errors:
        print(f"Validation FAILED for {path} ({len(errors)} error(s)):", file=sys.stderr)
        for err in errors:
            print(f"  - {err}", file=sys.stderr)
        return 1

    print(f"OK: {path} passed Mori Repo JSON v1 validation ({len(doc['apps'])} app(s)).")
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv))
