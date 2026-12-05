package dev.kotoba.launcher;

/** Display-only battery gauge. It never changes the device charge target or raw capacity. */
final class BatteryDisplayScale {
  static final String PREF = "battery80Full";
  static final int UNKNOWN = -1;
  private static final int FULL_AT = 80;

  private BatteryDisplayScale() {}

  static int displayedPercent(int actual, boolean capMode) {
    if (actual < 0 || actual > 100) return UNKNOWN;
    return capMode ? Math.min(100, (actual * 100 + FULL_AT / 2) / FULL_AT) : actual;
  }

  static String description(int actual, boolean capMode) {
    int display = displayedPercent(actual, capMode);
    if (display == UNKNOWN) return "Battery level unavailable";
    return capMode ? "Battery " + display + "% on the 80% scale; actual charge " + actual + "%"
        : "Battery " + actual + "%";
  }
}
