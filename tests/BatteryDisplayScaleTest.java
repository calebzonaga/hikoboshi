package dev.kotoba.launcher;

final class BatteryDisplayScaleTest {
  public static void main(String[] args) {
    for (int bad : new int[] {Integer.MIN_VALUE, -1, 101, Integer.MAX_VALUE}) {
      expect(-1, BatteryDisplayScale.displayedPercent(bad, true));
      expect(-1, BatteryDisplayScale.displayedPercent(bad, false));
    }
    int prior = -1;
    for (int actual = 0; actual <= 100; actual++) {
      expect(actual, BatteryDisplayScale.displayedPercent(actual, false));
      int scaled = BatteryDisplayScale.displayedPercent(actual, true);
      expect(Math.min(100, Math.round(actual * 1.25f)), scaled);
      if (scaled < prior || (scaled == 100) != (actual >= 80))
        throw new AssertionError("Scale endpoint or monotonicity at " + actual);
      prior = scaled;
    }
    expect(50, BatteryDisplayScale.displayedPercent(40, true));
    expect(99, BatteryDisplayScale.displayedPercent(79, true));
    if (!BatteryDisplayScale.description(40, true).contains("50%")
        || !BatteryDisplayScale.description(40, true).contains("actual charge 40%")
        || !BatteryDisplayScale.description(-1, true).contains("unavailable"))
      throw new AssertionError("Battery accessibility description");
    System.out.println("Battery scale: actual, rounded 80%-full, capped, unknown, accessibility checks passed.");
  }

  private static void expect(int expected, int actual) {
    if (expected != actual) throw new AssertionError("Expected " + expected + "; got " + actual);
  }
}
