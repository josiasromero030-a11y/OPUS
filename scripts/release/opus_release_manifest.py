#!/usr/bin/env python3
"""Validate signed OPUS release APKs and write the public update metadata."""

import argparse
import hashlib
import json
import re
import subprocess
from pathlib import Path

VERSION = re.compile(r"(?:0|[1-9]\d*)\.(?:0|[1-9]\d*)\.(?:0|[1-9]\d*)(?:-beta\.[1-9]\d*)?")
ABIS = {
    "arm64": {"arm64-v8a"},
    "universal": {"arm64-v8a", "armeabi-v7a", "x86", "x86_64"},
}


def inspect_apk(path, arch, version, code, fingerprint, tools):
    badging = subprocess.check_output([tools / "aapt", "dump", "badging", path], text=True)
    identity = re.search(r"^package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'", badging, re.M)
    sdk = re.search(r"^sdkVersion:'(\d+)'", badging, re.M)
    native = re.search(r"^native-code: (.+)$", badging, re.M)
    if not identity or identity.groups() != ("app.opus.music", str(code), version):
        raise ValueError(f"Unexpected package or version in {path.name}")
    if not sdk or int(sdk[1]) < 24 or "application-debuggable" in badging:
        raise ValueError(f"Unexpected SDK or debuggable APK in {path.name}")
    abis = set(re.findall(r"'([^']+)'", native[1])) if native else set()
    if abis != ABIS[arch]:
        raise ValueError(f"Unexpected ABIs in {path.name}: {sorted(abis)}")

    signature = subprocess.check_output(
        [tools / "apksigner", "verify", "--print-certs", path], text=True
    )
    digests = re.findall(
        r"^(?:Signer #\d+|V\d+(?:\.\d+)? Signer(?: #\d+)?):? certificate SHA-256 digest: ([a-fA-F0-9]+)$",
        signature, re.M,
    )
    if {digest.lower() for digest in digests} != {fingerprint} or "cn=android debug" in signature.lower():
        raise ValueError(f"Unexpected signing certificate in {path.name}")
    if not 0 < path.stat().st_size <= 250 * 1024 * 1024:
        raise ValueError(f"Unexpected file size in {path.name}")
    with path.open("rb") as apk:
        digest = hashlib.file_digest(apk, "sha256").hexdigest()
    return dict(name=path.name, applicationId=identity[1], distribution="foss", abis=sorted(abis),
                minSdk=int(sdk[1]), size=path.stat().st_size, sha256=digest,
                certificateSha256=fingerprint)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--version", required=True)
    parser.add_argument("--code", type=int, required=True)
    parser.add_argument("--commit", required=True)
    parser.add_argument("--fingerprint", required=True)
    parser.add_argument("--tools", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    fingerprint = args.fingerprint.replace(":", "").lower()
    if (not VERSION.fullmatch(args.version) or not 1 <= args.code <= 2_100_000_000
            or not re.fullmatch(r"[0-9a-f]{40}", args.commit)
            or not re.fullmatch(r"[0-9a-f]{64}", fingerprint)):
        parser.error("Invalid official OPUS version, version code, commit or certificate fingerprint")

    files = [(args.output / f"OPUS-{args.version}-{arch}-foss.apk", arch) for arch in ABIS]
    apks = [inspect_apk(path, arch, args.version, args.code, fingerprint, args.tools)
            for path, arch in files]
    manifest = dict(schema=1, tag=f"opus-v{args.version}", version=args.version, versionCode=args.code,
                    channel="beta" if "-beta." in args.version else "stable", commit=args.commit,
                    apks=apks)
    manifest_file = args.output / "opus-update.json"
    manifest_file.write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
    checksums = [f"{apk['sha256']}  {apk['name']}" for apk in apks]
    checksums.append(f"{hashlib.sha256(manifest_file.read_bytes()).hexdigest()}  {manifest_file.name}")
    (args.output / "SHA256SUMS").write_text("\n".join(checksums) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
