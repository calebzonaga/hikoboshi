package dev.kotoba.launcher;

public final class BatteryChargeBadgeTest {
  public static void main(String[] args) {
    for (int flags = 0; flags < 32; flags++) {
      boolean on = BatteryChargeBadge.pulse((flags & 1) != 0, (flags & 2) != 0,
          (flags & 4) != 0, (flags & 8) != 0, (flags & 16) != 0);
      if (on != (flags == 31)) throw new AssertionError("Unexpected pulse for " + flags);
    }
    for (int status = 1; status <= 5; status++)
      if (BatteryChargeBadge.charging(status, 2) != (status == 2))
        throw new AssertionError("Charging status incorrectly inferred: " + status);
    int quiet = BatteryChargeBadge.glowColor(false, 0);
    if (quiet != BatteryChargeBadge.glowColor(false, 1000)
        || BatteryChargeBadge.glowColor(true, 0) == BatteryChargeBadge.glowColor(true, 1000)
        || BatteryChargeBadge.glowColor(true, 0) != BatteryChargeBadge.glowColor(true, 2000)
        || BatteryChargeBadge.FRAME_MS * 8 != 1000)
      throw new AssertionError("Static/animated glow cadence is wrong");
    System.out.println("BatteryChargeBadge: state, lifecycle, reduced motion, 8Hz glow passed.");
  }
}
