package dev.kotoba.launcher;

/** Coalesces synchronous feedback for one action, not for a window of elapsed time. */
final class ActionFeedback {
  /** One short cue per meaningful wheel step, with no timer or trailing burst. */
  static final class Detents {
    // Matches the existing light TAP motor throttle so a fast wheel stays crisp.
    private static final long GAP_MS = 65;
    private long last = -1L;

    boolean allows(boolean changed, long now) {
      if (!changed || (last >= 0 && now >= last && now - last < GAP_MS)) return false;
      last = now;
      return true;
    }
  }

  static final class Cues {
    final String sound, haptic;
    Cues(String sound, String haptic) {
      this.sound = sound;
      this.haptic = haptic;
    }
  }

  private int depth;
  private String fallback, sound, haptic;
  private boolean audioHandled;

  void begin(String cue) {
    if (depth++ == 0) {
      fallback = sound = haptic = null;
      audioHandled = false;
    }
    fallback = preferred(fallback, cue, true);
  }

  /** Returns false outside a press so independent asynchronous results play immediately. */
  boolean captureSound(String cue) {
    if (depth == 0) return false;
    sound = preferred(sound, cue, true);
    haptic = preferred(haptic, cue, false);
    return true;
  }

  boolean captureHaptic(String cue) {
    if (depth == 0) return false;
    haptic = preferred(haptic, cue, false);
    return true;
  }

  /** The sound settings preview intentionally performs and checks its own direct audio request. */
  void audioHandledDirectly() {
    if (depth > 0) audioHandled = true;
  }

  Cues finish() {
    if (depth == 0 || --depth != 0) return null;
    return new Cues(audioHandled ? null : sound == null ? fallback : sound,
        haptic == null ? fallback : haptic);
  }

  private static String preferred(String previous, String incoming, boolean audio) {
    int rank = audio ? audioRank(incoming) : hapticRank(incoming);
    if (rank == 0) return previous;
    int current = audio ? audioRank(previous) : hapticRank(previous);
    return rank < current ? previous : incoming;
  }

  private static int audioRank(String cue) {
    if (cue == null) return 0;
    switch (cue) {
      case "unavailable": return 5;
      case "complete": return 4;
      case "open": return 3;
      case "navigate": case "back": return 2;
      case "select": return 1;
      default: return 0;
    }
  }

  private static int hapticRank(String cue) {
    return HapticPattern.priority(cue) * 2 + ("unavailable".equals(cue) ? 1 : 0);
  }
}
