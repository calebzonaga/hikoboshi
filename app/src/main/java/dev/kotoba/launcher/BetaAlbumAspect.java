package dev.kotoba.launcher;

/** Aspect-preserving fit into the part of the portrait readout left by text and progress. */
final class BetaAlbumAspect {
  private BetaAlbumAspect() {}

  static int portraitTrainHeight(int width, int height, float fontScale) {
    int room = height - 210 - Math.round(Math.max(0f, fontScale - 1f) * 112f);
    return width < 120 || room < 20 ? 0 : Math.min(32, room);
  }

  static int wideArtworkWidth(int trackWidth, int albumLimit) {
    return Math.min(albumLimit, Math.max(0, trackWidth) * 3 / 5);
  }

  static int scenicLaneWidth(int trackWidth, int albumWidth, int textPadding) {
    return Math.max(0, trackWidth - albumWidth - textPadding);
  }

  static int scenicRailWidth(int available, boolean landscape) {
    return available < 68 ? 0 : Math.min(available, landscape ? 176 : 196);
  }

  static int scenicRailHeight(boolean landscape, int width, int height, float fontScale) {
    if (!landscape) return Math.min(28, portraitTrainHeight(width, height, fontScale));
    int textReserve = 140 + Math.round(Math.max(0f, fontScale - 1f) * 84f);
    int room = height - textReserve;
    return room < 18 ? 0 : Math.min(22, room);
  }

  static double fitScale(int sourceWidth, int sourceHeight, int availableWidth, int availableHeight) {
    if (sourceWidth <= 0 || sourceHeight <= 0 || availableWidth <= 0 || availableHeight <= 0) return 0d;
    return Math.min((double) availableWidth / sourceWidth, (double) availableHeight / sourceHeight);
  }
}
