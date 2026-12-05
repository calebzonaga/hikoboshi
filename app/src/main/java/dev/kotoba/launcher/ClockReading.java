package dev.kotoba.launcher;

/** Kana reading of the 24-hour time shown on the Home clock. */
final class ClockReading {
  private static final String[] NUMBER = {
      "", "いち", "に", "さん", "よん", "ご", "ろく", "なな", "はち", "きゅう"
  };
  private static final String[] HOUR = {
      "れい", "いち", "に", "さん", "よ", "ご", "ろく", "しち", "はち", "く"
  };
  private static final String[] MINUTE = {
      "じゅっぷん", "いっぷん", "にふん", "さんぷん", "よんぷん",
      "ごふん", "ろっぷん", "ななふん", "はっぷん", "きゅうふん"
  };

  private ClockReading() {}

  static String kana(int hour, int minute) {
    if (hour < 0 || hour > 23 || minute < 0 || minute > 59)
      throw new IllegalArgumentException("Expected a valid 24-hour time");
    String hours = (hour < 10 ? HOUR[hour] : tens(hour / 10) + (hour % 10 == 0
        ? "" : HOUR[hour % 10])) + "じ";
    if (minute == 0) return hours;
    int ones = minute % 10, tens = minute / 10;
    String minutes = ones == 0 ? NUMBER[tens == 1 ? 0 : tens] + MINUTE[0]
        : tens(tens) + MINUTE[ones];
    return hours + "　" + minutes;
  }

  private static String tens(int digit) {
    return digit == 0 ? "" : digit == 1 ? "じゅう" : NUMBER[digit] + "じゅう";
  }
}
