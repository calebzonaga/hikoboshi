package dev.kotoba.launcher;

/** Shared presentation preferences for one pass over an app drawer. */
final class DrawerRowStyle {
  final boolean animate, growForText;
  private final boolean ruby, kana;

  DrawerRowStyle(String language, boolean animate) {
    this(language, animate, 1f);
  }

  DrawerRowStyle(String language, boolean animate, float fontScale) {
    this.animate = animate;
    growForText = fontScale > 1f;
    ruby = "ruby".equals(language);
    kana = "kana".equals(language);
  }

  static boolean canPairInLandscape(int configuredWidth, int sideInsets, float fontScale) {
    if (configuredWidth < 690 || !(fontScale > 0f && fontScale <= 1f)) return false;
    // Reserve the kana rail, sheet/body gutters and center gutter (91dp), plus a
    // conservative initial system inset until the latest window insets are available.
    int width = Math.min(configuredWidth, 860) - Math.max(64, sideInsets) - 91;
    return width >= 2 * 254;
  }

  String label(String title, String reading) {
    return kana && !reading.isEmpty() ? reading : title;
  }

  boolean showReading(String title, String reading) {
    return ruby && !reading.isEmpty() && !reading.equals(title);
  }
}
