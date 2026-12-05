package dev.kotoba.launcher;

/** The three visible Japanese day-part markers for the currently selected clock. */
enum DayPart {
  MORNING("朝", "あさ", "Morning"),
  AFTERNOON("昼", "ひる", "Daytime or afternoon"),
  NIGHT("夜", "よる", "Night");

  final String kanji, reading, meaning;

  DayPart(String kanji, String reading, String meaning) {
    this.kanji = kanji;
    this.reading = reading;
    this.meaning = meaning;
  }

  static DayPart at(int hour) {
    if (hour < 0 || hour > 23) throw new IllegalArgumentException("Hour must be 0–23");
    if (hour >= 5 && hour < 12) return MORNING;
    if (hour >= 12 && hour < 18) return AFTERNOON;
    return NIGHT;
  }
}
