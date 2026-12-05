package dev.kotoba.launcher;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.regex.Pattern;

final class AppSearchOrder {
  private static final Pattern SPACES = Pattern.compile("[\\s\\p{Z}]+");

  private AppSearchOrder() {}

  /** Only UI-visible app results and affordances, independent of which raw query produced them. */
  static final class Projection<T, S> {
    final List<T> apps;
    final List<S> settings;
    final int readingMask, shortcuts, status;

    Projection(List<T> apps, List<S> settings, int readingMask, int shortcuts, int status) {
      this.apps = apps;
      this.settings = settings;
      this.readingMask = readingMask;
      this.shortcuts = shortcuts;
      this.status = status;
    }

    boolean sameContent(Object other) {
      if (!(other instanceof Projection)) return false;
      Projection<?, ?> previous = (Projection<?, ?>) other;
      return readingMask == previous.readingMask && shortcuts == previous.shortcuts
          && status == previous.status && apps.equals(previous.apps) && settings.equals(previous.settings);
    }
  }

  static String labelKey(String label) {
    String canonical = Normalizer.normalize(label, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
    return SPACES.matcher(canonical).replaceAll(" ").trim();
  }

  /** Fold only for phonetic suggestions, never for exact matching or IME submission. */
  static String readingKey(String labelKey) {
    String decomposed = Normalizer.normalize(labelKey, Normalizer.Form.NFD);
    StringBuilder reading = new StringBuilder(decomposed.length());
    for (int i = 0; i < decomposed.length(); i++) {
      char c = decomposed.charAt(i);
      reading.append((c >= 'ァ' && c <= 'ヶ') || c == 'ヽ' ? (char) (c - 0x60) : c);
    }
    return Normalizer.normalize(reading, Normalizer.Form.NFC);
  }

  static boolean readingOnly(boolean nameMatch, String cachedReading, String queryReading) {
    return !nameMatch && !queryReading.isEmpty() && cachedReading.contains(queryReading);
  }

  static <T> T singleExact(List<T> entries, Predicate<T> exact) {
    T match = null;
    for (T entry : entries) {
      if (!exact.test(entry)) continue;
      if (match != null) return null;
      match = entry;
    }
    return match;
  }

  static <T> List<T> matches(
      List<T> entries, Predicate<T> exact, Predicate<T> partial, int limit) {
    List<T> first = new ArrayList<>();
    if (limit <= 0) return first;
    List<T> later = new ArrayList<>();
    for (T entry : entries) {
      if (exact.test(entry)) {
        first.add(entry);
        if (first.size() == limit) return first;
      } else if (later.size() < limit && partial.test(entry)) {
        later.add(entry);
      }
    }
    first.addAll(later.subList(0, Math.min(later.size(), limit - first.size())));
    return first;
  }
}
