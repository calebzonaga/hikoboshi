package dev.kotoba.launcher;

/** Distance from the measured bottom edge, without changing the sheet's layout size. */
final class BetaPlayerSheetMotion {
  private BetaPlayerSheetMotion() {}

  static float translationY(int height, float openness) {
    float value = Float.isFinite(openness) ? Math.max(0f, Math.min(1f, openness)) : 0f;
    return Math.max(0, height) * (1f - value);
  }
}
