#!/usr/bin/env python3
"""Exercise patch validation against a clean pinned checkout without changing it."""
import hashlib
import json
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import unittest

source = Path(sys.argv.pop(1)).resolve()
script = Path(__file__).with_name("patch-mochi.py")
repository = script.parents[2]


class MochiPatchTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory(prefix="khatkit-mochi-test-")
        self.addCleanup(self.temp.cleanup)
        self.checkout = Path(self.temp.name)
        shutil.copytree(source / "mochi-compose/src", self.checkout / "mochi-compose/src")
        for tree in ("commonMain/kotlin", "main/java"):
            demo = f"example/src/{tree}/ui/feice/mochi/demo"
            for folder in ("about", "common", "onboarding"):
                directory = source / demo / folder
                if directory.exists():
                    shutil.copytree(directory, self.checkout / demo / folder)
        self.basic = self.checkout / "mochi-compose/src/commonMain/kotlin/ui/feice/mochi/basic"

    def snapshot(self):
        return {
            path.relative_to(self.checkout).as_posix(): hashlib.sha256(path.read_bytes()).hexdigest()
            for path in self.checkout.rglob("*") if path.is_file()
        }

    def run_patch(self, *options):
        return subprocess.run(
            [sys.executable, str(script), str(self.checkout), *options],
            capture_output=True, text=True, check=False,
        )

    def test_check_validates_registry_and_never_changes_source(self):
        before = self.snapshot()
        result = self.run_patch("--check", "--json")
        self.assertEqual(0, result.returncode, result.stderr)
        report = json.loads(result.stdout)
        self.assertEqual("check", report["mode"])
        self.assertTrue(report["components"])
        for name, group in report["components"].items():
            with self.subTest(component=name):
                for field in ("purpose", "callers", "verification", "remove_when", "anchors"):
                    self.assertTrue(group[field])
                for anchor in group["anchors"]:
                    self.assertTrue((self.checkout / anchor["file"]).is_file())
                for caller in group["callers"]:
                    if caller.startswith("app/"):
                        file = repository / "app/src/main/java/heizige/kk/khatkit" / caller
                    elif caller.startswith("khatkit-ui/"):
                        file = repository / "khatkit-ui/src/main/java/heizige/kk/khatkit" / caller.removeprefix("khatkit-ui/")
                    else:
                        self.fail(f"unknown caller path: {caller}")
                    self.assertTrue(file.exists(), f"missing caller: {caller}")
        self.assertEqual(before, self.snapshot())

    def test_missing_last_anchor_leaves_all_earlier_files_unchanged(self):
        # The last component must fail after all preceding components have been staged.
        file = self.basic / "../shape/MochiContinuity.kt"
        text = file.read_text(encoding="utf-8")
        anchor = "public fun MochiRoundedRectangle(radius: Dp): ContinuousRoundedRectangle"
        self.assertEqual(1, text.count(anchor))
        file.write_text(text.replace(anchor, "// upstream API changed"), encoding="utf-8")
        before = self.snapshot()
        result = self.run_patch()
        self.assertNotEqual(0, result.returncode)
        self.assertIn("expected 1, found 0", result.stderr)
        self.assertEqual(before, self.snapshot())

    def test_duplicate_anchor_leaves_source_unchanged(self):
        file = self.basic / "MochiSelectFrame.kt"
        text = file.read_text(encoding="utf-8")
        anchor = "import androidx.compose.ui.semantics.Role\n"
        self.assertEqual(1, text.count(anchor))
        file.write_text(text.replace(anchor, anchor * 2), encoding="utf-8")
        before = self.snapshot()
        result = self.run_patch()
        self.assertNotEqual(0, result.returncode)
        self.assertIn("expected 1, found 2", result.stderr)
        self.assertEqual(before, self.snapshot())

    def test_missing_welcome_artwork_anchor_leaves_checkout_unchanged(self):
        file = self.checkout / "example/src/commonMain/kotlin/ui/feice/mochi/demo/onboarding/HelloInk.kt"
        text = file.read_text(encoding="utf-8")
        file.write_text(text.replace("fun HandwrittenHello(", "fun OtherHello("), encoding="utf-8")
        before = self.snapshot()
        result = self.run_patch()
        self.assertNotEqual(0, result.returncode)
        self.assertIn("anchor mismatch in onboarding/HelloInk", result.stderr)
        self.assertEqual(before, self.snapshot())

    def test_apply_succeeds_and_reapply_fails_without_partial_changes(self):
        before = self.snapshot()
        result = self.run_patch("--json")
        self.assertEqual(0, result.returncode, result.stderr)
        report = json.loads(result.stdout)
        after = self.snapshot()
        changed = {path for path in before.keys() | after.keys() if before.get(path) != after.get(path)}
        registered = {
            anchor.get("output", anchor["file"])
            for group in report["components"].values() for anchor in group["anchors"]
        }
        self.assertEqual(registered, changed)
        repeated = self.run_patch()
        self.assertNotEqual(0, repeated.returncode)
        self.assertEqual(after, self.snapshot())


if __name__ == "__main__":
    unittest.main()
