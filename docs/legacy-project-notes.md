# Historical project notes (through 0.2.21; not current install instructions)
A native, single-APK Japanese immersion Home app for Android 10 or newer, designed for the Galaxy A16. No account, root, device location, or background polling when Kotoba is not visible. Home weather uses an internet connection; the dictionary remains offline. This is a sideloadable personal build, not a Play Store release.

## Standalone update
Install **Hikoboshi-0.2.21-standalone.apk** directly over **Hikoboshi** 0.2.20 or an earlier standalone build, without uninstalling. The updated app is listed as **Hikoboshi**, with **彦星** on Home and in Settings. The package remains `dev.kotoba.launcher.next`, the signing identity is unchanged, and the version code is 23. The older regular package is separate. Backups and the existing **Kotoba** Anki deck retain their existing identities.

Home fits without scrolling and places Wi-Fi and battery beside a center notch when there is room. The clock panel groups the date, season, and weather; **編集**, the city switch, and **設定** sit in the lower row. Hold **ご挨拶** for the Japanese reading and English meaning. Pull down from the middle of Home for Search. In Apps, tap or slide along the hiragana index to jump to a group; important built-in apps have their own ★ section. The console-inspired UI keeps its bowed tiles, segmented clock, original sounds, and optional CRT texture.

In 0.2.5, long-press help and translations use an in-launcher dialogue instead of opening a separate dialog window. Settings groups controls into dedicated topics, and the drawer index can be moved between the left and right edges. The side defaults to left and is included in backups.

In 0.2.6, the date, clock and season stay together at the top while **編集**, **現地 / 東京** and **設定** are in a separate row just above the playback dock. Hold built-in Japanese headings and helper text for English, even when the text is not a button. Tapping the playback title or artwork opens the playing or paused app, or the last app observed via Android’s optional media access. An empty dock with no known player does not open Settings.

On portrait Home, the date card is slightly taller and the date text is larger. Tight and landscape layouts keep their previous fit. The next update adds **設定 → 外観 → OLEDブラック**. It replaces the background texture and filled surfaces with opaque pure black, without removing text, accent borders, or artwork. Choosing this mode does not change the accent palette; the standard dark, light, and system appearances remain available. In menus, hold an option to see its reading and English meaning without selecting it. Close the help to return to the menu with your edits and selections intact. Swipe left or right through the middle of the screen to move between Saved Words (left), Home (center), and Apps (right). The date panel shows 朝, 昼, or 夜 beside the season according to the displayed local or Tokyo clock. Tap or hold the marker for its reading and meaning.

The Wi-Fi badge beside the notch uses a blue label and a stepped signal meter. A disconnected badge stays visible in gray with 未接続. When Wi-Fi is connected but Android does not report strength, the blue badge shows the connection without guessing.

The playback dock has a tiny three-bar indicator beside the title. It uses lively motion while playing and a gentle pulse when paused, honors reduced motion, and does not read or capture audio.

Optional **設定 → 外観 → CRTフィルター** adds static scanlines and a light vignette across the launcher, including its built-in dialogs. It defaults to on in 0.2.8 unless explicitly disabled, and preserves pure-black pixels in OLED mode.

In 0.2.8, Home’s list can show four shortcuts per page, with fewer rows on shorter screens. Under **設定 → 外観 → 文字の書体**, choose **標準** or **8ビット**. Hold more interface labels for help, including in the Home editor. Text fields retain Android selection. The Home editor shows each shortcut’s custom icon and app color. Hold the drag handle to reorder; the arrow buttons remain available. Add Apps uses the same kana index as the drawer, with dedicated add and remove buttons.

The Favorites recess now fills the space under its heading, with inset tiles and room around empty slots. The Memo tile fits 記 to its icon area; memo text has a little more space between lines.

