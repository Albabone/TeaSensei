"""Generate update.json from the actual signed Android APK, not guessed metadata."""
import argparse
import hashlib
import json
import re
import subprocess
from pathlib import Path

REPOSITORY = "Albabone/TeaSensei"


def manifest(badging: str, apk: Path, tag: str) -> dict:
    match = re.search(r"^package: name='([^']+)' versionCode='([0-9]+)' versionName='([^']+)'", badging, re.M)
    sdk = re.search(r"^sdkVersion:'([0-9]+)'", badging, re.M)
    if not match or not sdk:
        raise ValueError("APK metadata missing")
    package, code, version = match.groups()
    if package != "com.teasensei.app" or int(code) <= 0 or int(sdk[1]) < 29:
        raise ValueError("Unexpected APK package or compatibility")
    if not re.fullmatch(r"[0-9]+\.[0-9]+\.[0-9]+", version) or tag != "v" + version:
        raise ValueError("Release tag must match the stable APK version")
    if apk.name != "TeaSensei-" + version + ".apk":
        raise ValueError("Unexpected release asset name")
    with apk.open("rb") as source:
        digest = hashlib.file_digest(source, "sha256").hexdigest()
    return {
        "packageName": package, "versionCode": int(code), "versionName": version,
        "minSdk": int(sdk[1]),
        "apkUrl": f"https://github.com/{REPOSITORY}/releases/download/{tag}/{apk.name}",
        "sha256": digest,
    }


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--aapt", required=True)
    parser.add_argument("--apk", required=True, type=Path)
    parser.add_argument("--tag", required=True)
    parser.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()
    badging = subprocess.check_output([args.aapt, "dump", "badging", str(args.apk)], text=True)
    args.output.write_text(json.dumps(manifest(badging, args.apk, args.tag), indent=2) + "\n", encoding="utf-8")
