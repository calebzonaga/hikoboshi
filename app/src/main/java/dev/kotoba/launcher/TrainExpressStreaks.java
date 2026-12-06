package dev.kotoba.launcher;

/** Steady, staggered wind in the pixel scene, sampled by the existing train clock. */
final class TrainExpressStreaks {
  static final int COUNT = 5;
  static final int STEP_MS = 44;
  private static final int STEPS = 32;
  private static final int[] OFFSET = {0, 19, 9, 24, 14};
  private static final int[] ROW = {-9, -5, -2, 2, 6};
  private static final int[] STRENGTH = {196, 168, 187, 151, 141};

  private TrainExpressStreaks() {}

  static int step(boolean express, boolean moving, long travelPosition) {
    if (!express || !moving || travelPosition < 0) return -1;
    return (int) ((travelPosition / (STEP_MS * TrainMotionClock.EXPRESS_MULTIPLIER)) % STEPS);
  }

  private static int phase(int index, int step) {
    return (step + OFFSET[index]) % STEPS;
  }

  static int x(int index, int step, int paneWidth) {
    int reach = length(index, paneWidth) + 4;
    return paneWidth - phase(index, step) * (paneWidth + reach) / (STEPS - 1);
  }

  static int y(int index, int trainY) {
    return Math.max(1, trainY + ROW[index]);
  }

  static int length(int index, int paneWidth) {
    return Math.max(7, Math.min(15, paneWidth / 7)) - (index % 3);
  }

  static int alpha(int index, int step) {
    if (step < 0) return 0;
    int phase = phase(index, step);
    // Fade just at the clipped ends, while other lanes remain visible.
    int fade = Math.min(4, Math.min(phase, STEPS - 1 - phase));
    return STRENGTH[index] * fade / 4;
  }
}
