package dev.kotoba.launcher;

import java.time.Instant;
import java.time.ZoneId;

public final class PracticeFlameTest {
  public static void main(String[] args) {
    ZoneId home = ZoneId.of("America/New_York");
    ZoneId tokyo = ZoneId.of("Asia/Tokyo");
    ZoneId device = ZoneId.of("America/Los_Angeles");
    check(PracticeFlame.homeZone(home, device).equals(home), "selected Home city wins");
    check(PracticeFlame.homeZone(null, device).equals(device), "unset Home uses device, not Atlanta");
    long mark = Instant.parse("2026-03-08T04:50:00Z").toEpochMilli(); // 23:50 US Eastern.
    check(PracticeFlame.lit(mark, Instant.parse("2026-03-08T04:59:59Z"), home), "lit through Home 23:59");
    check(!PracticeFlame.lit(mark, Instant.parse("2026-03-08T05:00:00Z"), home), "unlit at Home midnight");
    check(PracticeFlame.lit(mark, Instant.parse("2026-03-08T05:00:00Z"), tokyo),
        "fixture distinguishes Tokyo display day from Home practice day");
    check(PracticeFlame.lit(mark, Instant.parse("2026-03-08T05:00:00Z"), device),
        "without chosen city, local midnight uses device zone");
    long shortDay = Instant.parse("2026-03-08T05:00:00Z").toEpochMilli();
    check(PracticeFlame.lit(shortDay, Instant.parse("2026-03-09T03:59:59Z"), home), "lit through DST day");
    check(!PracticeFlame.lit(shortDay, Instant.parse("2026-03-09T04:00:00Z"), home),
        "23-hour day resets at civil midnight, not after 24 hours");
    check(!PracticeFlame.lit(PracticeFlame.UNMARKED, Instant.ofEpochMilli(0), device), "no automatic marking");
    System.out.println("Practice flame uses the Home/device civil day and clears at DST midnight.");
  }

  private static void check(boolean condition, String label) {
    if (!condition) throw new AssertionError(label);
  }
}
