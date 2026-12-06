package dev.kotoba.launcher;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

/** A single optional day marker, anchored to the Home city rather than the displayed clock. */
final class PracticeFlame {
  static final String SHOW_PREF = "practiceFlameVisible";
  static final String MARKED_AT_PREF = "practiceFlameMarkedAt";
  static final long UNMARKED = Long.MIN_VALUE;
  static final int EMBER = 0xfff58f50;
  private static final int LIGHT_LIT_INK = 0xffa3340d;

  private PracticeFlame() {}

  static ZoneId homeZone(ZoneId selectedHome, ZoneId device) {
    return selectedHome == null ? device : selectedHome;
  }

  static boolean showOnPage(boolean enabled, String page, boolean expanded) {
    return enabled && !expanded && MainPageSwipe.isMainPage(page);
  }

  /** No repeating per-minute work on the tabs that don't otherwise need a clock. */
  static long resetDelay(long markedAtMillis, Instant now, ZoneId homeZone) {
    if (!lit(markedAtMillis, now, homeZone)) return 0L;
    Instant midnight = now.atZone(homeZone).toLocalDate().plusDays(1)
        .atStartOfDay(homeZone).toInstant();
    return Math.max(1L, Duration.between(now, midnight).toMillis() + 40L);
  }

  static long afterTap(long markedAtMillis, Instant now, ZoneId homeZone) {
    return lit(markedAtMillis, now, homeZone) ? UNMARKED : now.toEpochMilli();
  }

  static int ink(int tint, boolean light, int fallback, int well, int background) {
    if (tint == EMBER && light && AppIconPalette.contrast(LIGHT_LIT_INK, well) >= 4.5
        && AppIconPalette.contrast(LIGHT_LIT_INK, background) >= 4.5) return LIGHT_LIT_INK;
    return HomeKanjiGlow.ink(tint, light, fallback, well, background);
  }

  static boolean lit(long markedAtMillis, Instant now, ZoneId homeZone) {
    if (markedAtMillis == UNMARKED) return false;
    return Instant.ofEpochMilli(markedAtMillis).atZone(homeZone).toLocalDate()
        .equals(now.atZone(homeZone).toLocalDate());
  }
}
