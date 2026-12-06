package dev.kotoba.launcher;

public final class BetaPlayerSheetMotionTest {
  public static void main(String[] args) {
    eq(780, BetaPlayerSheetMotion.translationY(780, 0f));
    eq(390, BetaPlayerSheetMotion.translationY(780, .5f));
    eq(0, BetaPlayerSheetMotion.translationY(780, 1f));
    eq(360, BetaPlayerSheetMotion.translationY(360, 0f));
    eq(90, BetaPlayerSheetMotion.translationY(360, .75f));
    eq(0, BetaPlayerSheetMotion.translationY(360, 1.5f));
    eq(360, BetaPlayerSheetMotion.translationY(360, Float.NaN));
    eq(0, BetaPlayerSheetMotion.translationY(-1, .5f));
    System.out.println("Player sheet comes from the measured bottom edge in both orientations.");
  }

  private static void eq(float want, float actual) {
    if (want != actual) throw new AssertionError(want + " != " + actual);
  }
}
