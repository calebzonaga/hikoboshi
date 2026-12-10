package dev.kotoba.launcher;

/** Classifies a key-relative gesture, using the same coordinate system in either hand mode. */
final class KanaFlickMotion {
  private KanaFlickMotion() {}

  static KanaFlick.Direction direction(float dx, float dy, float threshold) {
    if (!Float.isFinite(dx) || !Float.isFinite(dy) || !(threshold > 0f)
        || !Float.isFinite(threshold)) return null;
    float x = Math.abs(dx);
    float y = Math.abs(dy);
    if (Math.max(x, y) < threshold) return KanaFlick.Direction.CENTER;
    if (x >= y) return dx > 0 ? KanaFlick.Direction.RIGHT : KanaFlick.Direction.LEFT;
    return dy > 0 ? KanaFlick.Direction.DOWN : KanaFlick.Direction.UP;
  }

  static KanaFlick.Direction finish(float dx, float dy, float threshold, boolean movedAway) {
    KanaFlick.Direction choice = direction(dx, dy, threshold);
    return choice == KanaFlick.Direction.CENTER && movedAway ? null : choice;
  }
}
