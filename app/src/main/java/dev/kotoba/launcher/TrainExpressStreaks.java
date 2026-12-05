package dev.kotoba.launcher;

/** A short, stepped pixel effect. The existing train frame clock supplies all ticks. */
final class TrainExpressStreaks {
  static final int COUNT = 6;
  static final int STEP_MS = 44;
  private static final int STEPS = 15;
  private static final int[] ORIGIN = {43, 31, 48, 33, 18, 39};
  private static final int[] ROW = {3, 6, 15, 1, 14, 17};

  private TrainExpressStreaks() {}

  static int step(long started, long now) {
    if (started < 0 || now < started) return -1;
    long age = now - started;
    return age < (long) STEP_MS * STEPS ? (int) (age / STEP_MS) : -1;
  }

  static int x(int index, int step, int trainX, int trainWidth) {
    return trainX + trainWidth * ORIGIN[index] / 65 - step * (2 + index % 3);
  }

  static int y(int index, int trainY, int trainHeight) {
    return trainY + trainHeight * ROW[index] / 18 - (index < 2 ? 4 : 2);
  }

  static int length(int index, int step) {
    return 3 + index % 3 + Math.min(step, 5) / 2;
  }

  static int alpha(int index, int step) {
    if (step < 0 || step >= STEPS || step < index % 3) return 0;
    return (STEPS - step) * (index % 2 == 0 ? 177 : 130) / STEPS;
  }
}
