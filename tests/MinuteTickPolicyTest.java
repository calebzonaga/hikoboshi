package dev.kotoba.launcher;

import java.time.ZonedDateTime;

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
    check(MinuteTickPolicy.nextDayDelayMs(ZonedDateTime.parse(
        "2026-12-06T16:00:00+09:00[Asia/Tokyo]")) == 28_800_075L,
        "Static appearance weekday re-arms for Tokyo midnight, not minute polling");
    check(MinuteTickPolicy.nextDayDelayMs(ZonedDateTime.parse(
        "2026-03-08T00:00:00-05:00[America/New_York]")) == 82_800_075L,
        "Weekday respects the 23-hour Atlanta spring day");
    check(MinuteTickPolicy.nextDelayMs(59_999L) == 76L, "Near-boundary delay");
    check(MinuteTickPolicy.nextDelayMs(-1L) == 76L, "Negative wall clock");
    delay("2026-12-06T16:00:00+09:00[Asia/Tokyo]", true, 7_200_075L,
        "Two idle Apps hours without a polling callback");
    delay("2026-12-06T17:59:59.999+09:00[Asia/Tokyo]", true, 76L, "Tokyo sunset");
    delay("2026-12-06T23:59:59+09:00[Asia/Tokyo]", false, 18_001_075L, "Tokyo next civil day");
    delay("2026-12-06T18:00:00+09:00[Asia/Tokyo]", true, 60_075L,
        "Interaction still blocking a theme switch retries on the next minute");
    delay("2026-12-06T18:00:00+09:00[Asia/Tokyo]", false, 39_600_075L,
        "Once theme applies, arm the next boundary rather than retrying");
    delay("2026-03-08T01:30:00-05:00[America/New_York]", false, 1_800_075L,
        "Wake at the Atlanta spring offset transition");
    delay("2026-03-08T03:00:00.075-04:00[America/New_York]", false, 7_200_000L,
        "Re-arm against the new Atlanta offset");
    delay("2026-11-01T01:30:00-04:00[America/New_York]", false, 1_800_075L,
        "Wake at the Atlanta overlap transition");
    delay("2026-12-06T03:00:00+05:30[Asia/Kolkata]", false, 7_200_075L,
        "Selected zone may use a fractional-hour offset");
    System.out.println("Minute tick: Home cadence unchanged; off-Home dynamic theme wakes at boundary, not 120 minute checks.");
  }

  private static void delay(String local, boolean light, long expected, String reason) {
    long actual = MinuteTickPolicy.nextAppearanceDelayMs(ZonedDateTime.parse(local), light);
    check(actual == expected, reason + ": " + actual + " != " + expected);
  }

  private static void check(boolean condition, String detail) {
    if (!condition) throw new AssertionError(detail);
  }
}
