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
LEGACY_CERTIFICATE = "7586f198afc85144eadfa121d24da8ac31b5cf2d01aca6ec5db872391f4532cd"
CERTIFICATE = "f4a4213ae4ae6eed2f444f70066d390b66a33a4c014fcdb9c0e7a1773e08def2"
FIRST_NEW_SIGNER = (0, 2, 98)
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


def tag_version(tag: str) -> tuple[int, ...]:
    if not TAG.fullmatch(tag):
        raise ValueError("Invalid release tag")
    return tuple(map(int, tag[1:].split(".")))


def certificate_for(tag: str) -> str:
    return CERTIFICATE if tag_version(tag) >= FIRST_NEW_SIGNER else LEGACY_CERTIFICATE


def install_guidance(tag: str) -> str:
    version = tag_version(tag)
    if version == FIRST_NEW_SIGNER:
        return ("This release starts a new signing identity. If Hikoboshi 0.2.97 or earlier "
                "is installed, uninstall it first (this deletes its local app data), then install "
                "this APK. Future releases signed with the new identity support in-place updates. ")
    if version > FIRST_NEW_SIGNER:
        return ("Install over an earlier standalone release signed with the new identity "
                "(0.2.98 or later). Older installations require the one-time reinstall described "
                "in v0.2.98. ")
    return "Install over the previous official standalone build without uninstalling. "


def verify(apk: Path, tag: str, request: dict) -> str:
    tools = Path(os.environ["ANDROID_HOME"]) / "build-tools" / "35.0.0"
    run(str(tools / "zipalign"), "-c", "4", str(apk))
    signature = run(str(tools / "apksigner"), "verify", "--verbose", "--print-certs", str(apk))
    signers = re.findall(r"(?m)^Signer #\d+ certificate SHA-256 digest: ([a-fA-F0-9]+)$", signature)
    if [digest.lower() for digest in signers] != [certificate_for(tag)]:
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
    history_from_git = subprocess.check_output(
        ["git", "show", f"{commit}:app/src/main/assets/whats-new-history.txt"])
    with ZipFile(apk) as archive:
        for filename, expected in (("whats-new.txt", notes_from_git),
                                   ("whats-new-history.txt", history_from_git)):
            name = f"assets/{filename}"
            if archive.namelist().count(name) != 1 or archive.read(name) != expected:
                raise ValueError(f"APK {filename} does not match its source commit")
    notes = notes_from_git.decode("utf-8").splitlines()
    if len(notes) < 2 or notes[0] != tag[1:] or not any(line.strip() for line in notes[1:]):
        raise ValueError("Missing release notes")
    return "\n".join(notes[1:])


def verify_draft(tag: str, apk: Path, checksums: Path) -> None:
    # The published-by-tag endpoint need not return drafts. Use the authenticated
    # release list and fail closed if the exact draft cannot be identified.
    matches = []
    for page in range(1, 101):
        entries = json.loads(run("gh", "api",
            f"repos/{REPOSITORY}/releases?per_page=100&page={page}"))
        if not isinstance(entries, list):
            raise ValueError("Unexpected release listing")
        matches.extend(item for item in entries if item.get("tag_name") == tag)
        if len(entries) < 100:
            break
    else:
        raise ValueError("Release listing exceeded verification limit")
    if len(matches) != 1:
        raise ValueError("Expected exactly one release with the target tag")
    draft = matches[0]
    if draft.get("draft") is not True or draft.get("prerelease") is not False:
        raise ValueError("Expected the exact unpublished Stable release")
    assets = draft.get("assets")
    expected = {apk.name: apk, checksums.name: checksums}
    if not isinstance(assets, list) or len(assets) != len(expected):
        raise ValueError("Unexpected uploaded release assets")
    seen_names, seen_ids = set(), set()
    for item in assets:
        name, asset_id = item.get("name"), item.get("id")
        if (name not in expected or name in seen_names or type(asset_id) is not int
                or asset_id <= 0 or asset_id in seen_ids or item.get("state") != "uploaded"):
            raise ValueError("Unexpected uploaded release asset identity")
        seen_names.add(name)
        seen_ids.add(asset_id)
        local = expected[name].read_bytes()
        if type(item.get("size")) is not int or item["size"] != len(local):
            raise ValueError("Unexpected uploaded release asset size")
        remote = subprocess.check_output(
            ["gh", "api", f"repos/{REPOSITORY}/releases/assets/{asset_id}",
             "-H", "Accept: application/octet-stream"])
        if remote != local:
            raise ValueError("Uploaded release asset bytes differ")
    if seen_names != set(expected):
        raise ValueError("Missing uploaded release assets")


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
            f"{install_guidance(tag)}"
            "The standalone APK requires Android 10 or newer.\n",
            encoding="utf-8",
        )
        result = run("gh", "release", "create", tag, str(apk), str(checksums), "--repo", REPOSITORY,
                     "--target", commit, "--title", f"Hikoboshi {tag[1:]}", "--notes-file",
                     str(release_notes), "--draft")
        print(result)
        verify_draft(tag, apk, checksums)
        print("Verified exact bytes of both uploaded release assets")
        print(run("gh", "release", "edit", tag, "--repo", REPOSITORY, "--draft=false"))


if __name__ == "__main__":
    main()
