package dev.kotoba.launcher;

/** Small state and cadence for the optional electrical-status companion. */
final class BatteryChargeBadge {
  static final long FRAME_MS = 125L;
  private static final long CYCLE_MS = 2_000L;

  private BatteryChargeBadge() {}

  static boolean charging(int status, int chargingStatus) { return status == chargingStatus; }

  static boolean pulse(boolean charging, boolean active, boolean interactive, boolean visible,
      boolean motion) {
    return charging && active && interactive && visible && motion;
  }

  private static float intensity(boolean animate, long now) {
    if (!animate) return .35f;
    return 1f - Math.abs(Math.floorMod(now, CYCLE_MS) - CYCLE_MS / 2f) / (CYCLE_MS / 2f);
  }

  static float glowRadius(boolean animate, long now) { return .10f + intensity(animate, now) * .08f; }

  static int glowColor(boolean animate, long now) {
    return (Math.round(116f + intensity(animate, now) * 88f) << 24) | 0x0029cf6b;
  }
}
