package dev.kotoba.launcher;

/** The normal Examine shortcut does not override extended system hold timings. */
final class ExamineHoldTiming {
  private ExamineHoldTiming() {}

  static int delay(int platformDelay) {
    if (platformDelay <= 350 || platformDelay > 500) return platformDelay;
    // Half the previous launcher delay, rounded up to a whole millisecond.
    return (Math.max(350, platformDelay - 70) + 1) / 2;
  }

  static boolean outsideSlop(float startX, float startY, float x, float y, int slop) {
    float dx = x - startX, dy = y - startY;
    return dx * dx + dy * dy > (float) slop * slop;
  }

  static boolean abandonsTouch(boolean extraPointer, boolean moving, float startX, float startY,
      float x, float y, int slop) {
    return extraPointer || (moving && outsideSlop(startX, startY, x, y, slop));
  }
}
