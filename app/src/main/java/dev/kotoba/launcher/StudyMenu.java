package dev.kotoba.launcher;

import java.util.Locale;

/** Menu copy is keyed by package identity, not a user-editable display name. */
enum StudyMenu {
  RENSHUU("単語・文法・漢字", "たんご・ぶんぽう・かんじ", "Vocabulary, grammar & kanji"),
  ANKI("暗記カードで復習", "あんきカードでふくしゅう", "Flashcard review"),
  DUOLINGO("短い語学レッスン", "みじかいごがくレッスン", "Short language lessons"),
  OTHER("", "", "");

  final String title;
  final String reading;
  final String english;

  StudyMenu(String title, String reading, String english) {
    this.title = title;
    this.reading = reading;
    this.english = english;
  }

  static boolean matches(String packageName) {
    if (packageName == null) return false;
    String p = packageName.toLowerCase(Locale.ROOT);
    // Preserve the launcher’s existing recognition of alternate builds.
    return p.contains("renshuu") || p.contains("anki") || p.contains("duolingo");
  }

  static StudyMenu description(String packageName) {
    if ("com.renshuu.renshuu_org".equals(packageName)) return RENSHUU;
    if ("com.ichi2.anki".equals(packageName)) return ANKI;
    if ("com.duolingo".equals(packageName)) return DUOLINGO;
    return OTHER;
  }
}
