import importlib.util
import unittest
from pathlib import Path

MODULE_PATH = Path(__file__).with_name("versioning.py")
SPEC = importlib.util.spec_from_file_location("monolith_versioning", MODULE_PATH)
VERSIONING = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(VERSIONING)


class ReleaseVersioningTests(unittest.TestCase):
    def test_first_release_advances_current_2_8_to_2_9(self):
        self.assertEqual("2.9", VERSIONING.next_version([]))

    def test_minor_version_uses_numeric_order_for_2_10(self):
        releases = [
            {"tag_name": "v2.9", "draft": False, "prerelease": False, "published_at": "2026-12-01T00:00:00Z"},
            {"tag_name": "v2.10", "draft": False, "prerelease": False, "published_at": "2026-12-02T00:00:00Z"},
        ]
        self.assertEqual("2.11", VERSIONING.next_version(releases))

    def test_legacy_and_draft_releases_do_not_advance_version(self):
        releases = [
            {"tag_name": "v1.0.2715", "draft": False, "prerelease": False, "published_at": "2026-12-01T00:00:00Z"},
            {"tag_name": "v2.9", "draft": True, "prerelease": False, "published_at": None},
            {"tag_name": "v2.10", "draft": False, "prerelease": True, "published_at": "2026-12-02T00:00:00Z"},
        ]
        self.assertEqual("2.9", VERSIONING.next_version(releases))

    def test_version_names_are_validated(self):
        with self.assertRaises(ValueError):
            VERSIONING.parse_version("2.10.1")

    def test_invalid_version_code_is_rejected_by_cli_contract(self):
        with self.assertRaises(ValueError):
            VERSIONING.parse_version("2.x")


if __name__ == "__main__":
    unittest.main()
