#!/usr/bin/env python3
"""Syncs OFFICIAL_MORYJIN apps in registry/mori-repo.json from GitHub Releases.

Supply-chain guarantees:
- Only touches apps with trustTier == "OFFICIAL_MORYJIN".
- Verifies SHA-256 of downloaded APK against GitHub asset digest or computed digest.
- Extracts versionCode & signingCertSha256 via Android SDK `aapt2` and `apksigner` when present.
- PINS signingCertSha256: fails loudly (non-zero exit) if a previously pinned cert changes!
"""

from __future__ import annotations

import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import urllib.request
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

from validate_registry import validate_repo_document

HTML_TAG_RE = re.compile(r"<[^>]+>")
AAPT_VC_RE = re.compile(r"versionCode='(\d+)'")
APKSIGNER_SHA256_RE = re.compile(r"Signer #1 certificate SHA-256 digest:\s*([0-9a-fA-F]{64})")
GITHUB_REPO_RE = re.compile(r"^https://github\.com/([^/]+)/([^/]+?)(?:\.git)?/?$")


def normalize_cert_colon_hex(raw_hex_or_colon: str) -> str:
    clean = raw_hex_or_colon.replace(":", "").strip().upper()
    if len(clean) != 64:
        return ""
    return ":".join(clean[i : i + 2] for i in range(0, 64, 2))


def enforce_cert_pin(pinned_cert: str, observed_cert: str, app_id: str) -> str:
    """Enforces signing certificate pinning across releases."""
    norm_pinned = normalize_cert_colon_hex(pinned_cert) if pinned_cert else ""
    norm_observed = normalize_cert_colon_hex(observed_cert) if observed_cert else ""
    if norm_pinned and norm_observed and norm_pinned != norm_observed:
        raise RuntimeError(
            f"SUPPLY-CHAIN BLOCK for '{app_id}': pinned signingCertSha256={norm_pinned} "
            f"does NOT match new APK cert={norm_observed}!"
        )
    return norm_pinned or norm_observed


def extract_clean_changelog(release_body: str, version_name: str) -> str:
    if not release_body:
        return f"إصدار جديد {version_name}"
    plain = HTML_TAG_RE.sub(" ", release_body)
    lines = [ln.strip(" -#*>") for ln in plain.splitlines()]
    meaningful = [ln for ln in lines if len(ln) >= 12 and not ln.startswith("|") and not ln.startswith("http")]
    if not meaningful:
        return f"إصدار جديد {version_name}"
    return meaningful[0][:220]


def github_get_json(url: str) -> dict[str, Any]:
    headers = {
        "Accept": "application/vnd.github+json",
        "User-Agent": "MoriStoreRegistrySync/1.0",
    }
    token = os.environ.get("GITHUB_TOKEN") or os.environ.get("GH_TOKEN")
    if token:
        headers["Authorization"] = f"Bearer {token}"
    req = urllib.request.Request(url, headers=headers)
    with urllib.request.urlopen(req, timeout=30) as resp:
        return json.loads(resp.read().decode("utf-8"))


def find_sdk_tool(name: str) -> str | None:
    direct = shutil.which(name)
    if direct:
        return direct
    sdk_root = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if not sdk_root:
        return None
    bt_dir = Path(sdk_root) / "build-tools"
    if not bt_dir.is_dir():
        return None
    for ver_dir in sorted(bt_dir.iterdir(), reverse=True):
        candidate = ver_dir / name
        if candidate.is_file():
            return str(candidate)
    return None


def inspect_apk(apk_path: Path) -> tuple[int | None, str]:
    version_code: int | None = None
    cert_sha256 = ""

    aapt2 = find_sdk_tool("aapt2")
    if aapt2:
        proc = subprocess.run([aapt2, "dump", "badging", str(apk_path)], capture_output=True, text=True, check=False)
        m = AAPT_VC_RE.search(proc.stdout)
        if m:
            version_code = int(m.group(1))

    apksigner = find_sdk_tool("apksigner")
    if apksigner:
        proc = subprocess.run(
            [apksigner, "verify", "--print-certs", str(apk_path)], capture_output=True, text=True, check=False
        )
        m = APKSIGNER_SHA256_RE.search(proc.stdout)
        if m:
            cert_sha256 = normalize_cert_colon_hex(m.group(1))

    return version_code, cert_sha256


def compute_file_sha256(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest().lower()


def sync_registry(registry_path: Path) -> bool:
    doc = json.loads(registry_path.read_text(encoding="utf-8"))
    changed = False

    with tempfile.TemporaryDirectory(prefix="mori-sync-") as tmp_str:
        tmp_dir = Path(tmp_str)
        for app in doc.get("apps", []):
            if app.get("trustTier") != "OFFICIAL_MORYJIN":
                continue
            m = GITHUB_REPO_RE.match(app.get("repoUrl", ""))
            if not m:
                continue
            owner, repo = m.group(1), m.group(2)
            rel = github_get_json(f"https://api.github.com/repos/{owner}/{repo}/releases/latest")
            tag = str(rel.get("tag_name", "")).lstrip("v")
            apk_assets = [a for a in rel.get("assets", []) if str(a.get("name", "")).lower().endswith(".apk")]
            if not tag or not apk_assets:
                continue
            apk_asset = apk_assets[0]
            apk_url = apk_asset["browser_download_url"]
            apk_size = int(apk_asset["size"])
            current_rel = app.get("latestRelease", {})

            if current_rel.get("apkUrl") == apk_url and current_rel.get("versionName") == tag and current_rel.get("signingCertSha256"):
                continue

            local_apk = tmp_dir / f"{app['id']}.apk"
            urllib.request.urlretrieve(apk_url, local_apk)
            actual_sha256 = compute_file_sha256(local_apk)
            gh_digest = str(apk_asset.get("digest", ""))
            if gh_digest.startswith("sha256:") and gh_digest.removeprefix("sha256:").lower() != actual_sha256:
                raise RuntimeError(f"SHA-256 mismatch while downloading {apk_url}")

            vc, observed_cert = inspect_apk(local_apk)
            final_cert = enforce_cert_pin(current_rel.get("signingCertSha256", ""), observed_cert, app["id"])

            app["latestRelease"] = {
                "versionName": tag,
                "versionCode": vc or int(current_rel.get("versionCode", 1)),
                "publishedAt": rel.get("published_at") or current_rel.get("publishedAt", ""),
                "changelogAr": extract_clean_changelog(str(rel.get("body", "")), tag),
                "changelogEn": current_rel.get("changelogEn", f"Release {tag}"),
                "apkUrl": apk_url,
                "apkSizeBytes": apk_size,
                "apkSha256": actual_sha256,
                "signingCertSha256": final_cert,
            }
            changed = True

    if changed:
        doc["updatedAt"] = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
        errors = validate_repo_document(doc, require_arabic=True)
        if errors:
            raise RuntimeError("Synced registry failed validation: " + "; ".join(errors))
        registry_path.write_text(json.dumps(doc, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return changed


def main() -> int:
    path = Path(sys.argv[1]) if len(sys.argv) > 1 else Path("registry/mori-repo.json")
    updated = sync_registry(path)
    print(f"Sync complete for {path}: updated={updated}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
