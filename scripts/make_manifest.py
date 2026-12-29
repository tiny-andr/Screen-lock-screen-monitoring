#!/usr/bin/env python3
"""Build the static update manifest (latest.json) for a release APK."""
import argparse
import hashlib
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
GRADLE = ROOT / "app" / "build.gradle.kts"
OWNER = "tiny-andr"
REPO = "Screen-lock-screen-monitoring"


def read_version():
    text = GRADLE.read_text(encoding="utf-8")
    name = re.search(r'versionName\s*=\s*"([^"]+)"', text)
    code = re.search(r"versionCode\s*=\s*(\d+)", text)
    if not name or not code:
        raise SystemExit("versionName / versionCode not found in app/build.gradle.kts")
    return name.group(1), int(code.group(1))


def sha256_of(path):
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--apk", required=True, help="release APK path")
    parser.add_argument("--output", default="latest.json", help="output manifest path")
    parser.add_argument("--notes", default="", help="release notes text")
    args = parser.parse_args()

    apk = Path(args.apk).resolve()
    if not apk.is_file():
        raise SystemExit(f"APK not found: {apk}")
    version, version_code = read_version()
    expected = f"ScreenLockMonitor-v{version}-android-universal.apk"
    if apk.name != expected:
        raise SystemExit(f"APK name must be {expected}, got {apk.name}")
    tag = f"v{version}"
    url = f"https://github.com/{OWNER}/{REPO}/releases/download/{tag}/{apk.name}"
    manifest = {
        "schema": 1,
        "version": version,
        "versionCode": version_code,
        "notes": args.notes,
        "assets": [
            {
                "platform": "android",
                "arch": "universal",
                "name": apk.name,
                "url": url,
                "size": apk.stat().st_size,
                "sha256": sha256_of(apk),
            }
        ],
    }
    out = Path(args.output)
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"wrote {out}")
    print(json.dumps(manifest, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
