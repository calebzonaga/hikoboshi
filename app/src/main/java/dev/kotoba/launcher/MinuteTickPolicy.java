package dev.kotoba.launcher;

/** The minute timer drives the visible Home clock and time-based appearance. */
final class MinuteTickPolicy {
  private MinuteTickPolicy() {}

  static boolean needed(boolean active, boolean interactive, boolean degraded, boolean homeClock,
      String appearance) {
    return active && interactive && !degraded
        && (homeClock || AppearanceMode.DAY_NIGHT.equals(appearance));
  }

  static long nextDelayMs(long wallTimeMs) {
    return 60_000L - Math.floorMod(wallTimeMs, 60_000L) + 75L;
  }
}
