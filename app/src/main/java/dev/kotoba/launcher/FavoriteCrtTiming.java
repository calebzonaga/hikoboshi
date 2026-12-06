package dev.kotoba.launcher;

/** A short animated scan band separated by a long, randomized no-work interval. */
final class FavoriteCrtTiming {
  static final int MIN_REST_MS = 7_500;
  static final int REST_CHOICES = 6_001;
  static final int STEP_MS = 64;
  static final int STEPS = 7;
  static final int BURST_MS = STEP_MS * STEPS;
  private static final int[] LIGHT = {5, 13, 21, 15, 17, 10, 4};
  private static final int[] DARK = {6, 19, 27, 23, 25, 15, 5};

  private FavoriteCrtTiming() {}

  static int rest(int randomChoice) { return MIN_REST_MS + randomChoice; }

  static int step(long elapsed) {
    return elapsed < 0 || elapsed >= BURST_MS ? -1 : (int) (elapsed / STEP_MS);
  }

  static int next(long elapsed) {
    return STEP_MS - (int) (elapsed % STEP_MS);
  }

  static int light(int step) { return LIGHT[step]; }
  static int dark(int step) { return DARK[step]; }
}
