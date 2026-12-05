package dev.kotoba.launcher;

final class DayPartTest {
  public static void main(String[] args) {
    String[] expected = {"夜","夜","夜","夜","夜","朝","朝","朝","朝","朝","朝","朝",
        "昼","昼","昼","昼","昼","昼","夜","夜","夜","夜","夜","夜"};
    for (int h = 0; h < 24; h++) {
      DayPart part = DayPart.at(h);
      if (!expected[h].equals(part.kanji) || part.reading.isBlank() || part.meaning.isBlank())
        throw new AssertionError("Unexpected marker at " + h);
    }
    for (int invalid : new int[] {-1, 24}) {
      try {
        DayPart.at(invalid);
        throw new AssertionError("Invalid hour accepted: " + invalid);
      } catch (IllegalArgumentException expectedException) {
        // A clock only supplies a valid 0–23 hour.
      }
    }
    java.time.Instant moment = java.time.Instant.parse("2026-12-04T20:00:00Z");
    if (DayPart.at(moment.atZone(java.time.ZoneId.of("America/New_York")).getHour()) != DayPart.AFTERNOON
        || DayPart.at(moment.atZone(java.time.ZoneId.of("Asia/Tokyo")).getHour()) != DayPart.MORNING)
      throw new AssertionError("Train sky must use the selected clock, not the other city");
    java.time.Instant split = java.time.Instant.parse("2026-12-04T19:00:00Z");
    if (DayPart.at(split.atZone(java.time.ZoneId.of("America/New_York")).getHour()) == DayPart.NIGHT
        || DayPart.at(split.atZone(java.time.ZoneId.of("Asia/Tokyo")).getHour()) != DayPart.NIGHT)
      throw new AssertionError("Atlanta afternoon can coincide with Tokyo pre-dawn");
    System.out.println("28 day-part and selected-clock checks passed");
  }
}
