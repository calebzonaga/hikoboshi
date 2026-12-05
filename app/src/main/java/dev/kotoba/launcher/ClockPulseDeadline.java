package dev.kotoba.launcher;

/** Absolute clock callback deadlines: never replace an outstanding identical request. */
final class ClockPulseDeadline {
  private static final long NONE = Long.MIN_VALUE;
  private long pending = NONE;

  static long next(int wallPhase, long uptimeMillis) {
    long delay = wallPhase < ClockColonPulse.PULSE_MS
        ? AmbientCadence.delayUntilNextFrame(uptimeMillis) : 1_000L - wallPhase;
    return uptimeMillis + delay;
  }

  boolean matches(long deadline) { return pending == deadline; }
  void arm(long deadline) { pending = deadline; }

  boolean clear() {
    boolean hadDeadline = pending != NONE;
    pending = NONE;
    return hadDeadline;
  }
}
