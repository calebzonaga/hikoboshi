package dev.kotoba.launcher;

/** Shared join for the pixelated played track / waveform and unplayed rail. */
final class PixelSeekRail {
  private PixelSeekRail() {}

  static float playedLength(float span, float fraction, int step) {
    if (span <= 0 || fraction <= 0) return 0f;
    if (fraction >= 1) return span;
    int grid = Math.max(1, step);
    return Math.min(span, Math.round(span * fraction / grid) * (float) grid);
  }
}
