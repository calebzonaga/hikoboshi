package dev.kotoba.launcher;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Projects explicit Renshuu mastery scores into the launcher's exact known-word keys. */
final class RenshuuKnownWords {
  private static final int MAX_TERM_CHARS = 96;

  private RenshuuKnownWords() {}

  static String keyAtMastery(String writing, String reading, Integer mastery, int minimum) {
    if (minimum < 1 || minimum > 100) throw new IllegalArgumentException("Invalid mastery threshold");
    if (mastery == null || mastery < minimum || mastery > 100) return null;
    String explicitReading = term(reading);
    if (explicitReading == null || explicitReading.isEmpty()) return null;
    String explicitWriting = term(writing);
    if (explicitWriting == null && writing != null) return null;
    if (explicitWriting == null || explicitWriting.isEmpty()) explicitWriting = explicitReading;
    if (!hasJapanese(explicitWriting) || !hasJapanese(explicitReading)) return null;
    return explicitWriting + "|" + explicitReading;
  }

  static Set<String> mergeWithinLimit(Set<String> before, Set<String> imported, int limit) {
    Set<String> merged = merge(before, imported);
    return merged.size() <= limit ? merged : null;
  }

  static Set<String> merge(Set<String> before, Set<String> imported) {
    Set<String> merged = new LinkedHashSet<>(before);
    merged.addAll(imported);
    return Collections.unmodifiableSet(merged);
  }

  /** Show complete, display-safe examples of additions; never truncate an exact pair. */
  static List<String> newExamples(Set<String> before, Set<String> imported) {
    List<String> examples = new ArrayList<>(3);
    for (String key : imported) {
      if (before.contains(key) || key == null) continue;
      int split = key.indexOf('|');
      if (split <= 0 || split >= key.length() - 1 || key.indexOf('|', split + 1) >= 0) continue;
      String writing = key.substring(0, split);
      String reading = key.substring(split + 1);
      if (!fitsExample(writing) || !fitsExample(reading)) continue;
      examples.add(writing + "（" + reading + "）");
      if (examples.size() == 3) break;
    }
    return examples;
  }

  private static boolean fitsExample(String field) {
    return field.length() <= 24 && field.codePoints().noneMatch(c -> Character.isISOControl(c)
        || Character.getType(c) == Character.FORMAT || Character.getType(c) == Character.LINE_SEPARATOR
        || Character.getType(c) == Character.PARAGRAPH_SEPARATOR);
  }

  private static String term(String raw) {
    if (raw == null || raw.length() > MAX_TERM_CHARS
        || raw.codePoints().anyMatch(c -> c == '|' || Character.isISOControl(c))) return null;
    return raw.trim();
  }

  private static boolean hasJapanese(String value) {
    return value.codePoints().anyMatch(c -> {
      Character.UnicodeScript script = Character.UnicodeScript.of(c);
      return script == Character.UnicodeScript.HAN || script == Character.UnicodeScript.HIRAGANA
          || script == Character.UnicodeScript.KATAKANA;
    });
  }
}
