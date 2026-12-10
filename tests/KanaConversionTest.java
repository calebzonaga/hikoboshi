package dev.kotoba.launcher;

import java.util.Arrays;

public final class KanaConversionTest {
  public static void main(String[] args) {
    match("がっこう", KanaConversion.readingKey("ｶﾞｯｺｳ"));
    match("きょう", KanaConversion.readingKey("キョウ"));
    match("ああ", KanaConversion.readingKey("ああ"));
    match("らーめん", KanaConversion.readingKey("ラーメン"));
    for (String invalid : new String[] {null, "", "あ", " なま ", "aきょ", "今日", "ーー", "ーあ",
        "きょう。", "あいうえおかきくけこさしすせそたち"}) {
      match("", KanaConversion.readingKey(invalid));
    }
    KanaConversion kana = new KanaConversion("キョウ", "きょう");
    kana.offer("昨日", "きのう");
    kana.offer("今日", "きょう");
    kana.offer("教", "キョウ");
    kana.offer("今日", "キョウ");
    kana.offer("キョウ", "きょう");
    match(Arrays.asList("キョウ", "今日", "教"), kana.finish());
    if (!kana.offer("京", "きょう") || !kana.offer("凶", "きょう")
        || kana.offer("鏡", "きょう") || kana.offer("強", "きょう")) {
      throw new AssertionError("Candidate count must stop at raw composition plus five conversions");
    }
    match(Arrays.asList("キョウ", "今日", "教", "京", "凶", "鏡"), kana.finish());
    match(Arrays.asList("ばばば"), new KanaConversion("ばばば", "ばばば").finish());
    System.out.println("Kana conversion input, exact reading, rank, duplicate and cap checks passed");
  }

  private static void match(Object wanted, Object actual) {
    if (!wanted.equals(actual)) throw new AssertionError(wanted + " != " + actual);
  }
}
