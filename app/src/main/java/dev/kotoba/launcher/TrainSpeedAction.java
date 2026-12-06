package dev.kotoba.launcher;

/** Shared train-speed response for a finger shortcut and the explicit accessibility action. */
final class TrainSpeedAction {
  private static final String EXPRESS_RATE = TrainMotionClock.EXPRESS_MULTIPLIER + "×";

  private TrainSpeedAction() {}

  static boolean nextExpress(boolean express, boolean staticMode) {
    return staticMode || !express;
  }

  static String label(boolean express, boolean staticMode) {
    if (staticMode) return "特急で列車を表示 · Show train at Express speed (" + EXPRESS_RATE + ")";
    return express ? "通常速度に戻す · Return to normal speed (1×)"
        : "特急に切り替える · Switch to Express speed (" + EXPRESS_RATE + ")";
  }

  static String description(boolean express, boolean staticMode) {
    if (staticMode) return "テレビの砂嵐 · TV static. Tap to show the train.";
    return express ? "特急列車 · Express train (" + EXPRESS_RATE + "). Tap to show TV static."
        : "列車 · Train scenery at normal speed (1×). Tap to show TV static.";
  }
}
