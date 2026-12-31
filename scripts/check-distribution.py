"""Check publication inputs and inspect the release package without extracting it."""
import argparse
from pathlib import Path
import subprocess
import zipfile

MUSIC = {".mp3", ".flac", ".ogg", ".opus", ".m4a", ".aac", ".wav", ".aiff", ".m4b", ".wma"}
KEYS = {".jks", ".keystore", ".p12", ".pfx", ".pem", ".key"}


def excluded(name):
    path = Path(name)
    return (path.suffix.lower() in MUSIC | KEYS or path.name == "local.properties"
            or path.name.startswith(".env") or ".aws" in path.parts)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("apk", type=Path)
    parser.add_argument("--tracked-files", action="store_true")
    args = parser.parse_args()
    if args.tracked_files:
        files = subprocess.check_output(["git", "ls-files", "-z"]).decode().split("\0")
        if any(excluded(name) for name in files):
            raise SystemExit("Tracked files include a music, key or private configuration file.")
    with zipfile.ZipFile(args.apk) as apk:
        if any(excluded(name) for name in apk.namelist()):
            raise SystemExit("The APK includes a music, key or private configuration file.")
        for name in ["assets/notices/Apache-2.0.txt", "assets/notices/Glide.txt"]:
            if not apk.read(name).strip():
                raise SystemExit(f"Empty notice in APK: {name}")
    print(f"{args.apk.name}: {args.apk.stat().st_size:,} bytes")


if __name__ == "__main__":
    main()
