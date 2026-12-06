package dev.kotoba.launcher;

public final class PixelSeekRailTest {
  public static void main(String[] args) {
    equal(0, PixelSeekRail.playedLength(103, 0, 4));
    equal(52, PixelSeekRail.playedLength(103, .5f, 4));
    equal(103, PixelSeekRail.playedLength(103, 1f, 4));
    equal(3, PixelSeekRail.playedLength(3, .99f, 4));
    equal(0, PixelSeekRail.playedLength(-4, .7f, 4));
    for (int step : new int[] {1, 2, 3, 4, 6}) {
      float previous = 0;
      for (int i = 0; i <= 1000; i++) {
        float next = PixelSeekRail.playedLength(307, i / 1000f, step);
        if (next < previous || next < 0 || next > 307 || (next < 307 && next % step != 0))
          throw new AssertionError("Unbounded or non-pixel seek join");
        previous = next;
      }
    }
    System.out.println("Pixel seek rail keeps a single bounded join at 0%, mid-track and completion.");
  }

  private static void equal(float expected, float actual) {
    if (expected != actual) throw new AssertionError("expected " + expected + ", got " + actual);
  }
}
