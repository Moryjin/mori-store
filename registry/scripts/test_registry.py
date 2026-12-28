import copy
import json
import unittest
from pathlib import Path

from sync_official_releases import enforce_cert_pin, extract_clean_changelog, normalize_cert_colon_hex
from validate_registry import is_safe_https_url, validate_repo_document

REGISTRY_PATH = Path(__file__).resolve().parents[1] / "mori-repo.json"


class RegistryValidatorTests(unittest.TestCase):
    def setUp(self) -> None:
        self.doc = json.loads(REGISTRY_PATH.read_text(encoding="utf-8"))

    def test_official_registry_passes_strict_validation(self) -> None:
        errors = validate_repo_document(self.doc, require_arabic=True)
        self.assertEqual([], errors)
        self.assertGreaterEqual(len(self.doc["apps"]), 3)

    def test_rejects_http_userinfo_and_non_443_ports(self) -> None:
        self.assertTrue(is_safe_https_url("https://moryjin.github.io/mori-store/registry/mori-repo.json"))
        self.assertTrue(is_safe_https_url("https://example.com:443/repo.json"))
        self.assertFalse(is_safe_https_url("http://example.com/repo.json"))
        self.assertFalse(is_safe_https_url("https://user@example.com/repo.json"))
        self.assertFalse(is_safe_https_url("https://example.com:8443/repo.json"))

    def test_rejects_unknown_trust_tier_and_anti_feature(self) -> None:
        bad = copy.deepcopy(self.doc)
        bad["apps"][0]["trustTier"] = "UNVERIFIED_RANDOM"
        bad["apps"][0]["antiFeatures"] = ["UNKNOWN_FLAG"]
        errors = validate_repo_document(bad, require_arabic=True)
        self.assertTrue(any("trustTier" in e for e in errors))
        self.assertTrue(any("antiFeatures" in e for e in errors))

    def test_external_english_only_repo_passes_when_arabic_optional(self) -> None:
        ext = copy.deepcopy(self.doc)
        ext.pop("nameAr", None)
        ext["apps"][0].pop("nameAr", None)
        ext["apps"][0].pop("taglineAr", None)
        ext["apps"][0]["trustTier"] = "COMMUNITY_VERIFIED"
        errors = validate_repo_document(ext, require_arabic=False)
        self.assertEqual([], errors)

    def test_cert_pinning_blocks_key_rotation_tampering(self) -> None:
        cert_a = "09:98:54:CA:88:D1:4E:4B:BD:14:5C:3C:C6:17:33:24:C7:CF:A4:31:CD:89:6A:DD:CA:04:18:85:08:ED:C8:2F"
        cert_b = "AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99:AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99"
        self.assertEqual(cert_a, enforce_cert_pin(cert_a, cert_a.lower(), "sakinah"))
        self.assertEqual(cert_a, enforce_cert_pin("", cert_a.replace(":", ""), "vaelith"))
        with self.assertRaises(RuntimeError):
            enforce_cert_pin(cert_a, cert_b, "sakinah")
        self.assertEqual(cert_a, normalize_cert_colon_hex(cert_a.replace(":", "").lower()))

    def test_changelog_extractor_strips_html(self) -> None:
        raw = "<div dir='rtl'><h2>عنوان</h2><p>تحديث أمني جديد مع خطوط Amiri.</p></div>"
        self.assertIn("تحديث أمني جديد", extract_clean_changelog(raw, "4.1.0"))


if __name__ == "__main__":
    unittest.main()
