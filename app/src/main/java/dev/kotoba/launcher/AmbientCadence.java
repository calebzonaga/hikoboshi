package dev.kotoba.launcher;

/** Shared wall-independent deadlines for decorative effects, independent of display refresh. */
final class AmbientCadence {
  static final long FRAME_MS = 33L;
  private AmbientCadence() {}

  static long delayUntilNextFrame(long uptimeMillis) {
    return delayUntilNextFrame(uptimeMillis, 1);
  }

  /** Slower effects use a subset of the same deadlines, not their own offset wakeups. */
  static long delayUntilNextFrame(long uptimeMillis, int stride) {
    long interval = FRAME_MS * Math.max(1, stride);
    return untilBoundary(uptimeMillis, interval);
  }

  /** Bounds the maximum visible displacement of the quantized wave. */
  static boolean pixelWaveCanMove(float width, int pixel, float amplitude) {
    if (pixel <= 0 || amplitude <= 0f) return false;
    float neck = width - 2f * pixel;
    if (neck <= pixel) return false; // No interior pixel column; the path is flat.
    float maxTaper = Math.min(1f, neck / (4f * pixel));
    return amplitude * maxTaper >= .5f * pixel;
  }

  private static long untilBoundary(long uptimeMillis, long interval) {
    return interval - Math.floorMod(uptimeMillis, interval);
  }
}
