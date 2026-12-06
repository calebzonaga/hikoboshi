package dev.kotoba.launcher;

/** Foreground retention of an already-open offline dictionary, never a warm-up. */
final class DictionaryWarmLease {
  private DictionaryWarmLease() {}

  static boolean renewOnResume(String page, boolean expandedPlayer) {
    if (expandedPlayer) return false;
    return "search".equals(page) || "dictionary".equals(page) || "reader".equals(page)
        || "book".equals(page) || "story".equals(page);
  }
}
