package dev.kotoba.launcher;

/** Slow pixel-grid parallax, independent of the scenery's Express gearing. */
final class TrainCloudMotion {
  static final int STEP_MS = 176;
  static final int PERIOD = 600;
  static final int CLEAR_COUNT = 6, WEATHER_COUNT = 21;

  private TrainCloudMotion() {}

  static int startingOffset(boolean tokyo) {
    // Keep the same horizon phase when the scene becomes a compact Home card or wide player strip.
    return tokyo ? 114 : 62;
  }

  static int clearX(int cloud) { return grid(56 + 158 * cloud); }
  static int clearY(int cloud) { return grid(9 + (56 + 158 * cloud) % 7); }

  static int weatherX(int cloud) { return 4 + cloud * PERIOD / WEATHER_COUNT; }
  static int weatherY(int cloud) { return 4 + cloud * 5 % 7; }

  /** Original 64-unit art on the train's 40-pixel source grid. */
  static int grid(int original) { return (original * 5 + 4) / 8; }

  static long cycleMs(int pixelLoop) {
    return (long) pixelLoop * STEP_MS;
  }

  static int offset(long elapsed, int base, int pixelLoop) {
    return (int) Math.floorMod(elapsed / STEP_MS + base, (long) pixelLoop);
  }
}
