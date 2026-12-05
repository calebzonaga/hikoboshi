# 彦星 / Hikoboshi

Hikoboshi is a Japanese-immersion home screen for Android. Open your apps as usual, then look up a word, read a short chapter, or review vocabulary without leaving the launcher.

**[Download the signed APK](https://github.com/calebzonaga/hikoboshi/releases/latest)** · Android 10 or newer

## See it in motion

**Media dock** · The glowing progress wave and animated mini visualizer with an original demo track playing.

<img src="docs/demos/media-dock.gif" alt="Hikoboshi media dock playing Midnight Rail, with a moving progress wave, animated visualizer, and pixel-art album cover" width="600">

**Pixel train** · A looping landscape beside the word of the day.

<img src="docs/demos/pixel-train.gif" alt="The pixel-art train travels through changing scenery next to the word of the day" width="600">

*Recorded in Hikoboshi 0.2.24 on an Android 10 emulator. GIFs are silent.*

## Install or update

1. Open the [latest release](https://github.com/calebzonaga/hikoboshi/releases/latest) and download `Hikoboshi-*-standalone.apk` under **Assets**, not the source code ZIP.
2. Open the APK on your Android device. If Android asks, allow **Install unknown apps** for the browser or file manager opening it. You can turn that permission off again after installation.
3. To use it as your launcher, choose **Hikoboshi** in Android’s **Settings → Apps → Default apps → Home app**. The menu name may vary by phone. You can switch back anytime.

**Updating?** Install the new official APK over the old one. Don’t uninstall or clear data if you want to keep settings and saved words. A debug build or a build signed with a different key cannot replace the official APK. Use the in-app backup before changing variants.

## Your three screens

- **Words · ことば:** Look words up offline, paste Japanese into the Reader, review starred words, and export vocabulary. Long-press supported Japanese labels to see their reading or meaning.
- **Home · ホーム:** Launch your favorites, see the daily word and train scene, or tap **読む** to continue *The Seven O’Clock Mailbox*. Pull down from the middle of Home to search.
- **Apps · アプリ:** Find apps with the kana index. You can place the index on either side for one-handed use.

Swipe sideways to move between the three. The launcher, dictionary, saved words, notes, and story work offline. Weather is optional and uses fixed Atlanta and Tokyo locations rather than GPS. Media controls and direct AnkiDroid export are optional.

## Screenshots

<img src="docs/screenshots/home.png" alt="Hikoboshi Home with a Japanese date, digital clock, word of the day, pixel-art train, and shortcuts" width="245"> <img src="docs/screenshots/words.png" alt="Hikoboshi Words with dictionary, Reader, review and export buttons, a kana index, and an example saved word" width="245">

*Home and Words, captured on an Android 10 emulator.*

## Build from source

Use JDK 17 or 21, Python 3.9+, Android SDK Platform 35, and Build Tools 35.0.0.

```sh
./test-core.sh
KOTOBA_APPLICATION_ID=dev.kotoba.launcher.next ./build-apk.sh
```

This is the [Android CI](.github/workflows/android-ci.yml) build path and produces a debug-signed APK, not an official update. The build reconstructs the bundled SQLite dictionary from the checked-in parts; there’s no separate dictionary download. See [GitHub release and signing instructions](docs/github-releases.md) for official builds and APK verification, and [in-app patch notes](app/src/main/assets/whats-new.txt) for the current change list.

## License and credits

Hikoboshi’s original code and assets are released under the [MIT License](LICENSE). JMdict, DotGothic16, and the Gradle wrapper retain their own licenses. See [third-party notices](THIRD_PARTY_NOTICES.md) for attribution and dictionary provenance.
