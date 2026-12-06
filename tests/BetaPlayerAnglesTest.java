package dev.kotoba.launcher;

public final class BetaPlayerAnglesTest {
  public static void main(String[] args) {
    check(179, -179, 2);
    check(-179, 179, -2);
    check(0, 18, 18);
    check(18, 0, -18);
    check(0, 0, 0);
    check(-170, 160, -30);
    checkLayout(360, 720, 272, 304, false); // compact portrait
    checkLayout(720, 360, 272, 304, true);  // same frame and wheel in landscape
    checkLayout(640, 304, 272, 304, true);  // short safe viewport, after top/bottom insets
    checkLayout(568, 290, 272, 272, true);  // older/narrow landscape, no surface overflow
    checkLayout(282, 480, 266, 266, false); // split/narrow portrait
    checkLayout(420, 360, 272, 304, false); // too narrow for two panes; use vertical scroll
    checkLayout(320, 160, 144, 304, false); // very short safe viewport
    System.out.println("Beta player wheel wraps angles and keeps its screen dimensions independent of the menu.");
  }

  private static void checkLayout(int width, int height, int wantFace, int wantGlass, boolean wantWide) {
    int face = BetaPlayerView.faceSize(Math.min(width, height), 8);
    int inner = Math.max(0, width - 16);
    int wheel = Math.min(inner, Math.max(180, face));
    boolean wide = BetaPlayerView.horizontalFace(width, height, wheel, 8, 8);
    int glass = Math.min(BetaPlayerView.glassWidth(inner), inner - (wide ? wheel + 8 : 0));
    if (face != wantFace || glass != wantGlass || wide != wantWide)
      throw new AssertionError(width + "×" + height + " -> " + face + ", " + glass + ", " + wide);
  }

  private static void check(int from, int to, int expected) {
    double actual = Math.toDegrees(BetaPlayerView.wrappedDelta(Math.toRadians(to - from)));
    if (Math.abs(actual - expected) > .0001d) throw new AssertionError(actual + " vs " + expected);
  }
}
