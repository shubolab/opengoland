"""Native macOS architecture and authenticated platform bundle selection."""

import argparse
from dataclasses import dataclass
import hashlib
import json
from pathlib import Path
import platform
import subprocess
import sys
import tempfile

from platform_layout import cache_lock


ROOT = Path(__file__).resolve().parent.parent
PLATFORM_LOCK = ROOT / "product/platform.lock.json"


@dataclass(frozen=True)
class MacTarget:
    release_name: str
    go_arch: str
    sdk_arch: str
    macho_arch: str

    @property
    def go_target(self):
        return "darwin-" + self.go_arch

    @property
    def asset_key(self):
        return "macOS-aarch64" if self.go_arch == "arm64" else "macOS-x86_64"

    def check_binary(self, binary: Path) -> list[str]:
        result = subprocess.run(["/usr/bin/lipo", "-archs", str(binary)], check=True,
                                capture_output=True, text=True, timeout=30)
        architectures = result.stdout.split()
        if self.macho_arch not in architectures:
            raise ValueError(f"{binary} must support {self.macho_arch}; found {architectures}")
        return architectures

    def check_platform(self, app: Path, version: str) -> dict:
        metadata = app / "Contents/Resources/product-info.json"
        info = json.loads(metadata.read_text(encoding="utf-8"))
        launches = [item for item in info["launch"] if item["os"] == "macOS"]
        if info["version"] != version or len(launches) != 1 or launches[0]["arch"] != self.sdk_arch:
            raise ValueError(f"Expected the pinned macOS {version} SDK for {self.sdk_arch}")
        for key in ("launcherPath", "javaExecutablePath"):
            binary = (metadata.parent / launches[0][key]).resolve()
            if not binary.is_relative_to(app.resolve()):
                raise ValueError(f"SDK binary resolves outside the bundle: {key}")
            self.check_binary(binary)
        return info


def native_target() -> MacTarget:
    machine = platform.machine().lower()
    if platform.system() == "Darwin":
        if machine in {"arm64", "aarch64"}:
            return MacTarget("macos-arm64", "arm64", "aarch64", "arm64")
        if machine in {"x86_64", "amd64"}:
            translated = subprocess.check_output(["/usr/sbin/sysctl", "-in", "sysctl.proc_translated"],
                                                 text=True).strip()
            if translated != "1":
                return MacTarget("macos-x64", "amd64", "amd64", "x86_64")
    raise ValueError("Build and check the installer from a native Apple silicon or Intel macOS shell")


def sdk_pin(target: MacTarget) -> dict:
    # Keep the marker architecture-specific so adding another pinned platform
    # does not invalidate an existing SDK for this architecture.
    lock = json.loads(PLATFORM_LOCK.read_text(encoding="utf-8"))
    return {key: value for key, value in lock.items() if not key.startswith("macOS-") or key == target.asset_key}


def platform_app(pin: dict) -> Path:
    return ROOT / ".tools/platform" / f"idea-{pin['version']}" / "IntelliJ IDEA.app"


def bootstrap(target: MacTarget) -> dict:
    pin = sdk_pin(target)
    app = platform_app(pin)
    platform_root = app.parent
    platform_root.parent.mkdir(parents=True, exist_ok=True)
    marker = platform_root / ".openidea-platform.json"
    with cache_lock(platform_root.parent / (platform_root.name + ".bootstrap.lock")):
        if platform_root.exists():
            if not marker.is_file() or json.loads(marker.read_text(encoding="utf-8")) != pin:
                raise ValueError(f"Existing SDK directory does not match its architecture pin: {platform_root}")
            return target.check_platform(app, pin["version"])

        asset = pin[target.asset_key]
        downloads = ROOT / ".tools/downloads"
        downloads.mkdir(parents=True, exist_ok=True)
        archive = downloads / asset["name"]
        if not archive.is_file() or archive.stat().st_size != asset["size"]:
            subprocess.run(["curl", "--fail", "--location", "--retry", "3", "--connect-timeout", "15",
                            "--max-time", "1800", "--continue-at", "-", "--output", str(archive), asset["url"]], check=True)
        if archive.stat().st_size != asset["size"]:
            raise ValueError("Platform download has an unexpected size")
        hasher = hashlib.sha256()
        with archive.open("rb") as stream:
            while block := stream.read(1024 * 1024):
                hasher.update(block)
        digest = hasher.hexdigest()
        if digest != asset["sha256"]:
            raise ValueError(f"Platform SHA-256 mismatch: {digest}")
        print(f"Verified official open-source platform: {digest}", flush=True)

        mount = Path(tempfile.mkdtemp(prefix="platform-mount-", dir=platform_root.parent))
        try:
            subprocess.run(["hdiutil", "attach", str(archive), "-readonly", "-nobrowse", "-noautoopen",
                            "-mountpoint", str(mount), "-quiet"], check=True)
            try:
                applications = [path for path in mount.glob("*.app") if path.is_dir()]
                if len(applications) != 1:
                    raise ValueError("Verified installer must contain one application bundle")
                with tempfile.TemporaryDirectory(prefix=platform_root.name + "-", dir=platform_root.parent) as temp:
                    staging = Path(temp) / platform_root.name
                    staging.mkdir()
                    staged_app = staging / app.name
                    subprocess.run(["ditto", str(applications[0]), str(staged_app)], check=True)
                    info = target.check_platform(staged_app, pin["version"])
                    (staging / marker.name).write_text(json.dumps(pin, indent=2) + "\n", encoding="utf-8")
                    staging.replace(platform_root)
            finally:
                subprocess.run(["hdiutil", "detach", str(mount), "-quiet"], check=True)
        finally:
            if mount.is_dir() and not mount.is_mount():
                mount.rmdir()
        return info


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    choices = parser.add_mutually_exclusive_group(required=True)
    choices.add_argument("--bootstrap", action="store_true")
    choices.add_argument("--go-target", action="store_true")
    args = parser.parse_args()
    try:
        target = native_target()
        print(json.dumps(bootstrap(target), indent=2) if args.bootstrap else target.go_target)
    except (OSError, ValueError, subprocess.SubprocessError) as error:
        print(str(error), file=sys.stderr)
        sys.exit(1)
