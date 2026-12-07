package dev.kotoba.launcher;

public final class BetaPlayerSheetMotionTest {
  public static void main(String[] args) {
    eq(116, BetaPlayerSheetMotion.durationMs(false));
    eq(96, BetaPlayerSheetMotion.durationMs(true));
    eq(780, BetaPlayerSheetMotion.translationY(780, 0f));
    eq(390, BetaPlayerSheetMotion.translationY(780, .5f));
    eq(0, BetaPlayerSheetMotion.translationY(780, 1f));
    eq(360, BetaPlayerSheetMotion.translationY(360, 0f));
    eq(90, BetaPlayerSheetMotion.translationY(360, .75f));
    eq(0, BetaPlayerSheetMotion.translationY(360, 1.5f));
    eq(360, BetaPlayerSheetMotion.translationY(360, Float.NaN));
    eq(0, BetaPlayerSheetMotion.translationY(-1, .5f));
    checkCoverage(true, false, false, 1f, 0f);  // fully presented, including restore
    checkCoverage(false, false, false, 0f, 0f); // waiting for first pre-draw
    checkCoverage(false, false, false, .75f, 0f);
    checkCoverage(false, false, true, 1f, 0f);  // terminal frame before animator completion
    checkCoverage(false, false, true, 1f, 260f);
    checkCoverage(false, false, false, 1f, 260f);
    checkCoverage(false, true, false, 1f, 0f);  // resume before first exit frame
    checkCoverage(false, true, true, 1f, 260f);
    System.out.println("Player sheet comes from the measured bottom edge in both orientations.");
  }

  private static void checkCoverage(boolean expected, boolean closing, boolean moving,
      float alpha, float translationY) {
    if (expected != BetaPlayerSheetMotion.coversDock(closing, moving, alpha, translationY))
      throw new AssertionError("Incorrect dock coverage");
  }

  private static void eq(float want, float actual) {
    if (want != actual) throw new AssertionError(want + " != " + actual);
  }
}
