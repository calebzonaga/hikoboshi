package dev.kotoba.launcher;

import java.text.Normalizer;

/** The underlying launcher title and a reading, only when reliably available. */
final class AppEditDefaults {
  private AppEditDefaults() {}

  static String reading(String originalName) {
    String known = AppNames.appReading(originalName, "");
    if (!known.isEmpty()) return known;
    String name = Normalizer.normalize(AppNames.safeLabel(originalName), Normalizer.Form.NFKC);
    // A whole kana title is already phonetic. Never guess the reading of a Han or mixed title.
    if (name.isEmpty() || !name.matches("[\\p{IsHiragana}\\p{IsKatakana}ー・ 　]+")
        || AppInitial.katakana(name).isEmpty()) return "";
    return AppNames.appReading(name, name);
  }

  static boolean shouldWriteName(String initial, String input, boolean resetPressed) {
    return !input.isEmpty() && (resetPressed || !initial.equals(input));
  }

  /** Null represents clearing a name override. Keeping a blank edit preserves existing behavior. */
  static String nameOverride(String original, String input) {
    return original.equals(input) ? null : input;
  }
}
