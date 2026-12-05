# Third-party notices

## JMdict
Kotoba's bundled offline dictionary is derived from **JMdict**, property of the **Electronic Dictionary Research and Development Group (EDRDG)**. The Japanese/English data and this adapted SQLite dataset are provided under [Creative Commons Attribution-ShareAlike 4.0 International](https://creativecommons.org/licenses/by-sa/4.0/), as described in the [EDRDG licensing statement](https://www.edrdg.org/edrdg/licence.html).

Source conversion: [JMdict Simplified](https://github.com/scriptin/jmdict-simplified), [pinned English release archive](https://github.com/scriptin/jmdict-simplified/releases/download/3.6.2%2B20261201004531/jmdict-eng-3.6.2%2B20261201004531.json.tgz). Kotoba adapts that JSON into searchable SQLite by selecting a representative Japanese spelling and reading per entry, retaining alternative spelling/reading search keys, indexing English glosses, and limiting the displayed English gloss list. The included `scripts/build_dictionary.py` is the reproducible transformation:

```sh
python3 scripts/build_dictionary.py downloaded-jmdict-eng.json.tgz /tmp/jmdict-v1.db
```

## Calendars
Japan's 2026–2027 test fixture is transcribed from the [Cabinet Office national holiday CSV](https://www8.cao.go.jp/chosei/shukujitsu/syukujitsu.csv). U.S. holiday rules follow the [Office of Personnel Management federal holiday schedule](https://www.opm.gov/policy-data-oversight/pay-leave/federal-holidays/). Kotoba's greetings are newly authored for this project.

## AnkiDroid
Optional interoperability uses the public [AnkiDroid ContentProvider contract](https://github.com/ankidroid/Anki-Android/wiki/AnkiDroid-API). Kotoba does not bundle AnkiDroid or its API library.

## DotGothic16
The optional pixel face uses the unmodified DotGothic16 Regular TrueType file by Fontworks, provided by the [Google Fonts repository](https://github.com/google/fonts/tree/main/ofl/dotgothic16). The [upstream project](https://github.com/fontworks-fonts/DotGothic16) describes the 16×16 bitmap design. Distributed under SIL Open Font License 1.1; the full license and copyright notice are bundled as `fonts/DOTGOTHIC16-OFL.txt`.

## Home weather
Forecast-model current conditions come from [Open-Meteo](https://open-meteo.com/en/docs), whose [weather data](https://open-meteo.com/en/license) is available under CC BY 4.0. Kotoba rounds Celsius temperatures and maps numeric conditions to Japanese kanji. The service receives only fixed Atlanta and Tokyo coordinates, not the device’s location. API use is for this personal build; review service terms before commercial distribution.

The repository stores the shipped database as ordered gzip parts with a SHA-256 manifest. Use `python3 scripts/assemble_dictionary.py /tmp/shipped-jmdict.db` to inspect the exact shipped bytes.
