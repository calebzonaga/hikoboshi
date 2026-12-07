package dev.kotoba.launcher;

/** Distance from the measured bottom edge, without changing the sheet's layout size. */
final class BetaPlayerSheetMotion {
  private BetaPlayerSheetMotion() {}

  static long durationMs(boolean landscape) { return landscape ? 96L : 116L; }

  /** The moving or hidden sheet does not fully occlude the dock. */
  static boolean coversDock(boolean closing, boolean transitioning, float alpha, float translationY) {
    return !closing && !transitioning && alpha == 1f && translationY == 0f;
  }

  static float translationY(int height, float openness) {
    float value = Float.isFinite(openness) ? Math.max(0f, Math.min(1f, openness)) : 0f;
    return Math.max(0, height) * (1f - value);
  }
}
