package dev.kotoba.launcher;

import java.text.Normalizer;
import java.util.List;
import java.util.ArrayList;
import java.util.Comparator;

/** Bounded lexical context, using original UTF-16 ranges even when showing furigana. */
final class ReaderContext {
  static final int MAX_LOOKUP_CHARS = 64;
  static final int MAX_EXAMPLE_CHARS = 1000;
  private static final int MAX_INFLECTED_CHARS = 20;
  private static final int MAX_TAP_CHARS = 20;
  private static final int MAX_TAP_RANGES = 10;
  private static final String PAST_NEGATIVE = "なかった";
  private static final String[][] VERB_ENDINGS = {
      {"って", "う", "つ", "る"}, {"った", "う", "つ", "る"},
      {"んで", "む", "ぶ", "ぬ"}, {"んだ", "む", "ぶ", "ぬ"},
      {"いて", "く"}, {"いた", "く"}, {"いで", "ぐ"}, {"いだ", "ぐ"},
      {"して", "す", "する"}, {"した", "す", "する"},
      {"わない", "う"}, {"かない", "く"}, {"がない", "ぐ"}, {"さない", "す"},
      {"たない", "つ"}, {"なない", "ぬ"}, {"ばない", "ぶ"}, {"まない", "む"},
      {"らない", "る"}, {"しない", "する"}, {"ない", "る"},
      {"て", "る"}, {"た", "る"}
  };

  private ReaderContext() {}

  static boolean failureNeedsToast(int inlineStatusTop, int viewportTop,
      int viewportBottom, int requiredHeight) {
    return inlineStatusTop < viewportTop
        || (long) inlineStatusTop + requiredHeight > viewportBottom;
  }

  static boolean hasJapanese(String text) {
    return text.codePoints().anyMatch(cp -> {
      Character.UnicodeScript script = Character.UnicodeScript.of(cp);
      return script == Character.UnicodeScript.HAN || script == Character.UnicodeScript.HIRAGANA
          || script == Character.UnicodeScript.KATAKANA;
    });
  }

  static final class Range {
    final int start, end;
    final boolean combined;
    Range(int start, int end) {
      this(start, end, false);
    }
    Range(int start, int end, boolean combined) {
      this.start = start;
      this.end = end;
      this.combined = combined;
    }
  }

  /** Plain text lookup never uses hidden hints from a previously rendered ruby passage. */
  static List<int[]> visibleRubyHints(boolean rubyVisible, List<int[]> cached) {
    return rubyVisible ? cached : List.of();
  }

  /** First span whose end touches or follows offset. Reader spans are ordered and disjoint. */
  static int firstEndingAtOrAfter(List<int[]> spans, int offset) {
    int low = 0, high = spans.size();
    while (low < high) {
      int mid = low + ((high - low) >>> 1);
      if (spans.get(mid)[1] < offset) low = mid + 1;
      else high = mid;
    }
    return low;
  }

  /** Longest plausible Japanese spans around the touched native token, not arbitrary substrings. */
  static List<Range> tapRanges(String source, int touched, int[] boundaries, List<int[]> curated) {
    List<Range> ranges = new ArrayList<>();
    if (touched < 0 || touched >= source.length()) return ranges;
    if (Character.isLowSurrogate(source.charAt(touched)) && touched > 0) touched--;
    if (!wordCharacter(source.codePointAt(touched))) return ranges;
    Range nativeToken = null;
    for (int i = 0; i + 1 < boundaries.length; i++) {
      int start = boundaries[i];
      if (start < 0 || start > touched) break;
      for (int j = i + 1; j < boundaries.length && j - i <= 3; j++) {
        int end = boundaries[j];
        if (end <= start || end > source.length() || end - start > MAX_TAP_CHARS) break;
        if (start <= touched && touched < end) {
          Range added = addRange(ranges, source, touched, start, end, j > i + 1);
          if (j == i + 1) nativeToken = added;
        }
        int extended = extendedVerbEnd(source, start, end);
        if (extended > end) addRange(ranges, source, touched, start, extended, true);
      }
    }
    for (int i = firstEndingAtOrAfter(curated, touched); i < curated.size(); i++) {
      int[] span = curated.get(i);
      if (span[0] > touched) break;
      if (touched < span[1]) addRange(ranges, source, touched, span[0], span[1], false);
    }
    ranges.sort(Comparator.<Range>comparingInt(span -> span.end - span.start).reversed()
        .thenComparingInt(span -> span.start));
    if (ranges.size() <= MAX_TAP_RANGES) return ranges;
    List<Range> limited = new ArrayList<>(ranges.subList(0, MAX_TAP_RANGES));
    if (nativeToken != null && !limited.contains(nativeToken)) limited.set(MAX_TAP_RANGES - 1, nativeToken);
    return limited;
  }

