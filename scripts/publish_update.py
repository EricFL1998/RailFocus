"""Validate a GitHub release and publish its APK before the official update manifest."""

import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess


def build_manifest(release, apk, badging):
    version = release["tag_name"]
    if release["draft"] or release["prerelease"] or not re.fullmatch(r"[0-9]+(?:\.[0-9]+)+", version):
        raise ValueError("Expected a stable numeric release tag")
    if apk.name != f"RailFocus-{version}.apk":
        raise ValueError("APK name does not match the release")
    package = re.search(r"^package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'", badging, re.M)
    if (not package or package[1] != "com.railfocus.focus" or package[3] != version
            or int(package[2]) <= 0 or "application-debuggable" in badging):
        raise ValueError("APK package, version or build type does not match the release")

    asset = next(item for item in release["assets"] if item["name"] == apk.name)
    size = apk.stat().st_size
    with apk.open("rb") as stream:
        digest = hashlib.file_digest(stream, "sha256").hexdigest()
    if size == 0 or size != asset["size"] or (asset.get("digest") and asset["digest"] != f"sha256:{digest}"):
        raise ValueError("APK does not match the GitHub asset")
    return {
        "version": version,
        "versionCode": int(package[2]),
        "releaseNotes": release.get("body") or "",
        "releaseUrl": "https://railfocus.cn",
        "downloadUrl": f"https://dl.railfocus.cn/{apk.name}",
        "fileSize": size,
        "sha256": digest,
        "forceUpdate": False,
    }


def publish(client, bucket, apk, manifest):
    with apk.open("rb") as stream:
        client.put_object(
            Bucket=bucket, Key=apk.name, Body=stream, EnableMD5=True,
            ContentType="application/vnd.android.package-archive",
            CacheControl="public, max-age=31536000, immutable",
        )
    # Only point clients at the new APK after the upload has succeeded.
    client.put_object(
        Bucket=bucket, Key="latest.json", Body=manifest, EnableMD5=True,
        ContentType="application/json; charset=utf-8",
        CacheControl="public, max-age=60, must-revalidate",
    )


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("release", type=Path, help="JSON from the GitHub releases/latest API")
    parser.add_argument("apk", type=Path)
    parser.add_argument("--upload", action="store_true", help="Publish to COS after validation")
    args = parser.parse_args()
    release = json.loads(args.release.read_text(encoding="utf-8"))
    subprocess.run(["apksigner", "verify", str(args.apk)], check=True)
    badging = subprocess.check_output(["aapt", "dump", "badging", str(args.apk)], encoding="utf-8")
    metadata = build_manifest(release, args.apk, badging)
    manifest = json.dumps(metadata, ensure_ascii=False, indent=2).encode("utf-8")
    args.apk.with_name("latest.json").write_bytes(manifest)
    if args.upload:
        from qcloud_cos import CosConfig, CosS3Client

        config = CosConfig(
            Region=os.environ["COS_REGION"], SecretId=os.environ["COS_SECRET_ID"],
            SecretKey=os.environ["COS_SECRET_KEY"], Scheme="https",
        )
        publish(CosS3Client(config), os.environ["COS_BUCKET"], args.apk, manifest)


if __name__ == "__main__":
    main()
