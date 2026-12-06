package dev.kotoba.launcher;

/** Aspect-preserving fit into the part of the portrait readout left by text and progress. */
final class BetaAlbumAspect {
  private BetaAlbumAspect() {}

  static int trainStripHeight(int paneHeight, int artHeight, int gap, int minimum, int cap) {
    int room = Math.max(0, (paneHeight - artHeight) / 2 - gap);
    return room < minimum ? 0 : Math.min(room, cap);
  }

  static double fitScale(int sourceWidth, int sourceHeight, int availableWidth, int availableHeight) {
    if (sourceWidth <= 0 || sourceHeight <= 0 || availableWidth <= 0 || availableHeight <= 0) return 0d;
    return Math.min((double) availableWidth / sourceWidth, (double) availableHeight / sourceHeight);
  }
}
