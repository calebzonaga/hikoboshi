package dev.kotoba.launcher;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.zone.ZoneOffsetTransition;
import java.time.zone.ZoneRules;

/** One foreground UI timer for the visible Home clock and time-based appearance. */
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

  static long nextDayDelayMs(ZonedDateTime selected) {
    Instant next = selected.toLocalDate().plusDays(1).atStartOfDay(selected.getZone()).toInstant();
    return Math.max(1L, next.toEpochMilli() - selected.toInstant().toEpochMilli() + 75L);
  }

  static long nextAppearanceDelayMs(ZonedDateTime selected, boolean displayingLight) {
    Instant now = selected.toInstant();
    long wallTime = now.toEpochMilli();
    boolean shouldBeLight = AppearanceMode.isLight(AppearanceMode.DAY_NIGHT, false, selected.getHour());
    // A refresh can be deferred while typing, touching, seeking or in a dialog.
    if (shouldBeLight != displayingLight) return nextDelayMs(wallTime);

    ZoneRules rules = selected.getZone().getRules();
    ZoneOffsetTransition offsetChange = rules.nextTransition(now);
    // Re-evaluate at an offset change before a boundary, even on zones with
    // unusual gaps or repetitions that cross one of the appearance hours.
    Instant best = offsetChange == null ? null : offsetChange.getInstant();
    LocalDate date = selected.toLocalDate();
    for (int i = 0; i <= 2; i++) {
      LocalDate day = date.plusDays(i);
      best = firstFuture(now, best, rules, day.atTime(DayPart.LIGHT_START_HOUR, 0));
      best = firstFuture(now, best, rules, day.atTime(DayPart.DARK_START_HOUR, 0));
    }
    return best == null ? nextDelayMs(wallTime) : best.toEpochMilli() - wallTime + 75L;
  }

  private static Instant firstFuture(Instant now, Instant best, ZoneRules rules,
      LocalDateTime boundary) {
    for (ZoneOffset offset : rules.getValidOffsets(boundary)) {
      Instant candidate = boundary.toInstant(offset);
      if (candidate.isAfter(now) && (best == null || candidate.isBefore(best))) best = candidate;
    }
    return best;
  }
}
