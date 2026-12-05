package dev.kotoba.launcher;

public final class LauncherRefreshRateTest {
  public static void main(String[] args) {
    check(90f, rate(60, 90, 60), "A16 supported 90 Hz");
    check(60f, rate(60), "60 Hz fallback");
    check(120f, rate(120, 90, 60), "higher native rate");
    check(89.999f, rate(60, 89.999f), "exact panel refresh rate");
    check(0f, rate(), "no display preference without modes");
    check(0f, rate(Float.NaN, Float.POSITIVE_INFINITY, 0, -60), "ignore malformed rates");
    check(90f, LauncherRefreshRate.includeMode(90, 1080, 2340, 720, 1560, 120),
        "no resolution downgrade");
    check(60f, LauncherRefreshRate.includeMode(60, 1080, 2340, 1080, 2160, 90),
        "also match height");
    long first = LauncherRefreshRate.extendInput(100);
    if (!LauncherRefreshRate.requestFast(true, true, false, 100, first)
        || !LauncherRefreshRate.requestFast(true, true, false, first - 1, first)
        || LauncherRefreshRate.requestFast(true, true, false, first, first)
        || LauncherRefreshRate.requestFast(true, false, false, 100, first)
        || LauncherRefreshRate.requestFast(false, true, false, 100, first)
        || LauncherRefreshRate.requestFast(true, true, false, 100, 0))
      throw new AssertionError("Expected fast mode only during focused input and its tail");
    long next = LauncherRefreshRate.extendInput(first - 1);
    if (LauncherRefreshRate.remaining(first, next) != LauncherRefreshRate.INPUT_GRACE_MS - 1
        || LauncherRefreshRate.remaining(next + 1, next) != 0)
      throw new AssertionError("Continuous input didn't extend the same lease");
    if (!LauncherRefreshRate.requestFast(true, false, true, next + 1, next)
        || LauncherRefreshRate.requestFast(false, true, true, 100, first))
      throw new AssertionError("Visible motion needs a steady refresh preference, never off screen");
    System.out.println("18 launcher refresh rate, motion and passive-idle checks passed");
  }

  private static float rate(float... modes) {
    float best = 0;
    for (float hz : modes) best = LauncherRefreshRate.includeMode(best, 1080, 2340, 1080, 2340, hz);
    return best;
  }

  private static void check(float expected, float actual, String label) {
    if (Float.compare(expected, actual) != 0) throw new AssertionError(label + ": " + actual);
  }
}
