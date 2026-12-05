# 彦星 / Hikoboshi

A Japanese immersion launcher for Android 10 and newer, designed around the Galaxy A16. The launcher, saved words, notes, story, and bundled dictionary work offline. Weather uses fixed Atlanta and Tokyo locations; playback control and AnkiDroid integration are optional.

## Current standalone: 0.2.24

The supported standalone package is `dev.kotoba.launcher.next` (version code 26). Update with the signed standalone APK over 0.2.23 without clearing data or uninstalling. Debug and locally signed builds do not replace the signed app. Back up locally before switching packages or signing keys. This repository does not contain the release key or private APK downloads.

Swipe between Words, Home, and Apps. Pull down from the middle of Home to search. Home's **読む** opens *The Seven O’Clock Mailbox*; **文章を読む** in Words opens the copy-and-paste Reader. In Words you can also look up Japanese offline, review starred words, and export vocabulary.

- [Current in-app release notes](app/src/main/assets/whats-new.txt)
- [Third-party notices and dictionary provenance](THIRD_PARTY_NOTICES.md)
- [Historical project notes](docs/legacy-project-notes.md)

## Build and verify

Use JDK 17 or 21, Python 3.9 or newer, Android SDK Platform 35, and Build Tools 35.0.0. Both build paths reconstruct the byte-identical offline SQLite asset from the gzip parts in `dictionary/`; no dictionary download is needed. Run:

```sh
./test-core.sh
KOTOBA_APPLICATION_ID=dev.kotoba.launcher.next ./gradlew :app:assembleDebug :app:lintDebug
```

For independent release verification, run `tests/verify-standalone-update.sh previous.apk candidate.apk` with `ANDROID_HOME` set. It checks package identity, signing certificate, version-code order, alignment, and bundled English patch notes. Sign production APKs only in the release environment with the existing signing identity. Before shipping, test in-place upgrades and saved data, Reader, drawer and Home gestures, and media controls in Android. Battery and 90 Hz frame pacing need physical A16 measurements.

## License

Hikoboshi’s original code and assets are under the [MIT License](LICENSE). The bundled JMdict data, DotGothic16 font, and Gradle wrapper keep their own licenses; see [Third-party notices](THIRD_PARTY_NOTICES.md).
