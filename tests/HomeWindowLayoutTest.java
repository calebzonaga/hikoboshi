package dev.kotoba.launcher;

public final class HomeWindowLayoutTest {
  public static void main(String[] args) {
    check(HomeWindowLayout.compact(568) && !HomeWindowLayout.spread(320, 568), "compact phone");
    check(!HomeWindowLayout.compact(780) && !HomeWindowLayout.spread(360, 780), "A16");
    check(!HomeWindowLayout.spread(412, 915), "tall phone");
    check(HomeWindowLayout.spread(640, 360) && HomeWindowLayout.shortWide(640, 360), "landscape");
    check(HomeWindowLayout.spread(800, 1100) && !HomeWindowLayout.shortWide(800, 1100), "large tablet");
    check(!HomeWindowLayout.spread(500, 450) && !HomeWindowLayout.shortWide(500, 450), "narrow split");
    check(HomeWindowLayout.maxHomeWidth(800, 1100) > HomeWindowLayout.maxHomeWidth(600, 960),
        "spread retains more of the measured width");
  }

  private static void check(boolean value, String label) {
    if (!value) throw new AssertionError(label);
  }
}
