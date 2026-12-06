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
    Instant later = Instant.parse("2026-03-08T04:58:00Z");
    long lit = PracticeFlame.afterTap(PracticeFlame.UNMARKED, later, home);
    check(lit == later.toEpochMilli(), "first tap records precisely now");
    check(PracticeFlame.afterTap(lit, later.plusSeconds(1), home) == PracticeFlame.UNMARKED,
        "second tap unmarks the same home day");
    check(PracticeFlame.afterTap(PracticeFlame.UNMARKED, later.plusSeconds(2), home)
        == later.plusSeconds(2).toEpochMilli(), "can mark again after undo");
    Instant midnight = Instant.parse("2026-03-08T05:00:00Z");
    check(PracticeFlame.afterTap(lit, midnight, home) == midnight.toEpochMilli(),
        "tap at Home midnight starts a new day rather than undoing yesterday");
    for (int i = 0; i < 4; i++) {
      int[] colors = ThemePalette.colors(i, true);
      int ink = PracticeFlame.ink(PracticeFlame.EMBER, true, colors[6], colors[4], colors[0]);
      check(ink == 0xffa3340d && AppIconPalette.contrast(ink, colors[0]) >= 4.5
          && AppIconPalette.contrast(ink, colors[4]) >= 4.5, "vivid active ink on light palette " + i);
      check(PracticeFlame.ink(HomeKanjiGlow.NONE, true, colors[6], colors[4], colors[0])
          == colors[6], "unlit text is unchanged");
      int[] dark = ThemePalette.colors(i, false);
      check(PracticeFlame.ink(PracticeFlame.EMBER, false, dark[6], dark[4], dark[0])
          == HomeKanjiGlow.ink(PracticeFlame.EMBER, false, dark[6], dark[4], dark[0]),
          "existing dark glow is unchanged");
    }
    for (String tab : new String[] {"home", "vocab", "apps"}) {
      check(PracticeFlame.showOnPage(true, tab, false), "same flame on tab: " + tab);
      check(!PracticeFlame.showOnPage(false, tab, false), "preference off: " + tab);
      check(!PracticeFlame.showOnPage(true, tab, true), "no status flame in expanded dock: " + tab);
    }
    check(!PracticeFlame.showOnPage(true, "search", false), "secondary pages keep their own chrome");
    check(PracticeFlame.resetDelay(lit, later, home) == 120_040L, "one wake at Home midnight");
    check(PracticeFlame.resetDelay(lit, midnight, home) == 0L, "no timers after the flame goes out");
    check(PracticeFlame.resetDelay(shortDay, Instant.ofEpochMilli(shortDay), home) == 82_800_040L,
        "one-shot honors the 23-hour DST day");
    System.out.println("Practice flame uses the Home/device civil day and clears at DST midnight.");
  }

  private static void check(boolean condition, String label) {
    if (!condition) throw new AssertionError(label);
  }
}
