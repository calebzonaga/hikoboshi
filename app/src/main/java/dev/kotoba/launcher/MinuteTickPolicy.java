package dev.kotoba.launcher;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/** Home uses minute ticks; off-Home dynamic appearance only needs its next boundary. */
final class MinuteTickPolicy {
  private static final long SETTLE_MS = 75L;

  private MinuteTickPolicy() {}

  static boolean needed(boolean active, boolean interactive, boolean degraded, boolean homeClock,
      String appearance) {
    return active && interactive && !degraded
        && (homeClock || AppearanceMode.DAY_NIGHT.equals(appearance));
  }

  static long nextDelayMs(long wallTimeMs) {
    return 60_000L - Math.floorMod(wallTimeMs, 60_000L) + SETTLE_MS;
  }

  static long nextThemeDelayMs(long wallTimeMs, ZoneId zone, boolean renderedLight) {
    ZonedDateTime now = Instant.ofEpochMilli(wallTimeMs).atZone(zone);
    boolean desiredLight = AppearanceMode.isLight(AppearanceMode.DAY_NIGHT, false, now.getHour());
    // Focus, touch or a dialog may have blocked a boundary. Keep the old retry cadence
    // only while there is pending work rather than skipping to the next transition.
    if (desiredLight != renderedLight) return nextDelayMs(wallTimeMs);
    LocalDate date = now.toLocalDate();
    int boundaryHour;
    if (desiredLight) boundaryHour = DayPart.NIGHT_START_HOUR;
    else {
      boundaryHour = DayPart.LIGHT_START_HOUR;
      if (now.getHour() >= DayPart.NIGHT_START_HOUR) date = date.plusDays(1);
    }
    long boundary = date.atTime(boundaryHour, 0).atZone(zone).toInstant().toEpochMilli();
    return boundary - wallTimeMs + SETTLE_MS;
  }
}
