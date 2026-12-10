package dev.kotoba.launcher;

/** Pure kana flick layout. UI owns gesture thresholds, composing, and field policy. */
final class KanaFlick {
  enum Direction { CENTER, LEFT, UP, RIGHT, DOWN }

  enum Key {
    A("あ", "い", "う", "え", "お"),
    KA("か", "き", "く", "け", "こ"),
    SA("さ", "し", "す", "せ", "そ"),
    TA("た", "ち", "つ", "て", "と"),
    NA("な", "に", "ぬ", "ね", "の"),
    HA("は", "ひ", "ふ", "へ", "ほ"),
    MA("ま", "み", "む", "め", "も"),
    YA("や", "", "ゆ", "", "よ"),
    RA("ら", "り", "る", "れ", "ろ"),
    WA("わ", "を", "ん", "ー", ""),
    PUNCTUATION("、", "。", "？", "！", "・");

    private final String[] output;

    Key(String center, String left, String up, String right, String down) {
      output = new String[] {center, left, up, right, down};
    }
  }

  // One modifier key cycles normal, voiced, semi-voiced, or small equivalents.
  private static final String[] MODIFIER_CYCLES = {
    "かが", "きぎ", "くぐ", "けげ", "こご",
    "さざ", "しじ", "すず", "せぜ", "そぞ",
    "ただ", "ちぢ", "つづっ", "てで", "とど",
    "はばぱ", "ひびぴ", "ふぶぷ", "へべぺ", "ほぼぽ",
    "あぁ", "いぃ", "うゔぅ", "えぇ", "おぉ",
    "やゃ", "ゆゅ", "よょ", "わゎ"
  };

  private KanaFlick() {}

  /** Empty means a dead direction; callers must not fall back to the center key. */
  static String output(Key key, Direction direction) {
    return key == null || direction == null ? "" : key.output[direction.ordinal()];
  }

  /** Modify one launcher-composed hiragana; other input is returned unchanged. */
  static String cycleModifier(String kana) {
    if (kana == null || kana.length() != 1) return kana;
    char c = kana.charAt(0);
    for (String cycle : MODIFIER_CYCLES) {
      int index = cycle.indexOf(c);
      if (index >= 0) return String.valueOf(cycle.charAt((index + 1) % cycle.length()));
    }
    return kana;
  }
}
