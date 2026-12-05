package dev.kotoba.launcher;

import java.time.LocalDateTime;
import java.time.ZoneId;

public final class MinuteTickPolicyTest {
  public static void main(String[] args) {
    for (String fixed : new String[] {AppearanceMode.DARK, AppearanceMode.LIGHT, AppearanceMode.SYSTEM}) {
      check(!MinuteTickPolicy.needed(true, true, false, false, fixed),
          "Away from Home, fixed appearance should schedule no minute wakes");
      check(MinuteTickPolicy.needed(true, true, false, true, fixed),
          "Returning Home must restore its normal tick");
    }
    check(MinuteTickPolicy.needed(true, true, false, false, AppearanceMode.DAY_NIGHT),
        "Day/night appearance still changes away from Home");
    check(!MinuteTickPolicy.needed(false, true, false, true, AppearanceMode.DAY_NIGHT),
        "Pause must turn the timer off");
    check(!MinuteTickPolicy.needed(true, false, false, true, AppearanceMode.DAY_NIGHT),
        "Screen-off must turn the timer off");
    check(!MinuteTickPolicy.needed(true, true, true, true, AppearanceMode.DAY_NIGHT),
        "Degraded UI must not keep a timer");
    check(MinuteTickPolicy.nextDelayMs(0L) == 60_075L, "Aligned minute delay");
    check(MinuteTickPolicy.nextDelayMs(59_999L) == 76L, "Near-boundary delay");
    check(MinuteTickPolicy.nextDelayMs(-1L) == 76L, "Negative wall clock");
    ZoneId atlanta = AppearanceMode.clockZone(AppearanceMode.DAY_NIGHT, false, ZoneId.of("UTC"));
    ZoneId tokyo = AppearanceMode.clockZone(AppearanceMode.DAY_NIGHT, true, ZoneId.of("UTC"));
    for (ZoneId zone : new ZoneId[] {atlanta, tokyo}) {
      delay(zone, "2026-12-05T04:59:59", false, 1_075L);
      delay(zone, "2026-12-05T05:00", true, 13 * HOUR + 75L);
      delay(zone, "2026-12-05T17:59:59", true, 1_075L);
      delay(zone, "2026-12-05T18:00", false, 11 * HOUR + 75L);
      delay(zone, "2026-12-05T00:00", false, 5 * HOUR + 75L);
      // Hold-to-examine, Reader focus, or a modal may defer the transition on either side.
      delay(zone, "2026-12-05T05:00:00.075", false, 60_000L);
      delay(zone, "2026-12-05T18:00:00.075", true, 60_000L);
      // Re-arm with the latest wall-clock after switching pages, location or time by hand.
      delay(zone, "2026-12-05T14:00", true, 4 * HOUR + 75L);
      delay(zone, "2026-12-05T01:00", true, 60_075L);
    }
    delay(atlanta, "2026-03-07T18:00", false, 10 * HOUR + 75L); // spring forward
    delay(atlanta, "2026-10-31T18:00", false, 12 * HOUR + 75L); // fall back
    long start = wallTime(atlanta, "2026-12-05T12:00:00.075");
    long end = start + HOUR;
    int minuteTicks = 0;
    for (long next = start + MinuteTickPolicy.nextDelayMs(start); next <= end;
        next += MinuteTickPolicy.nextDelayMs(next)) minuteTicks++;
    check(minuteTicks == 60, "Legacy steady minute count");
    check(start + MinuteTickPolicy.nextThemeDelayMs(start, atlanta, true) > end,
        "No scheduled boundary callback during a steady off-Home hour");
    System.out.println("Minute tick: simulated steady off-Home dynamic hour, 60 callbacks before / 0 after; Home unchanged.");
  }

  private static final long HOUR = 3_600_000L;

  private static long wallTime(ZoneId zone, String local) {
    return LocalDateTime.parse(local).atZone(zone).toInstant().toEpochMilli();
  }

  private static void delay(ZoneId zone, String local, boolean renderedLight, long expected) {
    long actual = MinuteTickPolicy.nextThemeDelayMs(wallTime(zone, local), zone, renderedLight);
    check(actual == expected, zone + " " + local + ": " + expected + " != " + actual);
  }

  private static void check(boolean condition, String detail) {
    if (!condition) throw new AssertionError(detail);
  }
}
