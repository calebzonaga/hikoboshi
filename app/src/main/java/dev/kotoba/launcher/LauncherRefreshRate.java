package dev.kotoba.launcher;

/** Request fast refresh for active input and return control to Android during idle. */
final class LauncherRefreshRate {
  static final long INPUT_GRACE_MS = 2_000L;

  private LauncherRefreshRate() {}

  static long extendInput(long uptime) { return uptime + INPUT_GRACE_MS; }

  static long remaining(long uptime, long deadline) {
    return Math.max(0L, deadline - uptime);
  }

  static boolean requestFast(boolean visible, boolean focused, boolean visibleMotion,
      long uptime, long deadline) {
    return visible && (visibleMotion || focused && remaining(uptime, deadline) > 0);
  }

  static float includeMode(float best, int width, int height, int modeWidth, int modeHeight,
      float hz) {
    return width == modeWidth && height == modeHeight && Float.isFinite(hz) && hz > 0
        ? Math.max(best, hz) : best;
  }
}
