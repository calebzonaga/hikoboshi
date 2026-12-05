package dev.kotoba.launcher;

/** A quiet, one-time Search hint. Gesture discovery and showing the hint both opt out. */
final class SearchGestureTip {
  static final String HANDLED = "searchGestureTipHandled";
  static final long QUIET_MS = 1800L;
  static final String GESTURES =
      "Swipe down from the middle of Home to find apps, settings, and words. "
      + "Swipe up from the Search heading to close it, or use Back.";
  static final String ACCESSIBLE_SEARCH =
      "With TalkBack, focus 彦星 on Home, choose its Search action, and use Back to close.";

  private SearchGestureTip() {}

  static boolean shouldOffer(boolean handled, boolean homeReady, boolean touchExploration) {
    return !handled && homeReady && !touchExploration;
  }
}
