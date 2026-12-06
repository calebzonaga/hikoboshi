package dev.kotoba.launcher;

public final class BetaPlayerAnglesTest {
  public static void main(String[] args) {
    check(179, -179, 2);
    check(-179, 179, -2);
    check(0, 18, 18);
    check(18, 0, -18);
    check(0, 0, 0);
    check(-170, 160, -30);
    System.out.println("Beta player wheel wraps angle changes in both directions.");
  }

  private static void check(int from, int to, int expected) {
    double actual = Math.toDegrees(BetaPlayerView.wrappedDelta(Math.toRadians(to - from)));
    if (Math.abs(actual - expected) > .0001d) throw new AssertionError(actual + " vs " + expected);
  }
}
