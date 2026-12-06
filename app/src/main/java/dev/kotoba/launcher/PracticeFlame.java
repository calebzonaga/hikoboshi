package dev.kotoba.launcher;

import java.time.Instant;
import java.time.ZoneId;

/** A single optional day marker, anchored to the Home city rather than the displayed clock. */
final class PracticeFlame {
  static final String SHOW_PREF = "practiceFlameVisible";
  static final String MARKED_AT_PREF = "practiceFlameMarkedAt";
  static final long UNMARKED = Long.MIN_VALUE;

  private PracticeFlame() {}

  static ZoneId homeZone(ZoneId selectedHome, ZoneId device) {
    return selectedHome == null ? device : selectedHome;
  }

  static boolean lit(long markedAtMillis, Instant now, ZoneId homeZone) {
    if (markedAtMillis == UNMARKED) return false;
    return Instant.ofEpochMilli(markedAtMillis).atZone(homeZone).toLocalDate()
        .equals(now.atZone(homeZone).toLocalDate());
  }
}
