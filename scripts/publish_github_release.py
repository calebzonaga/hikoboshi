#!/usr/bin/env python3
"""Turn an approved, already-signed APK into an official GitHub release.

This workflow does not build or sign APKs, and never handles a signing key.
Only a separately verified APK submitted from the trusted release machine can
pass the pinned certificate and checksum gates.
"""
from __future__ import annotations

import base64
from hashlib import sha1, sha256
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile
from zipfile import ZipFile

REPOSITORY = "calebzonaga/hikoboshi"
PACKAGE = "dev.kotoba.launcher.next"
CERTIFICATE = "7586f198afc85144eadfa121d24da8ac31b5cf2d01aca6ec5db872391f4532cd"
REQUESTS = Path(".github/release-requests")
TAG = re.compile(r"v(?:0|[1-9]\d*)\.(?:0|[1-9]\d*)\.(?:0|[1-9]\d*)", re.ASCII)
SHA1 = re.compile(r"[0-9a-f]{40}")
SHA256 = re.compile(r"[0-9a-f]{64}")
MAX_CHUNK = 8_000_000
MAX_SIZE = 120_000_000


def run(*args: str) -> str:
    return subprocess.check_output(args, text=True).strip()


def request_tag(event: dict, event_name: str) -> str:
    if event_name == "workflow_dispatch":
        tag = event["inputs"]["tag"]
    elif event_name == "push":
        before, after = event["before"], event["after"]
        if any(not SHA1.fullmatch(value) or value == "0" * 40 for value in (before, after)):
            raise ValueError("Push must update the existing main branch")
        files = run("git", "diff", "--name-only", "--diff-filter=AM", before, after,
                    "--", str(REQUESTS)).splitlines()
        candidates = [Path(path).stem for path in files if Path(path).parent == REQUESTS
                      and Path(path).suffix == ".json" and TAG.fullmatch(Path(path).stem)]
        if len(candidates) != 1:
            raise ValueError("Push exactly one new or updated release request")
        tag = candidates[0]
    else:
        raise ValueError("Unexpected trigger")
    if not isinstance(tag, str) or not TAG.fullmatch(tag):
        raise ValueError("Invalid release tag")
    return tag


def manifest(tag: str) -> dict:
    data = json.loads((REQUESTS / f"{tag}.json").read_text(encoding="utf-8"))
    if set(data) != {"commit", "apk_sha256", "apk_size", "version_code", "chunks"}:
        raise ValueError("Unexpected release request fields")
    if not SHA1.fullmatch(data["commit"]) or not SHA256.fullmatch(data["apk_sha256"]):
        raise ValueError("Invalid hashes")
    if type(data["apk_size"]) is not int or not 1 <= data["apk_size"] <= MAX_SIZE:
        raise ValueError("Invalid APK size")
    if type(data["version_code"]) is not int or data["version_code"] <= 0:
        raise ValueError("Invalid Android version code")
    chunks = data["chunks"]
    if not isinstance(chunks, list) or not 1 <= len(chunks) <= 24 or not all(
        isinstance(oid, str) and SHA1.fullmatch(oid) for oid in chunks
    ):
        raise ValueError("Invalid chunk list")
    return data


def restore(apk: Path, request: dict) -> None:
    digest = sha256()
    total = 0
    with apk.open("wb") as output:
        for oid in request["chunks"]:
            response = json.loads(run("gh", "api", f"repos/{REPOSITORY}/git/blobs/{oid}"))
            if response["encoding"] != "base64" or response["sha"] != oid:
                raise ValueError("Unexpected blob response")
            data = base64.b64decode("".join(response["content"].split()), validate=True)
            if len(data) != response["size"] or not 1 <= len(data) <= MAX_CHUNK:
                raise ValueError("Invalid blob size")
            if sha1(f"blob {len(data)}\0".encode("ascii") + data).hexdigest() != oid:
                raise ValueError("Blob digest mismatch")
            total += len(data)
            if total > request["apk_size"]:
                raise ValueError("APK exceeded declared size")
            digest.update(data)
            output.write(data)
    if total != request["apk_size"] or digest.hexdigest() != request["apk_sha256"]:
        raise ValueError("APK checksum or size mismatch")


