package dev.kotoba.launcher;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Exact-reading candidates for the keyboard; not the public dictionary ranking. */
final class KanaConversion {
  static final int MAX_ALIASES = 40;
  private static final int MAX_UNITS = 16;
  static final int MAX_RAW_UTF16 = 2 * MAX_UNITS;
  private static final int MAX_CONVERSIONS = 5;

  static String readingKey(String raw) {
    String key = compositionKey(raw);
    return key.length() < 2 ? "" : key;
  }

  /** Validate even a single owned kana; only readingKey lets it enter the dictionary. */
  static String compositionKey(String raw) {
    // Bound the input before asking Unicode normalization to allocate.
    if (raw == null || raw.length() > MAX_RAW_UTF16 || !raw.equals(raw.trim())) return "";
    String key = DictionarySpelling.normalize(raw);
    if (key.isEmpty() || key.length() > MAX_UNITS) return "";
    boolean hasKana = false;
    for (int i = 0; i < key.length(); i++) {
      char c = key.charAt(i);
      if (c >= 'ぁ' && c <= 'ゖ') hasKana = true;
      else if (!hasKana || (c != 'ー' && c != 'ゝ' && c != 'ゞ')) return "";
    }
    return hasKana ? key : "";
  }

  private final String reading;
  private final Set<String> choices = new LinkedHashSet<>();

  KanaConversion(String raw, String reading) {
    this.reading = reading;
    choices.add(raw); // Always keep the user's unconverted composition as the first choice.
  }

  /** Returns whether the caller should inspect another ranked row. */
  boolean offer(String writing, String representativeReading) {
    if (choices.size() <= MAX_CONVERSIONS && writing != null && !writing.isEmpty()
        && representativeReading != null && reading.equals(readingKey(representativeReading))) {
      choices.add(writing);
    }
    return choices.size() <= MAX_CONVERSIONS;
  }

  List<String> finish() {
    return new ArrayList<>(choices);
  }
}
