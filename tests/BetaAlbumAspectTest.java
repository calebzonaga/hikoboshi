package dev.kotoba.launcher;

final class BetaAlbumAspectTest {
  public static void main(String[] args) {
    fit(1600, 1600, 274, 187, 187, 187);
    fit(1800, 1200, 274, 187, 274, 183);
    fit(1000, 1500, 274, 187, 125, 187);
    fit(2300, 1000, 80, 36, 80, 35);
    fit(10, 6, 240, 0, 0, 0);
    fit(0, 0, 240, 160, 0, 0);
    checkStrip(395, 250, 24);
    checkStrip(280, 240, 15);
    checkStrip(280, 270, 0);
    checkStrip(220, 220, 0);
    System.out.println("Portrait album fits square, wide and tall artwork without crop or stretch.");
  }

  private static void checkStrip(int pane, int art, int expected) {
    int got = BetaAlbumAspect.trainStripHeight(pane, art, 5, 13, 24);
    if (got != expected) throw new AssertionError("train strip " + got + " expected " + expected);
  }

  private static void fit(int width, int height, int maxW, int maxH, int expectedW, int expectedH) {
    double scale = BetaAlbumAspect.fitScale(width, height, maxW, maxH);
    if (Math.round(scale * width) != expectedW || Math.round(scale * height) != expectedH)
      throw new AssertionError("Incorrect portrait fit for " + width + "x" + height);
  }
}