## Install, try, and switch back
1. Download the standalone update linked with this release on the Samsung. If downloaded on another device, transfer it to the Samsung first. Open it from Downloads or My Files. Android may ask you to allow installs from the app that opened the APK; you can turn that permission off again after installation.
2. Open **Hikoboshi** from your existing app drawer. Try the controls before switching your default. Swipe downward on Home to open search. Home fits above the fixed playback dock and does not scroll. The system status bar is hidden in Kotoba; Android navigation remains available. Without any setup, the dictionary, notes, and app library work offline.
3. To make it your default launcher, use **設定 → 権限と連携 → ホームアプリ** in Kotoba. To go back on the Galaxy, use Android **Settings → Apps → Choose default apps → Home app → One UI Home**. Do not uninstall One UI Home. Restore the default before uninstalling Kotoba if possible.

## Migrating from the older regular package
- **If you installed the released 0.2.1 APK:** Use the standard 0.2.2 APK. The official build uses the same package and signing key, so Android can update it in place and retain its app data. A separately rebuilt APK needs the same signing certificate as what you installed.
- **If Android reports a package conflict (including the released 0.2.0):** Do not uninstall the old app or clear its data. Install the current standalone APK instead. The old **ことば** and its data remain intact; open the new **ことば 新版** from One UI Home before making it your default. If the old app opens, export a JSON backup through **設定 → データ → バックアップを保存**. Import it in the new app through **設定 → データ → バックアップを復元**. If the old app does not open and you have no existing backup, the new app cannot automatically read the old app’s private data.

The JSON includes Kotoba settings, pinned shortcuts and order, words, and notes, but no Android permissions or default Home choice. Set **ことば 新版** as Home separately in **権限と連携** only after trying it. You can switch back to the old version or One UI Home without losing data.

## Use it
- **Home:** tap the local/Tokyo key to switch clocks. Tap the greeting to cycle. Hold the greeting for its reading and English meaning. Tap Word of the Day to draw another word from a shuffled rotation. Hold it to open the definition, save it, or mark its reading known. The starting word changes with the date.
- **Quick Search:** from the middle of Home, pull down. Exact Japanese or English app names sort first; known hiragana and katakana readings also find apps. Tap a setting result, such as CRT, Typeface, or Haptics, to reveal its control without changing it. The keyboard's Go key opens a single exact app-name match or hides the keyboard if there isn't one. To close Search, swipe up from its heading or use Android Back.
- **Language:** choose kana, furigana, or kanji under **言語設定**. **読める** suppresses the reading for that spelling/reading pair in furigana mode; the same dialog can turn it back on. **やさしいあいさつ** limits ordinary greeting complexity. Set a katakana name in **名前** to personalize some greetings. Readings of external app labels are curated only for known names; arbitrary external text is not rewritten.
- **Edit Home:** tap **編集** above the playback dock. Add or remove apps, move pins up/down, or tap an existing pin to edit its name, reading, or icon. A brief Undo restores a removed shortcut without undoing later changes. Unavailable shortcuts are listed here, not on Home, and keep their position until you remove them. Home uses arrows to page through excess pins rather than scrolling.
- **App drawer:** Kotoba prefers the app's own Japanese title. If none is supplied, it creates a Japanese label on-device using known translations and katakana readings. Hold an app to see its English label, or its original title if the app provides no English label. Settings lets you move the hiragana index to the edge you hold the phone with. Drawer icons keep a leading kanji for native Japanese titles and use the first katakana character for kana or transliterated titles. A custom Home icon does not override the drawer. Use **編集** to correct the reading of an unfamiliar name. A generated reading is an approximation, not a verified brand pronunciation.
- **Sound:** under **設定 → 音と操作**, enable **操作音** and tap **試聴** to preview. A tap plays its action cue or the ordinary button cue, not both. Keep Android media volume above zero. Hikoboshi's volume is separate from that system control.
- **Permissions:** **設定 → 権限と連携** shows your default Home app, optional playback notification access, and optional AnkiDroid access. Nothing is granted automatically.
- **Reading and Study:** Home **読む** opens the built-in story. Its footer can open compatible installed reading apps. **学ぶ** opens compatible study apps or falls back to Words.
- **Dictionary:** search in Japanese, kana, or English. Hikoboshi uses a bundled indexed dictionary; the first search can take longer because Android installs the local data. Definitions show if the word is already saved, and you can copy its spelling or reading. Words and notes are saved on the device.
- **Review:** star words in Saved Words and tap **★ 復習** to see just those words in kana order. **1分復習** starts a short session of up to five starred words: reveal, choose **Again** or **Got it**, and check the recap. Ratings do not change the saved list or create a study schedule. Details keeps the original example, Copy, and Mark Known accessible. Stars are included in local backups; switching the view does not filter vocabulary export.
- **Offline Reader:** open **文章を読む** in Words and enter or paste text, or share Japanese plain text from Android's Share menu to Hikoboshi. Tap a word to highlight its match and Examine it, or select the whole word and choose **辞書 · Dictionary** if the tap doesn't find the intended word. Common inflected verbs can show possible dictionary forms. The Reader doesn't monitor the clipboard or open links. Leaving it clears the passage; save a word explicitly to keep its sentence.
- **Story:** tap **読む** on Home to read the first three episodes of *The Seven O’Clock Mailbox*. Tap a Japanese word to Examine it or select a word and choose Dictionary. Kana help and English are optional; the current episode is bookmarked locally.
- **Playback:** tap the artwork or title to open the observed player. To identify and control media apps, Android requires optional notification-listener access. Leave it off if you prefer; it isn't needed for the launcher or dictionary. Start playback in a media app first. Controls are enabled for actions that app exposes.
- **Vocabulary export:** saved words can be copied or exported as a UTF-8 TSV (Japanese, reading, meaning, example). If standard AnkiDroid is installed and configured, the direct option asks for its database permission and writes to a **Kotoba** deck. Terms already exported under the same spelling and reading are skipped. TSV remains available if direct export is not supported.
- **Backup:** under **設定 → データ**, create a local JSON backup of preferences, app labels, vocabulary, and notes. Keep it private if you saved personal notes. Restore replaces Kotoba data after an in-app confirmation; it never changes Android permissions or Home app choice. Back up before uninstalling or switching between APKs signed with different keys.

