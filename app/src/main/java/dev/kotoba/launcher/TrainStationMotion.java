package dev.kotoba.launcher;

/** One platform exchange: accelerate out, let the track clear, then brake into the berth. */
final class TrainStationMotion {
  static final int DEPART_MS = 320, GAP_MS = 88, ARRIVE_MS = 420;
  static final int TOTAL_MS = DEPART_MS + GAP_MS + ARRIVE_MS;
  static final int EMPTY = 0, DEPARTING = 1, ARRIVING = 2;

  private TrainStationMotion() {}

  static int phase(int elapsed) {
    if (elapsed < DEPART_MS) return DEPARTING;
    if (elapsed < DEPART_MS + GAP_MS) return EMPTY;
    return ARRIVING;
  }

  static int x(int platformWidth, int trainWidth, int elapsed) {
    float berth = (platformWidth - trainWidth) / 2f;
    if (phase(elapsed) == DEPARTING) {
      float t = Math.max(0f, elapsed / (float) DEPART_MS);
      return Math.round(berth + (platformWidth + 2 - berth) * t * t);
    }
    if (phase(elapsed) == EMPTY) return platformWidth + 2;
    float t = Math.min(1f, (elapsed - DEPART_MS - GAP_MS) / (float) ARRIVE_MS);
    float inverse = 1f - t;
    return Math.round(berth - (berth + trainWidth + 2) * inverse * inverse * inverse);
  }

  static boolean needsChange(TrainRoster.Model shown, TrainRoster.Model wanted) {
    return shown != wanted;
  }
}
