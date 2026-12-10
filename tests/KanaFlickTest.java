package dev.kotoba.launcher;

final class KanaFlickTest {
  public static void main(String[] args) {
    row(KanaFlick.Key.A, "あ", "い", "う", "え", "お");
    row(KanaFlick.Key.KA, "か", "き", "く", "け", "こ");
    row(KanaFlick.Key.SA, "さ", "し", "す", "せ", "そ");
    row(KanaFlick.Key.TA, "た", "ち", "つ", "て", "と");
    row(KanaFlick.Key.NA, "な", "に", "ぬ", "ね", "の");
    row(KanaFlick.Key.HA, "は", "ひ", "ふ", "へ", "ほ");
    row(KanaFlick.Key.MA, "ま", "み", "む", "め", "も");
    row(KanaFlick.Key.YA, "や", "", "ゆ", "", "よ");
    row(KanaFlick.Key.RA, "ら", "り", "る", "れ", "ろ");
    row(KanaFlick.Key.WA, "わ", "を", "ん", "ー", "");
    row(KanaFlick.Key.PUNCTUATION, "、", "。", "？", "！", "・");
    check(KanaFlick.output(null, KanaFlick.Direction.CENTER).isEmpty(), "null key");
    check(KanaFlick.output(KanaFlick.Key.WA, null).isEmpty(), "null direction");

    cycle("か", "が");
    cycle("ち", "ぢ");
    cycle("つ", "づ", "っ");
    cycle("は", "ば", "ぱ");
    cycle("ほ", "ぼ", "ぽ");
    cycle("あ", "ぁ");
    cycle("う", "ゔ", "ぅ");
    cycle("や", "ゃ");
    cycle("ゆ", "ゅ");
    cycle("よ", "ょ");
    cycle("わ", "ゎ");
    for (String fixed : new String[] {"", "な", "を", "ん", "ー", "。", "A", "猫", "🐈", "かき", "か\u3099"}) {
      check(fixed.equals(KanaFlick.cycleModifier(fixed)), "unmodified " + fixed);
    }
    check(KanaFlick.cycleModifier(null) == null, "null remains null");
    System.out.println("KanaFlickTest passed");
  }

  private static void row(KanaFlick.Key key, String center, String left, String up, String right, String down) {
    check(center.equals(KanaFlick.output(key, KanaFlick.Direction.CENTER)), key + " center");
    check(left.equals(KanaFlick.output(key, KanaFlick.Direction.LEFT)), key + " left");
    check(up.equals(KanaFlick.output(key, KanaFlick.Direction.UP)), key + " up");
    check(right.equals(KanaFlick.output(key, KanaFlick.Direction.RIGHT)), key + " right");
    check(down.equals(KanaFlick.output(key, KanaFlick.Direction.DOWN)), key + " down");
  }

  private static void cycle(String... characters) {
    for (int i = 0; i < characters.length; i++)
      check(characters[(i + 1) % characters.length].equals(KanaFlick.cycleModifier(characters[i])),
          "modifier " + characters[i]);
  }

  private static void check(boolean condition, String description) {
    if (!condition) throw new AssertionError(description);
  }
}
