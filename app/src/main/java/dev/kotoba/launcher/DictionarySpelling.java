package dev.kotoba.launcher;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.StringJoiner;

/** Bounded one-edit alternatives. Only an exact dictionary index hit becomes a suggestion. */
final class DictionarySpelling {
  private static final String ENGLISH = "abcdefghijklmnopqrstuvwxyz";
  private static final String KANA = "ぁあぃいぅうぇえぉおかがきぎくぐけげこごさざしじすずせぜそぞ"
      + "ただちぢっつづてでとどなにぬねのはばぱひびぴふぶぷへべぺほぼぽまみむめも"
      + "ゃやゅゆょよらりるれろゎわゐゑをんゔゕゖゝゞー";
  static final int BATCH = 96;
  static final int MAX_SUGGESTIONS = 3;

  enum Script { ENGLISH, KANA, NONE }

  static String normalize(String text) {
    String input = Normalizer.normalize(text.trim(), Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
    StringBuilder out = new StringBuilder(input.length());
    for (int i = 0; i < input.length(); i++) {
      char c = input.charAt(i);
      // The four isolated marks each have their own dictionary entry. Fold
      // the Katakana pair only in word context, preserving the voicing.
      boolean wordIteration = (c == 'ヽ' || c == 'ヾ') && out.length() > 0
          && out.charAt(out.length() - 1) >= 'ぁ' && out.charAt(out.length() - 1) <= 'ゖ';
      out.append((c >= 'ァ' && c <= 'ヶ') || wordIteration ? (char) (c - 0x60) : c);
    }
    return out.toString();
  }

  /** Build prefix terms only; callers still use the original query for ranking. */
  static String englishFtsTerms(String q) {
    StringJoiner terms = new StringJoiner(" ");
    // FTS unicode61 indexes ordinary Latin diacritics with the base letters.
    String termsInput = q.chars().anyMatch(c -> c > 0x7f)
        ? Normalizer.normalize(q, Normalizer.Form.NFD)
            .replaceAll("([a-z])\\p{M}+", "$1")
        : q;
    for (String token : termsInput.replaceAll("[^a-z0-9 '-]", " ").split("[^a-z0-9]+")) {
      if (!token.isEmpty()) terms.add("\"" + token + "*\"");
    }
    return terms.toString();
  }

  static Script script(String normalized) {
    if (normalized.length() < 4 || normalized.length() > 16) return Script.NONE;
    boolean english = true, kana = true, varies = false;
    char first = normalized.charAt(0);
    for (int i = 0; i < normalized.length(); i++) {
      char c = normalized.charAt(i);
      english &= c >= 'a' && c <= 'z';
      kana &= KANA.indexOf(c) >= 0;
      varies |= c != first;
    }
    return !varies ? Script.NONE : english ? Script.ENGLISH : kana ? Script.KANA : Script.NONE;
  }

  static boolean shouldCheck(boolean ordinaryResultsEmpty, String normalized) {
    return ordinaryResultsEmpty && script(normalized) != Script.NONE;
  }

  /** Relative edit costs break ties; each operation is still exactly one edit. */
  static Map<String, Integer> candidates(String word, Runnable check) {
    Script script = script(word);
    Map<String, Integer> edits = new LinkedHashMap<>();
    if (script == Script.NONE) return edits;
    String alphabet = script == Script.ENGLISH ? ENGLISH : KANA;
    for (int i = 0; i <= word.length(); i++) {
      check.run();
      String head = word.substring(0, i), tail = word.substring(i);
      if (i < word.length()) {
        char old = word.charAt(i);
        String rest = word.substring(i + 1);
        boolean doubled = (i > 0 && old == word.charAt(i - 1))
            || (i + 1 < word.length() && old == word.charAt(i + 1));
        add(edits, head + rest, doubled ? 1 : 2);
        if (i + 1 < word.length() && old != word.charAt(i + 1))
          add(edits, head + word.charAt(i + 1) + old + word.substring(i + 2), 0);
        for (int j = 0; j < alphabet.length(); j++) {
          char replacement = alphabet.charAt(j);
          if (old != replacement) add(edits, head + replacement + rest, 2);
        }
      }
      for (int j = 0; j < alphabet.length(); j++) {
        char inserted = alphabet.charAt(j);
        boolean doubled = (i > 0 && inserted == word.charAt(i - 1))
            || (i < word.length() && inserted == word.charAt(i));
        add(edits, head + inserted + tail, doubled ? 1 : 2);
      }
    }
    return edits;
  }

  private static void add(Map<String, Integer> edits, String text, int cost) {
    edits.merge(text, cost, Math::min);
  }

  static final class Hit {
    final String spelling;
    final int priority, frequency;

    Hit(String spelling, int priority, int frequency) {
      this.spelling = spelling;
      this.priority = priority;
      this.frequency = frequency;
    }
  }

  static List<String> rank(Map<String, Integer> edits, List<Hit> hits) {
    Map<String, Hit> unique = new LinkedHashMap<>();
    for (Hit hit : hits) {
      if (!edits.containsKey(hit.spelling) || hit.frequency <= 0) continue;
      unique.merge(hit.spelling, hit, (a, b) ->
          a.priority > b.priority || (a.priority == b.priority && a.frequency >= b.frequency) ? a : b);
    }
    List<Hit> sorted = new ArrayList<>(unique.values());
    sorted.sort(Comparator.comparingInt((Hit hit) -> edits.get(hit.spelling))
        .thenComparing(Comparator.comparingInt((Hit hit) -> hit.priority).reversed())
        .thenComparing(Comparator.comparingInt((Hit hit) -> hit.frequency).reversed())
        .thenComparing(hit -> hit.spelling));
    List<String> suggestions = new ArrayList<>(Math.min(sorted.size(), MAX_SUGGESTIONS));
    for (int i = 0; i < sorted.size() && i < MAX_SUGGESTIONS; i++)
      suggestions.add(sorted.get(i).spelling);
    return suggestions;
  }

  static String display(String original, String corrected) {
    String widthNormalized = Normalizer.normalize(original, Normalizer.Form.NFKC);
    boolean katakana = false;
    for (int i = 0; i < widthNormalized.length(); i++) {
      char c = widthNormalized.charAt(i);
      if (c >= 'ぁ' && c <= 'ゞ') return corrected;
      katakana |= c >= 'ァ' && c <= 'ヾ';
    }
    if (!katakana) return corrected;
    StringBuilder converted = new StringBuilder(corrected.length());
    for (int i = 0; i < corrected.length(); i++) {
      char c = corrected.charAt(i);
      boolean wordIteration = (c == 'ゝ' || c == 'ゞ') && i > 0
          && corrected.charAt(i - 1) >= 'ぁ' && corrected.charAt(i - 1) <= 'ゖ';
      converted.append((c >= 'ぁ' && c <= 'ゖ') || wordIteration ? (char) (c + 0x60) : c);
    }
    return converted.toString();
  }

  /** Same generation, un-changed visible query, and still on the owning result view. */
  static boolean canPublish(int generation, int current, boolean attached, String requested, String visible) {
    return generation == current && attached && requested.equals(visible.trim());
  }

  private DictionarySpelling() {}
}