  private static Range addRange(List<Range> ranges, String source, int touched,
      int start, int end, boolean combined) {
    if (start < 0 || start > touched || end <= touched || end > source.length()
        || end - start > MAX_TAP_CHARS || Character.isLowSurrogate(source.charAt(start))
        || Character.isHighSurrogate(source.charAt(end - 1))) return null;
    for (int i = 0; i < ranges.size(); i++) {
      Range span = ranges.get(i);
      if (span.start != start || span.end != end) continue;
      if (span.combined && !combined) {
        span = new Range(start, end);
        ranges.set(i, span);
      }
      return span;
    }
    boolean japanese = false;
    for (int i = start; i < end; ) {
      int cp = source.codePointAt(i);
      if (!wordCharacter(cp)) return null;
      if (cp != '・') japanese = true;
      i += Character.charCount(cp);
    }
    if (!japanese) return null;
    Range range = new Range(start, end, combined);
    ranges.add(range);
    return range;
  }

  private static boolean wordCharacter(int cp) {
    Character.UnicodeScript script = Character.UnicodeScript.of(cp);
    return script == Character.UnicodeScript.HAN || script == Character.UnicodeScript.HIRAGANA
        || script == Character.UnicodeScript.KATAKANA || cp == 'ー' || cp == 0xff70 || cp == '・'
        || cp == 0x3099 || cp == 0x309a || cp == 0xff9e || cp == 0xff9f;
  }

  static List<Lexicon.Word> credibleExact(String surface, Range range, List<Lexicon.Word> exact) {
    // Two independent kana tokens must not turn into an unrelated kanji homophone.
    if (!range.combined || surface.codePoints().anyMatch(cp ->
        Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN)) return exact;
    String spelling = Normalizer.normalize(surface, Normalizer.Form.NFKC);
    List<Lexicon.Word> matches = new ArrayList<>();
    for (Lexicon.Word word : exact)
      if (spelling.equals(Normalizer.normalize(word.kanji, Normalizer.Form.NFKC))) matches.add(word);
    return matches;
  }

  // The installed dictionary is the authority: spellings below are only candidate keys.
  static List<String> verbCandidates(String surface) {
    if (surface.length() < 2 || surface.length() > MAX_INFLECTED_CHARS)
      return java.util.Collections.emptyList();
    // Normalize only the lookup key, never the passage or its original UTF-16 ranges.
    if (surface.indexOf('\u3099') >= 0 || surface.indexOf('\u309a') >= 0)
      surface = Normalizer.normalize(surface, Normalizer.Form.NFC);
    if (!verbSurface(surface)) return java.util.Collections.emptyList();
    // Past-negative verbs share the stem of their plain negative. Check this
    // before the generic past suffix "った" mistakes it for an affirmative verb.
    if (surface.endsWith(PAST_NEGATIVE))
      surface = surface.substring(0, surface.length() - PAST_NEGATIVE.length()) + "ない";
    if (surface.equals("行って") || surface.equals("行った")) return List.of("行く", "行う");
    if (surface.equals("来て") || surface.equals("来た") || surface.equals("来ない"))
      return List.of("来る");
    List<String> candidates = new ArrayList<>(4);
    // Only dictionary-attested written compound forms; keep ordinary alternatives.
    switch (surface) {
      case "連れて行って", "連れて行った" -> candidates.add("連れて行く");
      case "出て行って", "出て行った" -> candidates.add("出て行く");
      default -> {}
    }
    for (String[] rule : VERB_ENDINGS) {
      if (!surface.endsWith(rule[0]) || surface.length() == rule[0].length()) continue;
      String stem = surface.substring(0, surface.length() - rule[0].length());
      for (int i = 1; i < rule.length; i++) {
        String candidate = stem + rule[i];
        if (!candidates.contains(candidate)) candidates.add(candidate);
      }
      // A longer suffix can also be part of an ichidan stem, e.g. 小走りして is ambiguous
      // until the dictionary verifies the spelling. Do not keep stripping other long endings.
      String shortEnding = surface.endsWith("ない") ? "ない"
          : surface.substring(surface.length() - 1);
      String ichidan = surface.substring(0, surface.length() - shortEnding.length()) + "る";
      if (!candidates.contains(ichidan)) candidates.add(ichidan);
      break;
    }
    return candidates;
  }

