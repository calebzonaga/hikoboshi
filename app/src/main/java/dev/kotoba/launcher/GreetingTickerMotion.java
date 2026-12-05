package dev.kotoba.launcher;

/** Geometry for a leftward pass: entirely out at the left, then entirely in from the right. */
final class GreetingTickerMotion {
  static final long DWELL_MS = 2800;
  static final float PIXELS_PER_DP_SECOND = 54f;

  private GreetingTickerMotion() {}

  static int position(int traveled, int lineWidth, int viewportWidth) {
    if (traveled <= lineWidth) return traveled;
    return Math.min(0, traveled - lineWidth - viewportWidth);
  }

  static long durationMs(int lineWidth, int viewportWidth, float density) {
    return Math.max(1L, Math.round((lineWidth + (double) viewportWidth)
        * 1000d / (Math.max(.1f, density) * PIXELS_PER_DP_SECOND)));
  }
}
