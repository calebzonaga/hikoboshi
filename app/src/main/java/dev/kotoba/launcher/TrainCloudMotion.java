package dev.kotoba.launcher;

/** Slow pixel-grid parallax, independent of the scenery's Express gearing. */
final class TrainCloudMotion {
  static final int STEP_MS = 176;

  private TrainCloudMotion() {}

  static long cycleMs(int pixelLoop) {
    return (long) pixelLoop * STEP_MS;
  }

  static int offset(long elapsed, int base, int pixelLoop) {
    return (int) Math.floorMod(elapsed / STEP_MS + base, (long) pixelLoop);
  }
}