## Build and verify
Requirements: JDK 17 or 21, Android SDK Platform 35, Build Tools 35.0.0. Run `./test-core.sh` and `ANDROID_HOME=/path/to/sdk ./build-apk.sh` on Linux/macOS. The standard APK (`dev.kotoba.launcher`) writes `build/direct/kotoba-debug.apk`. Setting `KOTOBA_APPLICATION_ID=dev.kotoba.launcher.next` builds the separate package and writes `build/direct/kotoba-next.apk`, without overwriting the standard result. The script builds resources and bytecode, signs, verifies the APK signature and checks alignment. Android Studio/Gradle users can run `gradle :app:assembleDebug :app:lintDebug` with Gradle 8.9, or use the included `./gradlew` wrapper; save Gradle artifacts separately before switching the environment variable. In-place updates require the same signer and increasing version code. Release APKs from 0.2.1 onward use the Kotoba release key; it is not included in this archive.

Before sharing a standalone update, run `tests/verify-standalone-update.sh previous.apk candidate.apk` with `ANDROID_HOME` set. It checks the package, signer, increasing version code, alignment, and packaged patch notes without connecting to a phone.

The offline dictionary asset is included. To regenerate it from the pinned release, see [third-party notices](THIRD_PARTY_NOTICES.md). The dictionary schema is stable at version 1; use a new asset filename when shipping a new dataset.

## Coverage and limits
This version includes U.S. federal holidays (including commonly observed dates) and Japan's national holidays, plus selected cultural dates. Japanese dates are evaluated in Tokyo and U.S. dates on the device; Japan wins when both coincide. Japanese holiday tables are cross-checked for 2026 and 2027. Future equinoxes and unexpected statutory changes require refreshed calendar rules; not every local, state or regional observance is included. Home can show Atlanta and Tokyo temperatures in °C, with a weather kanji for the clock’s selected city. It requests only fixed city coordinates from Open-Meteo, uses recently cached values marked with a small clock after 30 minutes, and hides expired values. Disable it under 設定 → 画面配置 → 天気を表示. Japanese guidance is native in Kotoba, not an overlay on other apps. Playback behavior depends on the active media session and Samsung firmware settings. Short cues use the bundled starter sounds with adjusted levels, and respect both the Kotoba setting and Android media volume.

Performance against Samsung One UI Home is a physical-device comparison, not implied by this build or by emulator timings.

