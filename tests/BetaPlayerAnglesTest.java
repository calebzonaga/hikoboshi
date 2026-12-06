package dev.kotoba.launcher;

public final class BetaPlayerAnglesTest {
  public static void main(String[] args) {
    check(179, -179, 2);
    check(-179, 179, -2);
    check(0, 18, 18);
    check(18, 0, -18);
    check(0, 0, 0);
    check(-170, 160, -30);
    checkLayout(360, 720, 184, 348, false);
    checkLayout(720, 360, 184, 348, true);
    checkLayout(412, 820, 184, 400, false);
    checkLayout(820, 412, 184, 400, true);
    checkLayout(500, 840, 184, 420, false);
    checkLayout(840, 500, 184, 420, true);
    checkLayout(640, 304, 140, 292, true);
    checkLayout(568, 290, 126, 278, true);
    checkLayout(282, 480, 184, 270, false);
    checkLayout(420, 360, 184, 348, false); // constrained landscape stacks, but retains the LCD size
    checkLayout(320, 160, 184, 148, false);
    System.out.println("Beta player wheel wraps angles and the independent display fits both orientations.");
  }

  private static void checkLayout(int width, int height, int wantWheel, int wantGlass, boolean wantWide) {
    int display = BetaPlayerView.displaySize(Math.min(width, height), 6);
    int inner = Math.max(0, width - 12);
    boolean wide = BetaPlayerView.horizontalFace(width, height, display);
    int wheel = BetaPlayerView.wheelSize(inner - (wide ? display + 8 : 0), height, wide);
    if (wheel != wantWheel || display != wantGlass || wide != wantWide)
      throw new AssertionError(width + "×" + height + " -> " + wheel + ", " + display + ", " + wide);
    if (wide && (wheel + 144 + 8 > height - 12 || width - 12 - display - 8 < 152))
      throw new AssertionError("Landscape controls don't fit alongside the display");
  }

  private static void check(int from, int to, int expected) {
    double actual = Math.toDegrees(BetaPlayerView.wrappedDelta(Math.toRadians(to - from)));
    if (Math.abs(actual - expected) > .0001d) throw new AssertionError(actual + " vs " + expected);
  }
}
