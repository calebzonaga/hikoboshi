# Shipping an official standalone APK

Android CI builds a debug-signed APK on main and pull requests. It has
read-only repository access and cannot sign or publish an official release.

The **Publish signed Android APK** workflow publishes an already-signed APK
only. It has no signing key, password, or signing secret. Sign and test on the
trusted build machine, with the existing Hikoboshi signing identity; then have
a maintainer stage the APK in this repository's Git blob API and add a
versioned release request to main. The APK bytes are not checked into main.
You can also dispatch the workflow manually for a request already on main.

1. Test the signed APK installed over the previous official version without
   uninstalling, and run `tests/verify-standalone-update.sh` against the exact
   old and new APKs.
2. Split the signed APK into ordered parts of at most 8,000,000 bytes.
   Upload each part as a Base64-encoded [Git blob](https://docs.github.com/en/rest/git/blobs#create-a-blob)
   to this repository. Keep the returned blob IDs in order. Do not upload
   the signing key, signing configuration, or a private user backup.
3. On main, add exactly one `.github/release-requests/vX.Y.Z.json` containing
   `commit` (the tested source commit), `apk_sha256`, `apk_size` (bytes),
   `version_code` (Android integer), and `chunks` (the ordered blob IDs).
4. The release job rebuilds the exact APK from its parts and verifies the
   checksum, standalone package ID, release certificate, version and
   English patch notes. It publishes only for this repository and only from
   main. It will not replace an existing tag with a different commit or
   overwrite a release.
5. Verify the tag target, APK, SHA256SUMS and download in Releases. If GitHub
   leaves a draft after an interrupted upload, inspect it before continuing;
   the workflow will not automatically replace it. Do not regenerate a
   published APK under the same version.

For public releases also review third-party attribution and update the
JMdict snapshot as described in [Third-party notices](../THIRD_PARTY_NOTICES.md).

## Android in-app updates

**Stable** is the default update track. It reads GitHub's latest stable
release and does not offer prereleases. In builds with channel selection,
choose **Beta** in Settings → Data → App updates to opt in to previews.
Switching back to Stable does not uninstall or downgrade a preview you
already installed; it waits for a stable release newer than that build.

Official standalone builds check their selected track at most once per day
after a usable result, while Hikoboshi is in the foreground.
Temporary network failures back off; checking can be disabled in Settings →
Data → App updates. Manual check/download/install is always user initiated. No scheduled background work or silent installs are used.
The release must be public for anonymous app checks to work. Never embed a
GitHub access token in the APK. Keep the exact standalone asset name and
SHA256SUMS, and retain the official package ID and release signing key.
The updater uses the release digest or checksum, the pinned signing
certificate, and a strictly newer APK version before invoking Android’s
installer, which still requires user confirmation.


### Publishing a preview

Mark the GitHub release as a public **prerelease**, not Latest, and use
the tag `vX.Y.Z-beta.N`. Keep the APK's Android `versionName` numeric
(`X.Y.Z`), the filename `Hikoboshi-X.Y.Z-standalone.apk`, and include
`SHA256SUMS` just as for a stable release. Sign with the established release
certificate and assign a higher `versionCode` than any official build a
tester may already have installed. Once a tester has installed a numeric
version, release their next updater-delivered preview with a newer numeric
base; a new beta suffix alone does not make the app offer it again. Do not
upload a debug-signed APK or overwrite a preview's existing asset.

Check that the published preview is visible from Releases but absent from
GitHub's stable latest-release response. Test switching tracks before and
after downloading a preview, and confirm Stable never offers that APK.
