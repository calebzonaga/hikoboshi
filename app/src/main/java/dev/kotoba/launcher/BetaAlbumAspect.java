package dev.kotoba.launcher;

/** Aspect-preserving fit into the part of the portrait readout left by text and progress. */
final class BetaAlbumAspect {
  private BetaAlbumAspect() {}

  static int portraitTrainHeight(int width, int height, float fontScale) {
    int room = height - 210 - Math.round(Math.max(0f, fontScale - 1f) * 112f);
    return width < 120 || room < 20 ? 0 : Math.min(32, room);
  }

  static double fitScale(int sourceWidth, int sourceHeight, int availableWidth, int availableHeight) {
    if (sourceWidth <= 0 || sourceHeight <= 0 || availableWidth <= 0 || availableHeight <= 0) return 0d;
    return Math.min((double) availableWidth / sourceWidth, (double) availableHeight / sourceHeight);
  }
}
