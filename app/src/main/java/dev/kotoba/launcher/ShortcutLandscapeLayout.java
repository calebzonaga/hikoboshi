package dev.kotoba.launcher;

/** Size budget for controls next to the content opened by a Home shortcut. */
final class ShortcutLandscapeLayout {
  static final int WIDTH_CAP = 920;

  private ShortcutLandscapeLayout() {}

  static boolean useSplit(String page, boolean landscape, int widthDp, int sideInsetsDp) {
    // At 500 safe dp, the editor still has a usable list beside a 46dp
    // kana rail, and the dictionary field can retain its 48dp clear button.
    return landscape && widthDp - Math.max(0, sideInsetsDp) >= 500 && widthDp >= 560
        && ("homeEditor".equals(page) || "dictionary".equals(page) || "library".equals(page)
            || "book".equals(page) || "story".equals(page) || "reader".equals(page)
            || "notes".equals(page));
  }

  static boolean studyPairs(boolean landscape, int widthDp, float fontScale) {
    // The console dialog is capped at 430dp. Larger labels still use full-width rows.
    return landscape && widthDp >= 580 && fontScale <= 1.15f;
  }

  static float controlWeight(String page) {
    // Give the book/notes text more room without running lines across a full tablet.
    return "dictionary".equals(page) || "homeEditor".equals(page) ? .38f : .34f;
  }
}
