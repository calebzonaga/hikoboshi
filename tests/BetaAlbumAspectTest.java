package dev.kotoba.launcher;

final class BetaAlbumAspectTest {
  public static void main(String[] args) {
    fit(1600, 1600, 274, 187, 187, 187);
    fit(1800, 1200, 274, 187, 274, 183);
    fit(1000, 1500, 274, 187, 125, 187);
    fit(2300, 1000, 80, 36, 80, 35);
    fit(10, 6, 240, 0, 0, 0);
    fit(0, 0, 240, 160, 0, 0);
    checkStrip(330, 395, 1f, 32);
    checkStrip(260, 233, 1f, 23);
    checkStrip(234, 215, 1f, 0);
    checkStrip(256, 260, 1.3f, 0);
    if (BetaAlbumAspect.scenicRailWidth(104, true) != 104
        || BetaAlbumAspect.scenicRailWidth(188, true) != 176
        || BetaAlbumAspect.scenicRailWidth(288, false) != 196
        || BetaAlbumAspect.scenicRailWidth(50, false) != 0)
      throw new AssertionError("scenery must fit within its track metadata lane");
    int narrowTrack = 188 - 24;
    int tightLane = BetaAlbumAspect.scenicLaneWidth(narrowTrack,
        BetaAlbumAspect.wideArtworkWidth(narrowTrack, 242), 8);
    if (tightLane != 58 || BetaAlbumAspect.scenicRailWidth(tightLane, true) != 0)
      throw new AssertionError("rail must not leave a gap when the artwork uses most of the lane");
    if (BetaAlbumAspect.scenicRailHeight(true, 285, 184, 1f) != 22
        || BetaAlbumAspect.scenicRailHeight(true, 240, 154, 1f) != 0
        || BetaAlbumAspect.scenicRailHeight(true, 285, 184, 1.4f) != 0
        || BetaAlbumAspect.scenicRailHeight(false, 330, 395, 1f) != 28)
      throw new AssertionError("scenery must yield to playback content in cramped layouts");
    System.out.println("Portrait album fits square, wide and tall artwork without crop or stretch.");
  }

  private static void checkStrip(int width, int height, float fontScale, int expected) {
    int got = BetaAlbumAspect.portraitTrainHeight(width, height, fontScale);
    if (got != expected) throw new AssertionError("train strip " + got + " expected " + expected);
  }

  private static void fit(int width, int height, int maxW, int maxH, int expectedW, int expectedH) {
    double scale = BetaAlbumAspect.fitScale(width, height, maxW, maxH);
    if (Math.round(scale * width) != expectedW || Math.round(scale * height) != expectedH)
      throw new AssertionError("Incorrect portrait fit for " + width + "x" + height);
  }
}
