package dev.kotoba.launcher;

/** Phase-locked scenery clock. Changing speed never retimes TV noise or frame deadlines. */
final class TrainMotionClock {
  static final int EXPRESS_MULTIPLIER = 4;
  private final long cycleMillis;
  private long position, runningSince = -1L;
  private boolean express;

  TrainMotionClock(long cycleMillis) {
    this.cycleMillis = cycleMillis;
  }

  long positionAt(long now) {
    if (runningSince < 0L) return position;
    long delta = now - runningSince;
    return (position + (express ? delta * EXPRESS_MULTIPLIER : delta)) % cycleMillis;
  }

  void setRunning(boolean running, long now) {
    if (running == (runningSince >= 0L)) return;
    position = positionAt(now);
    runningSince = running ? now : -1L;
  }

  void setExpress(boolean enabled, long now) {
    if (express == enabled) return;
    position = positionAt(now);
    if (runningSince >= 0L) runningSince = now;
    express = enabled;
  }
}
