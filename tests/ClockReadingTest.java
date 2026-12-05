package dev.kotoba.launcher;

final class ClockReadingTest {
  public static void main(String[] args) {
    String[] hours = {"れい", "いち", "に", "さん", "よ", "ご", "ろく", "しち", "はち", "く",
        "じゅう", "じゅういち", "じゅうに", "じゅうさん", "じゅうよ", "じゅうご", "じゅうろく",
        "じゅうしち", "じゅうはち", "じゅうく", "にじゅう", "にじゅういち", "にじゅうに", "にじゅうさん"};
    String[] minutes = {"", "いっぷん", "にふん", "さんぷん", "よんぷん", "ごふん", "ろっぷん",
        "ななふん", "はっぷん", "きゅうふん", "じゅっぷん", "じゅういっぷん", "じゅうにふん",
        "じゅうさんぷん", "じゅうよんぷん", "じゅうごふん", "じゅうろっぷん", "じゅうななふん",
        "じゅうはっぷん", "じゅうきゅうふん", "にじゅっぷん"};
    for (int h = 0; h < 24; h++) {
      check(hours[h] + "じ", ClockReading.kana(h, 0));
      for (int m = 1; m < minutes.length; m++)
        check(hours[h] + "じ　" + minutes[m], ClockReading.kana(h, m));
    }
    check("しちじ　さんじゅっぷん", ClockReading.kana(7, 30));
    check("じゅうよじ　よんじゅっぷん", ClockReading.kana(14, 40));
    check("じゅうしちじ　ごじゅっぷん", ClockReading.kana(17, 50));
    check("じゅうくじ　ごじゅうはっぷん", ClockReading.kana(19, 58));
    check("にじゅうさんじ　ごじゅうきゅうふん", ClockReading.kana(23, 59));
    for (int[] bad : new int[][] {{-1, 0}, {24, 0}, {0, -1}, {0, 60}}) {
      try {
        ClockReading.kana(bad[0], bad[1]);
        throw new AssertionError("Invalid time accepted");
      } catch (IllegalArgumentException expected) { }
    }
    System.out.println("Clock readings passed: all hours, irregular minutes, compounds and boundaries.");
  }

  private static void check(String expected, String actual) {
    if (!expected.equals(actual)) throw new AssertionError("Expected " + expected + "; got " + actual);
  }
}