def verify(apk: Path, tag: str, request: dict) -> str:
    tools = Path(os.environ["ANDROID_HOME"]) / "build-tools" / "35.0.0"
    run(str(tools / "zipalign"), "-c", "4", str(apk))
    signature = run(str(tools / "apksigner"), "verify", "--verbose", "--print-certs", str(apk))
    signers = re.findall(r"(?m)^Signer #\d+ certificate SHA-256 digest: ([a-fA-F0-9]+)$", signature)
    if [digest.lower() for digest in signers] != [CERTIFICATE]:
        raise ValueError("APK is not signed by the official Hikoboshi release key")
    badging = run(str(tools / "aapt2"), "dump", "badging", str(apk))
    identity = (f"name='{PACKAGE}' versionCode='{request['version_code']}' "
                f"versionName='{tag[1:]}'")
    if not any(line.startswith(f"package: {identity}") for line in badging.splitlines()):
        raise ValueError("Unexpected APK package or version")
    commit = request["commit"]
    build = run("git", "show", f"{commit}:app/build.gradle")
    version = re.search(r"(?m)^\s*versionName\s+\"([^\"]+)\"\s*$", build)
    code = re.search(r"(?m)^\s*versionCode\s+(\d+)\s*$", build)
    if not version or version[1] != tag[1:] or not code or int(code[1]) != request["version_code"]:
        raise ValueError("APK version does not match the release's source commit")
    notes_from_git = subprocess.check_output(["git", "show", f"{commit}:app/src/main/assets/whats-new.txt"])
    with ZipFile(apk) as archive:
        if archive.read("assets/whats-new.txt") != notes_from_git:
            raise ValueError("APK release notes do not match its source commit")
    notes = notes_from_git.decode("utf-8").splitlines()
    if len(notes) < 2 or notes[0] != tag[1:] or not any(line.strip() for line in notes[1:]):
        raise ValueError("Missing release notes")
    return "\n".join(notes[1:])


def main() -> None:
    if os.environ["GITHUB_REPOSITORY"] != REPOSITORY or os.environ["GITHUB_REF"] != "refs/heads/main":
        raise ValueError("Release jobs are restricted to the official main branch")
    event = json.loads(Path(os.environ["GITHUB_EVENT_PATH"]).read_text(encoding="utf-8"))
    tag = request_tag(event, os.environ["GITHUB_EVENT_NAME"])
    request = manifest(tag)
    commit = request["commit"]
    subprocess.run(["git", "merge-base", "--is-ancestor", commit, "HEAD"], check=True)
    tag_ref = f"refs/tags/{tag}"
    existing_tag = subprocess.run(["git", "rev-parse", "--verify", "--quiet", f"{tag_ref}^{{commit}}"],
                                  text=True, capture_output=True)
    if existing_tag.returncode == 0 and existing_tag.stdout.strip() != commit:
        raise ValueError("Tag already points to a different commit; refusing to replace it")
    if subprocess.run(["gh", "release", "view", tag, "--repo", REPOSITORY],
                      stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL).returncode == 0:
        raise ValueError("Release already exists; refusing to replace it")
    with tempfile.TemporaryDirectory() as path:
        folder = Path(path)
        apk = folder / f"Hikoboshi-{tag[1:]}-standalone.apk"
        restore(apk, request)
        notes = verify(apk, tag, request)
        checksums = folder / "SHA256SUMS"
        checksums.write_text(f"{request['apk_sha256']}  {apk.name}\n", encoding="ascii")
        release_notes = folder / "release-notes.md"
        release_notes.write_text(
            f"{notes}\n\nDownload **{apk.name}** under Assets. "
            "Install over the previous official standalone build without uninstalling. "
            "The standalone APK requires Android 10 or newer.\n",
            encoding="utf-8",
        )
        result = run("gh", "release", "create", tag, str(apk), str(checksums), "--repo", REPOSITORY,
                     "--target", commit, "--title", f"Hikoboshi {tag[1:]}", "--notes-file",
                     str(release_notes), "--draft")
        print(result)
        assets = json.loads(run("gh", "release", "view", tag, "--repo", REPOSITORY, "--json", "assets"))
        files = {entry["name"]: entry for entry in assets["assets"]}
        if files[apk.name]["size"] != apk.stat().st_size or files[checksums.name]["size"] != checksums.stat().st_size:
            raise ValueError("Unexpected uploaded release assets")
        print("Verified both uploaded release assets")
        print(run("gh", "release", "edit", tag, "--repo", REPOSITORY, "--draft=false"))


if __name__ == "__main__":
    main()
