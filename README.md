# 彦星 / Hikoboshi

Hikoboshi is a Japanese-immersion home screen for Android. Open your apps as usual, then look up a word, read a short chapter, or review vocabulary without leaving the launcher.

**[Download the signed APK](https://github.com/calebzonaga/hikoboshi/releases/latest)** · Android 10 or newer

<p align="center">
  <img src="docs/demos/pixel-train.gif" width="540" alt="Hikoboshi’s pixel-art train beside the word of the day">
</p>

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

<p align="center">
  <img src="docs/demos/media-dock.gif" width="540" alt="Hikoboshi’s animated media dock playing Midnight Rail">
</p>

## Screenshots

<table>
  <tbody>
  <tr>
    <td align="center"><a href="docs/screenshots/home.png"><img src="docs/screenshots/home.png" width="178" alt="Hikoboshi home screen with date, word of the day, and train"></a><br><sub>Home</sub></td>
    <td align="center"><a href="docs/screenshots/app-drawer.png"><img src="docs/screenshots/app-drawer.png" width="178" alt="Hikoboshi’s kana-indexed app drawer in Light mode"></a><br><sub>App drawer</sub></td>
    <td align="center"><a href="docs/screenshots/words.png"><img src="docs/screenshots/words.png" width="178" alt="Hikoboshi saved words and study tools"></a><br><sub>Words</sub></td>
  </tr>
  <tr>
    <td align="center"><a href="docs/screenshots/story.png"><img src="docs/screenshots/story.png" width="178" alt="The Seven O’Clock Mailbox open in the Hikoboshi story reader"></a><br><sub>Story reader</sub></td>
    <td align="center"><a href="docs/screenshots/home-oled.png"><img src="docs/screenshots/home-oled.png" width="178" alt="Hikoboshi home screen with OLED black mode turned on"></a><br><sub>Home · OLED black</sub></td>
    <td align="center"><a href="docs/screenshots/drawer-oled.png"><img src="docs/screenshots/drawer-oled.png" width="178" alt="Hikoboshi’s kana-indexed app drawer in OLED black mode"></a><br><sub>App drawer · OLED black</sub></td>
  </tr>
  </tbody>
</table>

<sub>Captured on an Android 10 emulator. Select a screenshot to open it full size.</sub>

## On the tracks · 車窓

<table>
  <thead>
    <tr><th align="center">東京 · Tokyo</th><th align="center">アトランタ · Atlanta</th></tr>
  </thead>
  <tbody>
  <tr>
    <td align="center"><img src="docs/demos/trains/tokyo-day.gif" width="290" alt="Tokyo train scenery: daylight"><br><sub>Daylight</sub></td>
    <td align="center"><img src="docs/demos/trains/atlanta-day.gif" width="290" alt="Atlanta train scenery: daylight"><br><sub>Daylight</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/demos/trains/tokyo-night.gif" width="290" alt="Tokyo train scenery: clear night"><br><sub>Clear night</sub></td>
    <td align="center"><img src="docs/demos/trains/atlanta-night.gif" width="290" alt="Atlanta train scenery: clear night"><br><sub>Clear night</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/demos/trains/tokyo-clouds.gif" width="290" alt="Tokyo train scenery: cloudy day"><br><sub>Cloudy day</sub></td>
    <td align="center"><img src="docs/demos/trains/atlanta-clouds.gif" width="290" alt="Atlanta train scenery: cloudy day"><br><sub>Cloudy day</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/demos/trains/tokyo-snow.gif" width="290" alt="Tokyo train scenery: snowy day"><br><sub>Snowy day</sub></td>
    <td align="center"><img src="docs/demos/trains/atlanta-rain.gif" width="290" alt="Atlanta train scenery: rainy day"><br><sub>Rainy day</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/demos/trains/tokyo-night-fog.gif" width="290" alt="Tokyo train scenery: foggy night"><br><sub>Foggy night</sub></td>
    <td align="center"><img src="docs/demos/trains/atlanta-night-storm.gif" width="290" alt="Atlanta train scenery: stormy night"><br><sub>Stormy night</sub></td>
  </tr>
  </tbody>
</table>

<sub>Daylight, night, and weather scenes rendered from Hikoboshi’s existing train animation.</sub>

## Build from source

Use JDK 17 or 21, Python 3.9+, Android SDK Platform 35, and Build Tools 35.0.0.

```sh
./test-core.sh
KOTOBA_APPLICATION_ID=dev.kotoba.launcher.next ./build-apk.sh
```

This is the [Android CI](.github/workflows/android-ci.yml) build path and produces a debug-signed APK, not an official update. The build reconstructs the bundled SQLite dictionary from the checked-in parts; there’s no separate dictionary download. See [GitHub release and signing instructions](docs/github-releases.md) for official builds and APK verification, and [in-app patch notes](app/src/main/assets/whats-new.txt) for the current change list.

## License and credits

Hikoboshi’s original code and assets are released under the [MIT License](LICENSE). JMdict, DotGothic16, and the Gradle wrapper retain their own licenses. See [third-party notices](THIRD_PARTY_NOTICES.md) for attribution and dictionary provenance.
