# Third-party notices

## JMdict
Hikoboshi’s bundled offline dictionary is derived from **JMdict**, © James William Breen and the **Electronic Dictionary Research and Development Group (EDRDG)**. The Japanese/English data and this adapted SQLite dataset are provided under [Creative Commons Attribution-ShareAlike 4.0 International](https://creativecommons.org/licenses/by-sa/4.0/), as described in the [EDRDG licensing statement](https://www.edrdg.org/edrdg/licence.html).

Source conversion: [JMdict Simplified](https://github.com/scriptin/jmdict-simplified), [pinned English release archive](https://github.com/scriptin/jmdict-simplified/releases/download/3.6.2%2B20261201004531/jmdict-eng-3.6.2%2B20261201004531.json.tgz). Kotoba adapts that JSON into searchable SQLite by selecting a representative Japanese spelling and reading per entry, retaining alternative spelling/reading search keys, indexing English glosses, and limiting the displayed English gloss list. The included `scripts/build_dictionary.py` is the reproducible transformation:

```sh
python3 scripts/build_dictionary.py downloaded-jmdict-eng.json.tgz /tmp/jmdict-v1.db
```

The official [JMdict project documentation](https://www.edrdg.org/dokuwiki/doku.php?id=wiki_index.php_jmdict-edict_dictionary_project), EDRDG licensing statement and CC BY-SA 4.0 legal code are included in [the app’s license assets](app/src/main/assets/licenses). Settings → Data → Help and credits contains links to the publisher.

Before each APK release, and at least monthly while maintained, compare the pinned archive with the [latest JMdict Simplified English release](https://github.com/scriptin/jmdict-simplified/releases). If the dataset changed, rerun the converter, regenerate and verify the gzip parts and manifest, update the pinned source above, then run `python3 tests/verify-dictionary-prefix.py` before signing.

## Gradle wrapper

The bundled Gradle wrapper and its scripts are from the [Gradle project](https://github.com/gradle/gradle) under Apache License 2.0. They are build tools and are not part of the Android APK.

## Calendars
Japan's 2026–2027 test fixture is transcribed from the [Cabinet Office national holiday CSV](https://www8.cao.go.jp/chosei/shukujitsu/syukujitsu.csv). U.S. holiday rules follow the [Office of Personnel Management federal holiday schedule](https://www.opm.gov/policy-data-oversight/pay-leave/federal-holidays/). Kotoba's greetings are newly authored for this project.

## AnkiDroid
Optional interoperability uses the public [AnkiDroid ContentProvider contract](https://github.com/ankidroid/Anki-Android/wiki/AnkiDroid-API). Kotoba does not bundle AnkiDroid or its API library.

## DotGothic16
The optional pixel face uses the unmodified DotGothic16 Regular TrueType file by Fontworks, provided by the [Google Fonts repository](https://github.com/google/fonts/tree/main/ofl/dotgothic16). The [upstream project](https://github.com/fontworks-fonts/DotGothic16) describes the 16×16 bitmap design. Distributed under SIL Open Font License 1.1; the full license and copyright notice are bundled as `fonts/DOTGOTHIC16-OFL.txt`.

## Home weather
Forecast-model current conditions come from [Open-Meteo](https://open-meteo.com/en/docs), whose [weather data](https://open-meteo.com/en/license) is available under CC BY 4.0. Kotoba rounds Celsius temperatures and maps numeric conditions to Japanese kanji. Weather requests use only the fixed coordinates of the selected home city and Tokyo. The app does not use GPS or device location. The default endpoint is for non-commercial use only. Consult the [Open-Meteo terms](https://open-meteo.com/en/terms) before including weather in a commercial build.

The repository stores the shipped database as ordered gzip parts with a SHA-256 manifest. Use `python3 scripts/assemble_dictionary.py /tmp/shipped-jmdict.db` to inspect the exact shipped bytes.

## English T9 ranked data

See the bundled [Wordfreq data notice](app/src/main/assets/english-t9-NOTICE.md).
