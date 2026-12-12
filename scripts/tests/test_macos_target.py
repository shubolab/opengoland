"""Keep Go, Mach-O, platform metadata and installer names in agreement."""

from pathlib import Path
from types import SimpleNamespace
import sys
import unittest
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from macos_target import native_target, sdk_pin


class MacTargetTest(unittest.TestCase):
    def test_selects_the_intel_sdk_and_windows_style_x64_installer_name(self):
        with patch("macos_target.platform.system", return_value="Darwin"), \
                patch("macos_target.platform.machine", return_value="x86_64"), \
                patch("macos_target.subprocess.check_output", return_value=""):
            target = native_target()
        self.assertEqual(("macos-x64", "darwin-amd64", "amd64", "x86_64"),
                         (target.release_name, target.go_target, target.sdk_arch, target.macho_arch))
        pin = sdk_pin(target)
        self.assertEqual("idea-2026.1.4.dmg", pin[target.asset_key]["name"])
        self.assertNotIn("macOS-aarch64", pin)
        with patch("macos_target.subprocess.run", return_value=SimpleNamespace(stdout="arm64\n")):
            with self.assertRaisesRegex(ValueError, "must support x86_64"):
                target.check_binary(Path("launcher"))

    def test_apple_silicon_keeps_its_existing_asset_and_go_target(self):
        with patch("macos_target.platform.system", return_value="Darwin"), \
                patch("macos_target.platform.machine", return_value="arm64"):
            target = native_target()
        self.assertEqual(("macos-arm64", "darwin-arm64", "aarch64", "arm64"),
                         (target.release_name, target.go_target, target.sdk_arch, target.macho_arch))
        self.assertEqual("idea-2026.1.4-aarch64.dmg", sdk_pin(target)[target.asset_key]["name"])

    def test_rosetta_cannot_supply_native_intel_build_evidence(self):
        with patch("macos_target.platform.system", return_value="Darwin"), \
                patch("macos_target.platform.machine", return_value="x86_64"), \
                patch("macos_target.subprocess.check_output", return_value="1\n"):
            with self.assertRaisesRegex(ValueError, "native Apple silicon or Intel"):
                native_target()
