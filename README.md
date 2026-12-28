<p align="center">
  <img src="docs/artwork/hikoboshi-icon.png" width="80" alt="Hikoboshi’s pixel-art train icon">
</p>

<h1 align="center">彦星 / Hikoboshi</h1>

<p align="center">A Japanese-first Android launcher that feels like a little handheld console.</p>

<p align="center">
  <strong><a href="https://github.com/calebzonaga/hikoboshi/releases/latest">Download the signed APK</a></strong> ·
  <a href="#install-or-update">Installation</a> · Android 10 or newer
</p>

## Three screens, one swipe

**Words on the left. Home in the middle. Apps on the right.**

<p align="center">
  <picture>
    <source media="(prefers-reduced-motion: reduce)" srcset="docs/screenshots/portrait-demo.png">
    <img src="docs/demos/portrait-page-swipe.gif" width="340" alt="Portrait demo: Hikoboshi slides from Home to Apps, back through Home, and over to Words">
  </picture>
</p>

Start at Home with your favorite apps, a word of the day, and a pixel train. Swipe left to browse apps by kana or right to open Words. Pull down from the middle of Home to search. [Skip the motion: portrait still](docs/screenshots/portrait-demo.png).

## Turn it sideways

<p align="center">
  <picture>
    <source media="(prefers-reduced-motion: reduce)" srcset="docs/screenshots/landscape-demo.png">
    <img src="docs/demos/landscape-tour.gif" width="640" alt="Landscape demo: Hikoboshi’s wide Home layout and side-by-side panels as the launcher switches screens">
  </picture>
</p>

Landscape gives the clock and scenery their own space beside shortcuts and controls. The kana index stays reachable, and the media dock stays below the workspace. [Skip the motion: landscape still](docs/screenshots/landscape-demo.png).

<p align="center">
  <picture>
    <source media="(prefers-reduced-motion: reduce)" srcset="docs/demos/trains/daylight-still.png">
    <img src="docs/demos/trains/daylight-rail.gif" width="440" alt="Original pixel train scenery by day">
  </picture>
</p>

## Make it yours

- **Learn a little Japanese every day.** Hold supported Japanese labels to Examine them. Pick furigana, English guides, or fewer hints as you get comfortable.
- **Read and look up words offline.** Tap **読む** to open the local EPUB shelf or read Kenji Miyazawa’s *The Acorns and the Wildcat*. In the Reader, tap a word for its meaning. Save useful words, review them later, or export to AnkiDroid.
- **Build a Home you want to come back to.** Arrange favorites, watch the scenery change with the time, and choose a train at **彦星駅**. Try the 16-bit font, CRT scanlines, or true-black OLED mode.

Memo posts, saved words, and imported books are stored locally. Optional weather uses the Home city you choose and Tokyo, not GPS. Playback controls and direct AnkiDroid export are optional. If you use Renshuu, you can also [preview vocabulary to mark as known](docs/renshuu-import.md).

<details>
<summary><strong>More to see: animated media dock</strong></summary>

<p align="center">
  <img src="docs/demos/media-dock.gif" width="540" alt="Hikoboshi’s media dock showing a playing track and an animated progress rail">
</p>

</details>

<details>
<summary><strong>Still screenshots</strong></summary>

The two walkthroughs above were recorded in Hikoboshi 0.2.48. The gallery below includes earlier builds and themes.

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

</details>

## Install or update

1. Open the [latest release](https://github.com/calebzonaga/hikoboshi/releases/latest). Under **Assets**, download `Hikoboshi-*-standalone.apk`, not the source ZIP.
2. Open the APK on your Android device. If asked, allow **Install unknown apps** for the browser or file manager opening it. You can turn that permission off again afterward.
3. To use Hikoboshi as your launcher, choose it under Android **Settings → Apps → Default apps → Home app**. The menu name can vary by phone. You can switch back anytime.

**Signing reset (0.2.98):** Hikoboshi 0.2.97 and earlier use an older signing identity. To install 0.2.98 or a later release, uninstall the old app once; this deletes its local app data. If you want to keep supported settings or words, export an in-app backup first, and retain original EPUB and music files for reimport.

**Already on 0.2.98 or later?** Check for an official update in Hikoboshi’s **Settings → Data**, or install the new signed APK over the old one. Downloads and installs ask first. Don’t uninstall or clear data if you want to keep your settings and saved words. A debug build or a build signed with a different key can’t replace the official APK; use the in-app backup for supported settings and saved words before changing variants. Keep your original EPUBs so you can re-import them if you change variants or uninstall; they are not included in the backup.

<p align="center">
  <picture>
    <source media="(prefers-reduced-motion: reduce)" srcset="docs/demos/trains/night-still.png">
    <img src="docs/demos/trains/night-rail.gif" width="410" alt="Original pixel train scenery at night">
  </picture>
</p>

## Build from source

Use JDK 17 or 21, Python 3.9+, Android SDK Platform 35, and Build Tools 35.0.0.

```sh
./test-core.sh
KOTOBA_APPLICATION_ID=dev.kotoba.launcher.next ./build-apk.sh
```

This is the [Android CI](.github/workflows/android-ci.yml) build path and produces a debug-signed APK, not an official update. The build reconstructs the bundled SQLite dictionary from the checked-in parts; there’s no separate dictionary download. See [GitHub release and signing instructions](docs/github-releases.md) for official builds and APK verification, and [in-app patch notes](app/src/main/assets/whats-new.txt) for the current change list.

## License and credits

Hikoboshi’s original code and assets are released under the [MIT License](LICENSE). JMdict, DotGothic16, and the Gradle wrapper retain their own licenses. See [third-party notices](THIRD_PARTY_NOTICES.md) for attribution and dictionary provenance.