### Refresh rate and frame pacing

Kotoba requests the fastest supported refresh rate at the current resolution, including 90 Hz on a Galaxy A16 that exposes that mode. It does not force a display mode, change device settings, or draw idle frames to keep the panel awake. Android and One UI still control the actual rate. The in-launcher scrolls and transitions follow Android's frame clock; the tiny playback indicator intentionally updates less often.

On a physical A16, compare this build to the previous standalone using Android's on-device refresh-rate overlay and a System Trace with Frame Timeline (or `adb shell dumpsys gfxinfo dev.kotoba.launcher.next framestats`). Record cold and warm drawer entry, rapid Home/Words/Apps reversals and Favorites paging, a long drawer scroll and kana rail drag, and repeats with CRT on/off and playback active. Check whether the device reports 90 Hz and look for missed frame deadlines under each condition; at 90 Hz refreshes are about 11.1 ms apart. Verify 60 Hz fallback and reduced motion separately. A compile or desktop unit test does not measure device frame timing.

### Interaction checks on the Galaxy A16

- On an approved test device with the previous standalone present, back up the existing configuration, then choose **Update** without uninstalling or clearing data. Cold-start Home and verify the default launcher, pins and their order, notes, stars, custom readings, and sound/appearance settings survived. The English What's New dialog should open once if enabled.
- Swipe **Words ↔ Home ↔ Apps**, changing direction before the previous page settles. Then scroll Apps, drag the kana rail, and pull down and dismiss Search. Only the intended gesture should win; no shortcut should open during a swipe.
- Scroll Search, open a setting result, and use Back. Check that the query, selection, and scroll position return without opening the keyboard. With TalkBack and a keyboard, close an Examine popup and check that focus returns to its opener if it is still visible.
- Tap, hold, and drag separately in Home **編集**. Holding an app label should show its original title; dragging its handle should reorder without opening Examine. Repeat with TalkBack and with Android's longer touch-and-hold delay.
- Check controls in light, dark, and OLED themes, using both fonts. Check icons at rest and while pressed, including at the ends of the media bar. Verify Home fits without scrolling at the device's normal font and display sizes.
- With Android text enlarged, check kana and furigana in Apps and Add Apps. After a swipe back to Apps during a catalog refresh, check that the drawer keeps your section rather than snapping to the top.
- On a test profile, open a known backup and check its preview counts before confirming. Cancel once and verify the current pins, words, and note have not changed.
- Open **読む** from Home and enter a short Japanese paragraph containing 読んで. Tap different characters in the word. Check that Reader highlights the whole matched word, tries 読む when appropriate, and saves the original sentence only when you tap Save. Repeat from Android Share and verify leaving Reader clears the passage.
- In **★ 復習**, start a short review, reveal a word, open and close Details, then choose Again. Check that the same card stays in place after closing Details and that the missed word returns once later in the session. Leave and reopen the story to check its bookmark.
- Check the notch badge with Wi-Fi connected and disconnected. Check both cities when weather is loading, available, and unavailable offline. In the media bar, compare permission off, no session, playing, and paused; make sure tapping the active track opens its player and that an idle tap doesn't unexpectedly open system settings.

The visible button faces follow the gently bowed Favorites shape, including Home controls, navigation, playback, settings choices and dialog actions. The new silhouette does not change the existing dimensions or touch targets. Native switches, sliders and input fields keep their normal affordances.

Favorites tiles contain one centered kanji or katakana character, with no visible title. The original full-size colored face and shortcut hit area are retained in grid and list view. Hold a tile to see the app title.

The segmented Home clock softly pulses its colon once per second when animations are enabled. The digits and spacing stay fixed. It stops off Home or in the background.

Saved Words groups entries by their Japanese reading. Tap or slide along its kana index to jump to a populated row. The slider uses the same left/right setting as the app drawer, without the drawer’s system-app star.

Home splits the Word of the Day row with a small looping pixel-art Shinkansen scene with pink cherry blossoms. Both cards use the same bowed frame. The row keeps its original height; tap the word card for a different entry and hold it for the full definition. There is no separate refresh button. With reduced motion the train becomes a still.

