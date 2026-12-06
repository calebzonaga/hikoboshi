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
    checkSimpleGreetingBoundaries();
    System.out.println("Day-part and Simple Japanese greetings agree across selected clocks");
  }

  private static void checkSimpleGreetingBoundaries() {
    java.time.ZoneId localZone = java.time.ZoneId.of("America/New_York");
    java.time.ZoneId tokyoZone = java.time.ZoneId.of("Asia/Tokyo");
    java.util.Set<String> morning = java.util.Set.of(
        "おはよう。今日もいい一日を。", "朝だね。何をしようか？");
    java.util.Set<String> midday = java.util.Set.of("こんにちは。調子はどう？", "少し休もうか。");
    java.util.Set<String> evening = java.util.Set.of("お疲れさま。今日はどうだった？", "こんばんは。ゆっくりしよう。");
    int[][] samples = {{4, 59}, {5, 0}, {10, 59}, {11, 0}, {11, 59}, {12, 0}, {17, 59}, {18, 0}};
    for (boolean useTokyo : new boolean[] {false, true}) {
      for (int[] time : samples) {
        java.time.ZonedDateTime selected = java.time.ZonedDateTime.of(
            2026, 2, 18, time[0], time[1], 0, 0, useTokyo ? tokyoZone : localZone);
        java.time.ZonedDateTime local = selected.withZoneSameInstant(localZone);
        java.time.ZonedDateTime tokyo = selected.withZoneSameInstant(tokyoZone);
        java.util.Set<String> expected = switch (DayPart.at(time[0])) {
          case MORNING -> morning;
          case AFTERNOON -> midday;
          case NIGHT -> evening;
        };
        java.util.Set<String> actual = new java.util.HashSet<>();
        for (int salt = 0; salt < 2; salt++) actual.add(
            CalendarText.greeting(local, tokyo, useTokyo, "", salt, true));
        if (!expected.equals(actual))
          throw new AssertionError("Simple greeting at " + selected + ": " + actual);
      }
    }
  }
}
