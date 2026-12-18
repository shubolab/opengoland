"""Check the macOS installer and argument routing without launching an IDE."""

from pathlib import Path
import subprocess
import sys
import tempfile
import unittest


@unittest.skipUnless(sys.platform == "darwin", "macOS launcher")
class MacOSCliTest(unittest.TestCase):
    def setUp(self):
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        self.home = Path(temporary.name).resolve() / "测试 Home"
        self.cwd = self.home / "项目 workspace"
        self.cwd.mkdir(parents=True)
        self.app = self.home / "Applications/open Goland.app"
        self.command = self.home / ".local/bin/opengoland"
        self.env = {"HOME": str(self.home), "OPENGOLAND_APP": str(self.app),
                    "PATH": f"{self.home}/fake-bin:/usr/bin:/bin"}
        for path, label in [(self.home / "fake-bin/open", "open"),
                            (self.app / "Contents/bin/opengoland", "bundle")]:
            path.parent.mkdir(parents=True)
            path.write_text(f"""#!/bin/sh
printf '%s\\0' {label} "$PWD" "$@"
""", encoding="utf-8")
            path.chmod(0o755)
        source = (Path(__file__).resolve().parents[1] / "install-cli.sh").read_text()
        self.assertIn("/usr/bin/open", source)
        self.installer = source.replace("/usr/bin/open", '"$HOME/fake-bin/open"')

    def install(self, check=True):
        return subprocess.run(["/bin/sh"], input=self.installer, text=True,
                              cwd=self.cwd, env=self.env, capture_output=True, check=check)

    def check_call(self, args, label, expected):
        result = subprocess.run([self.command, *args], cwd=self.cwd, env=self.env,
                                capture_output=True, check=True)
        self.assertEqual(result.stdout.decode().split("\0"),
                         [label, str(self.cwd), *expected, ""])

    def test_existing_paths_and_no_arguments_use_launch_services(self):
        self.install()
        self.install()
        (self.cwd / "中文 目录").mkdir()
        for args in [[], ["."], ["中文 目录"], [".", "中文 目录"]]:
            with self.subTest(args=args):
                self.check_call(args, "open", ["-a", str(self.app), "--", *args])

    def test_options_and_new_files_reach_the_bundled_launcher(self):
        self.install()
        (self.cwd / "源 码.go").touch()
        line = ["--line", "42", "源 码.go"]
        self.check_call(line, "bundle", line)
        self.check_call(["-w", *line], "bundle", ["--wait", *line])
        self.check_call(["新文件.go"], "bundle", ["新文件.go"])

    def test_existing_command_and_symlink_are_preserved(self):
        self.command.parent.mkdir(parents=True)
        self.command.write_bytes(b"user command")
        self.assertNotEqual(self.install(check=False).returncode, 0)
        self.assertEqual(self.command.read_bytes(), b"user command")
        self.command.unlink()
        target = self.home / "unrelated"
        self.command.symlink_to(target)
        self.assertNotEqual(self.install(check=False).returncode, 0)
        self.assertEqual(self.command.readlink(), target)
        self.assertFalse(target.exists())


if __name__ == "__main__":
    unittest.main()
