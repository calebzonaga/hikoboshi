package dev.kotoba.launcher;

/** Size for a nearest-neighbor album-cover thumbnail, independent of Android. */
final class PixelCoverSize {
  private static final int LONGEST_SIDE = 28;

  private PixelCoverSize() {}

  static int width(int width, int height) {
    return fit(Math.max(1, width), Math.max(1, height));
  }

  static int height(int width, int height) {
    return fit(Math.max(1, height), Math.max(1, width));
  }

  private static int fit(int side, int otherSide) {
    int longest = Math.max(side, otherSide);
    if (longest <= LONGEST_SIDE) return side;
    // Long intermediate products avoid overflow even for malformed or extreme input.
    long rounded = (side * (long) LONGEST_SIDE + longest / 2L) / longest;
    return Math.max(1, (int) rounded);
  }
}