  private static boolean verbSurface(String surface) {
    boolean hasKanji = false;
    for (int i = 0; i < surface.length();) {
      int cp = surface.codePointAt(i);
      Character.UnicodeScript script = Character.UnicodeScript.of(cp);
      if (script == Character.UnicodeScript.HAN) hasKanji = true;
      else if (script != Character.UnicodeScript.HIRAGANA
          && script != Character.UnicodeScript.KATAKANA && cp != 'ー') return false;
      i += Character.charCount(cp);
    }
    // Do not interpret stray all-kana particles or ambiguous kana as verb phrases.
    return hasKanji;
  }

  static boolean attestedVerb(String key, Lexicon.Word word) {
    return key.equals(word.kanji) && word.meaning.startsWith("to ");
  }

  static int extendedVerbEnd(String source, int from, int to) {
    // A tokenizer can stop before で, ない, or なかった. Keep the usual three-kana
    // bound; only the exact four-kana past-negative suffix extends it.
    if (from < 0 || from >= to || to > source.length()
        || to - from >= MAX_INFLECTED_CHARS) return to;
    int lookahead = source.startsWith(PAST_NEGATIVE, to) ? PAST_NEGATIVE.length() : 3;
    for (int end = to; end < source.length() && end - to < lookahead; ) {
      char ch = source.charAt(end);
      if (ch < 'ぁ' || ch > 'ゖ') return to;
      end++;
      if (!verbCandidates(source.substring(from, end)).isEmpty()) return end;
    }
    return to;
  }

  static String sentence(String text, int from, int to) {
    if (from < 0 || from >= to || to > text.length()) return "";
    int start = from, end = to;
    while (start > 0 && !boundary(text.charAt(start - 1))) start--;
    while (end < text.length() && !boundary(text.charAt(end - 1))) {
      char next = text.charAt(end);
      if (next == '\r' || next == '\n') break;
      end++;
    }
    // A whole sentence would exceed the storage budget; return a window around the term.
    if (end - start > MAX_EXAMPLE_CHARS) {
      int left = (MAX_EXAMPLE_CHARS - Math.min(MAX_EXAMPLE_CHARS, to - from)) / 2;
      start = Math.max(start, from - left);
      end = Math.min(end, start + MAX_EXAMPLE_CHARS);
    }
    if (Character.isLowSurrogate(text.charAt(start))) start++;
    if (end > start && Character.isHighSurrogate(text.charAt(end - 1))) end--;
    return text.substring(start, end).trim();
  }

  static Lexicon.Word withSentence(Lexicon.Word word, String sentence) {
    if (sentence.isEmpty()) return word;
    return new Lexicon.Word(word.id, word.kanji, word.kana, word.meaning, sentence);
  }

  private static boolean boundary(char c) {
    return c == '。' || c == '\uFF61' || c == '！' || c == '？' || c == '!' || c == '?'
        || c == '\r' || c == '\n';
  }
}