The four Home shortcuts (読む・辞書・学ぶ・メモ) use the selected dot font for both their short labels and their icon glyphs. Standard mode keeps their original icons and font.

The 16 × 16 dot font is on by default. If you already chose 標準, the update keeps that choice. The compact playback dock’s track title, artist and status text follow the selected font without changing the dock size. The playback icons are individually centered on a shared visual line, with unchanged 48dp targets.

**設定 → 再生 → 波打つ再生バー** optionally gives the played part of the seek bar a glowing pixel-art wave with stepped edges. It starts off, keeps the original seek interaction, and animates during playback or pause with motion enabled. A paused track keeps its position, and the mini meter uses a gentle pulse.

The train follows the Home clock: 東京 shows a cherry-blossom route through Japan, while 現地 shows a pine-lined, Atlanta-inspired U.S. route. The sky uses the same clock as 朝・昼・夜 (day from 05:00 to 17:59) and never needs location or network access.

Pull down on Home to open Search, then swipe up from the Search heading to close it. If the results fit, swiping up anywhere outside the search field works too. Long result lists scroll normally.

The playback wave finishes in a straight, connected tip beneath the native circular seek thumb.

The clock pulse, train, playback wave, and playback meter share a light decorative cadence. During touch, scrolling, or a section switch, those effects yield briefly so navigation can use the display refresh rate.

Search uses a short top-down entry slide before the keyboard opens. With animations disabled, it opens directly.

Tap the train card to switch to low-contrast retro TV static and tap again to return to the route. With animations off, the TV is a still. The train route mirrors the corresponding city weather from the existing Home feed, without another network request. Turning Home weather off or waiting past the cache limit clears the weather artwork.

Occasionally one occupied Home Favorite gets a soft diagonal sheen. Tiles do not flash together, and the sheen waits for idle Home with animations enabled.

App icons use a brighter console-inspired palette with stable app colors across Home, the app drawer and editing. OLED keeps the faces black with colorful glyphs and rims.

Home Favorites have softer channel-style faces: a nearly white center, blue-gray shading, and restrained app-color accents. The drawer keeps its brighter palette and OLED retains pure-black tile faces.

Dark uses layered graphite surfaces and more restrained app-color accents; OLED keeps true-black fills and uses distinct outlines for raised, recessed, and selected controls. Light is unchanged.

The 辞書 action in Search now displays the real 辞 glyph rather than the hand-drawn 字 mark.

The tiny playback meter is on by default. Hide it under **設定 → 再生 → ミニビジュアライザー** without changing the optional progress wave.

**設定 → 再生 → ジャケットをドット絵に** optionally shows album covers in crisp pixel art. It starts off, preserves the usual crop, and processes the cover locally only when it changes.

Main-section swipes follow the finger before release and need less travel. The playback dock is reused on tab swaps, and drawer palette values are cached per theme.

Settings categories, permissions, and backup tiles now use one set of real kanji glyphs rendered in the chosen UI font. The existing plate size, tap targets, translations, and Home shortcuts are unchanged.

In Settings → Appearance → Display mode, **時刻に合わせる** follows the selected Atlanta or Tokyo clock. Light starts at 05:00 and Dark at 18:00, matching the train and the day-part marker. This mode switches immediately when the city changes and checks for dawn or dusk on the existing foreground minute tick; it waits if you are in a dialog or editing. The other display modes still offer the device-local/Tokyo clock and do not change on a schedule.

App glyph tiles use a steady, package-colored neon halo and fine rim in Favorites, Apps, Search, and Home editing. Light mode keeps a softer glow and the pearl Favorites plates. Dark and OLED also use a narrow accent halo on settings menu outlines, popup frames and options, and kana rails. OLED backgrounds stay black outside the deliberate glow. There is no extra glow timer or software blur.

The appearance setting **ドット（16×16）** selects pixel-style transport icons, wave and mini meter (when enabled). **標準** selects the original smooth transport icons and smooth wave and meter. The album-cover pixel effect remains opt-in and remembers its selection when switching typefaces; covers stay original in Standard. Wave, visualizer, motion, and CRT switches remain separate from the style selection.

