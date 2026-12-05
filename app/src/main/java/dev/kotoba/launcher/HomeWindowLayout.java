package dev.kotoba.launcher;

/** Responsive layout choices for the fixed Home surface, in configuration dp. */
final class HomeWindowLayout {
  private HomeWindowLayout() {}

  static boolean spread(int width, int height) {
    return width >= 700 || shortWide(width, height);
  }

  static boolean shortWide(int width, int height) {
    return width >= 560 && height > 0 && height < 540;
  }

  static boolean compact(int height) {
    return height > 0 && height < 690;
  }

  static int maxHomeWidth(int width, int height) {
    return spread(width, height) ? 860 : 540;
  }
}
