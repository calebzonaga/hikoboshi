package dev.kotoba.launcher;

/** Size for a nearest-neighbor album-cover thumbnail, independent of Android. */
final class PixelCoverSize {
  private static final int LONGEST_SIDE = 28;

  private PixelCoverSize() {}

  static int width(int width, int height) {
    return fit(Math.max(1, width), Math.max(1, height), LONGEST_SIDE);
  }

  static int height(int width, int height) {
    return fit(Math.max(1, height), Math.max(1, width), LONGEST_SIDE);
  }

  static int playerWidth(int width, int height) { return fit(Math.max(1, width), Math.max(1, height), 112); }
  static int playerHeight(int width, int height) { return fit(Math.max(1, height), Math.max(1, width), 112); }

  private static int fit(int side, int otherSide, int cap) {
    int longest = Math.max(side, otherSide);
    if (longest <= cap) return side;
    // Long intermediate products avoid overflow even for malformed or extreme input.
    long rounded = (side * (long) cap + longest / 2L) / longest;
    return Math.max(1, (int) rounded);
  }
}
