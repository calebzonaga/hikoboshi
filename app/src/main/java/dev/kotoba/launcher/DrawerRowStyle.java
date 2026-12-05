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

  String label(String title, String reading) {
    return kana && !reading.isEmpty() ? reading : title;
  }

  boolean showReading(String title, String reading) {
    return ruby && !reading.isEmpty() && !reading.equals(title);
  }
}
