import json
import unittest
from pathlib import Path

from permission_check import PermissionCheck

ROOT = Path(__file__).resolve().parents[2] / "permissions"
FIXTURE = json.loads((ROOT / "src/test/resources/decisions.json").read_text())


class Decisions(unittest.TestCase):
    def setUp(self):
        self.check = PermissionCheck(FIXTURE["catalog"])

    def test_scopes(self):
        for row in FIXTURE["decisions"]:
            scope = row["scope"]
            for key in [*"abcdexyz", "retired", "bulk", "future"]:
                with self.subTest(scope=scope, key=key):
                    self.assertEqual(self.check.has(FIXTURE, "shop", key, scope), key in row["allow"])
            self.assertFalse(self.check.has(FIXTURE, "other", "a", scope))

    def test_versions(self):
        for case in FIXTURE["versions"]:
            with self.subTest(version=case["v"]):
                claims = {"perm": {"shop": {"v": case["v"], "*": "AQ"}}}
                self.assertEqual(self.check.has(claims, "shop", "a", "*"), case["allowed"])

    def test_absent_or_invalid_data(self):
        for claims in [None, {}, {"perm": []}, {"perm": {"shop": False}}]:
            self.assertFalse(self.check.has(claims, "shop", "a", "*"))
        for mask in [None, False, [], "!", "A", "AQ=", "AQ===", "A" * 8193]:
            claims = {"perm": {"shop": {"v": 2, "*": mask}}}
            self.assertFalse(self.check.has(claims, "shop", "a", "*"))

    def test_packaged_catalog(self):
        check = PermissionCheck(json.loads((ROOT / "src/test/resources/permissions.json").read_text()))
        claims = {"perm": {"sales": {"v": 2, "*": "AQ", "store:palma": "Bg"}}}
        self.assertTrue(check.has(claims, "sales", "orders.cancel", "store:palma"))
        self.assertFalse(check.has(claims, "sales", "orders.legacy", "store:palma"))
        self.assertTrue(check.has(claims, "sales", "orders.view", "store:madrid"))
        self.assertFalse(check.has(claims, "sales", "orders.cancel", "store:madrid"))