**Settings → Home layout → 80％を満充電として表示** is off by default. When enabled, Hikoboshi treats an actual charge of 80% as 100% on its display and 40% as 50%, capping at 100%. Both the notch and fallback header use the same scale. The battery’s accessibility label still gives actual charge; Android’s charging behavior is unchanged.

Hold the Home clock to see the kana reading for the shown time, e.g. 04:06 → よじ　ろっぷん. It follows the visible 24-hour clock and its selected city.

Taps, holds, and scrolling no longer freeze the clock, train, visualizer, or Favorites shine. The seek wave briefly stops changing phase only while its own thumb is being dragged. Existing motion settings, the shared decorative frame deadline and visibility checks still apply.

**Settings → Appearance → OLEDブラック** is now a separate switch from Display mode. It replaces dark backgrounds with pure black in Dark, Android-synced dark, and the dark half of the selected city’s time-based mode. Daylight remains light. Existing OLED users and older backups keep their appearance, now represented by Dark + OLED on.

The four theme buttons in **外観** preview their own palette before selection. Dark and Light show the target button colors; OLED keeps a black face with the target palette in the outline. The selected theme still has a filled marker.

The 16×16 typeface applies to launcher-owned English text at all sizes, including small weather and status labels, reading definitions, and live media text. Tiny Japanese furigana, recovery controls, and Android-owned keyboard, notifications, and text toasts keep their regular rendering.

Hikoboshi 0.2.14 restores the original pixel train artwork and movement in both font modes. The two rails use whole pixels across the scene, so daytime tracks remain visible at the smallest card sizes. City, weather, time, TV static, and the separate motion setting continue to work.

In Home Edit, the reorder rows also have **外す** (Remove). It unpins that shortcut without leaving the reorder list or uninstalling the app. Drag handles and arrow buttons remain available; add the shortcut back from the picker at any time.

The Word of the Day card centers its heading, word, and meaning without changing the split row or the train card.

Left/right page swipes settle in 145 ms, and shorter drags return in 92 ms. Swipe thresholds, tab taps, vertical search gestures, and reduced-motion behavior are unchanged.

The Home season, day-part, and weather kanji have distinct state-colored halos, with a lighter touch in Light mode. Unavailable weather stays neutral. The existing seasonal color setting still controls the season marker, and the glows do not animate.

When Hikoboshi is hidden, it releases cover artwork and derived train and drawer caches, and closes the offline dictionary after a short idle period. Returning uses the same image quality and data. Obsolete dictionary searches no longer retain the last page’s results or run queued lookups after the query changes.

Launcher Examine actions open after 215 ms on a stationary finger hold with Android's standard touch-and-hold timing, down from 430 ms. Longer Android touch-and-hold timing, drag-to-reorder, TalkBack actions, editable selection, scroll, swipes, and taps retain their own behavior.

**Settings → Sound and interaction → 操作時の振動** is off by default and independent of Hikoboshi’s sound switch. It gives short tactile cues to committed actions, not continuous buzzing during swipes or browsing. **振動を試す** previews the confirmation pulse. Android can still limit vibration using its device policies.

Time-based Light/Dark is the default whenever no display mode has been saved. An explicitly selected mode and the separate OLED switch are preserved.

Hikoboshi haptics have Soft, Balanced, and Strong options. Timing and accented beats stay distinct: hardware with amplitude control gets changes in intensity during each pulse, while a basic on/off motor uses differences in pulse duration. Settings previews the selected strength when haptics are on.

## Release checklist: English What’s New

For every update, bump the Android version and replace `app/src/main/assets/whats-new.txt` with the exact version name on line one and a short, nonempty English changelog below it (under 3,000 characters). Include only changes in that version. Both the direct build and Gradle validate the version and content. By default the launcher displays it once after the first successful open for that version. Check “Don't show patch notes after future updates” to make them stay off, or re-enable them under Settings → Data (設定 → データ → 更新内容の自動表示). The preference and version marker stay local to this installation and are not changed by app backup or restore.

Hikoboshi 0.2.16 reduces repeated work in Apps and Add Apps, expands the offline Japanese app-name readings without guessing unfamiliar kanji readings, and softens the Favorites glint and clock-colon animation. Actual frame pacing on the Galaxy A16 still needs a device check.
