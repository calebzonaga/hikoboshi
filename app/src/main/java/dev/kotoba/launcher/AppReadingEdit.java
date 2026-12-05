package dev.kotoba.launcher;

import java.text.Normalizer;

/** Validate the whole new reading without erasing a legacy or previous value on bad input. */
final class AppReadingEdit {
  enum Decision { KEEP, CLEAR, SET, INVALID, RESET_REQUIRED }

  final Decision decision;
  final String reading;

  private AppReadingEdit(Decision decision, String reading) {
    this.decision = decision;
    this.reading = reading;
  }

  static AppReadingEdit evaluate(String original, String draft, boolean resetPressed) {
    if (!resetPressed && original.equals(draft)) return new AppReadingEdit(Decision.KEEP, "");
    String normalized = Normalizer.normalize(draft.replace('゛', '\u3099').replace('゜', '\u309a'),
        Normalizer.Form.NFKC);
    int start = 0, end = normalized.length();
    while (start < end && normalized.charAt(start) == ' ') start++;
    while (end > start && normalized.charAt(end - 1) == ' ') end--;
    normalized = normalized.substring(start, end);
    if (normalized.isEmpty()) return new AppReadingEdit(resetPressed ? Decision.CLEAR
        : original.isEmpty() ? Decision.KEEP : Decision.RESET_REQUIRED, "");
    if (!isKanaReading(normalized)) return new AppReadingEdit(Decision.INVALID, "");
    return new AppReadingEdit(Decision.SET, normalized);
  }

  private static boolean isKanaReading(String value) {
    boolean afterKana = false, separator = false;
    int base = 0;
    for (int i = 0; i < value.length();) {
      int c = value.codePointAt(i);
      i += Character.charCount(c);
      if ((c >= 0x3041 && c <= 0x3096) || (c >= 0x30a1 && c <= 0x30fa)) {
        afterKana = true;
        separator = false;
        base = c;
      } else if (c == 0x3099 || c == 0x309a) {
        // Standard pairs are composed by NFKC; allow one mark for other phonetic pairs.
        if (base == 0 || !Normalizer.isNormalized(String.valueOf((char) base), Normalizer.Form.NFD))
          return false;
        base = 0;
      } else if (c == 'ー' || c == 'ゝ' || c == 'ゞ' || c == 'ヽ' || c == 'ヾ') {
        if (!afterKana) return false;
        base = 0;
      } else if (c == ' ' || c == '・') {
        if (!afterKana && !(separator && c == ' ')) return false;
        afterKana = false;
        separator = c == ' ';
        base = 0;
      } else return false;
    }
    return afterKana;
  }
}
