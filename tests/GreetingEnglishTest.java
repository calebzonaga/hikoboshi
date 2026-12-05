package dev.kotoba.launcher;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class GreetingEnglishTest {
  private static final ZoneId LOCAL = ZoneId.of("America/New_York");
  private static final ZoneId TOKYO = ZoneId.of("Asia/Tokyo");
  private static final String NAME = "カレブ";

  public static void main(String[] args) {
    exact("こんにちは。調子はどう？", "Hi there. How are you doing?");
    exact("カレブさん、こんにちは。調子はどう？", "Hi there. How are you doing, カレブ?");
    exact("レイさん、メリークリスマス！", "Merry Christmas, レイ!");
    exact("そのままさん、友さん、おはよう。ゆっくり始めよう。",
        "Good morning. Let's ease into the day, そのままさん、友.");
    exact("今日はハロウィン。", "");
    exact("", "");
    exact(null, "");

    Set<String> variants = new HashSet<>();
    // Also cover the US Eve fallbacks when the Japan date has no competing greeting.
    ZonedDateTime eve = ZonedDateTime.of(2026, 12, 31, 12, 0, 0, 0, LOCAL);
    ZonedDateTime ordinary = ZonedDateTime.of(2026, 12, 30, 12, 0, 0, 0, TOKYO);
    for (int salt = 0; salt < 2; salt++) {
      String phrase = CalendarText.greeting(eve, ordinary, false, "", salt);
      variants.add(phrase);
      assertTranslated(phrase);
    }
    int personalized = 0;
    for (int year : new int[] {2020, 2021, 2025, 2026, 2027, 2032}) {
      coverCalendar(CalendarText.us(year), variants);
      coverCalendar(CalendarText.jp(year), variants);
      for (LocalDate date = LocalDate.of(year, 1, 1); date.getYear() == year;
          date = date.plusDays(1)) {
        for (int hour : new int[] {0, 5, 11, 14, 18, 23}) {
          ZonedDateTime local = date.atTime(hour, 0).atZone(LOCAL);
          ZonedDateTime tokyo = local.withZoneSameInstant(TOKYO);
          for (boolean useTokyo : new boolean[] {false, true}) {
            for (boolean simple : new boolean[] {false, true}) {
              for (int salt = 0; salt < 20; salt++) {
                String raw = CalendarText.greeting(local, tokyo, useTokyo, "", salt, simple);
                variants.add(raw);
                String english = assertTranslated(raw);
                String named = CalendarText.greeting(local, tokyo, useTokyo, NAME, salt, simple);
                String namedEnglish = assertTranslated(named);
                if (!named.equals(raw)) {
                  personalized++;
                  if (!namedEnglish.contains(NAME))
                    throw new AssertionError("Lost personalized name: " + namedEnglish);
                } else if (!english.equals(namedEnglish)) {
                  throw new AssertionError("Changed unpersonalized translation");
                }
              }
            }
          }
        }
      }
    }
    if (variants.size() != 96)
      throw new AssertionError("Expected 96 unique calendar greeting variants, got " + variants.size());
    if (personalized == 0) throw new AssertionError("Did not exercise personalized greetings");
    System.out.println("All " + variants.size() + " greeting variants translate, including "
        + personalized + " personalized cases.");
  }

  private static void coverCalendar(Map<LocalDate, String[]> calendar, Set<String> variants) {
    for (String[] phrases : calendar.values()) {
      for (String phrase : phrases) {
        variants.add(phrase);
        assertTranslated(phrase);
      }
    }
  }

  private static String assertTranslated(String input) {
    String output = GreetingEnglish.translate(input);
    if (output.isEmpty() || output.equals(input))
      throw new AssertionError("Missing translation for: " + input);
    return output;
  }

  private static void exact(String input, String expected) {
    String actual = GreetingEnglish.translate(input);
    if (!expected.equals(actual))
      throw new AssertionError("For " + input + ", expected " + expected + ", got " + actual);
  }
}
