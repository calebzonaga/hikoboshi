package dev.kotoba.launcher;

public class AppEditDefaultsTest {
  public static void main(String[] args) {
    check(AppEditDefaults.reading("Google 翻訳").equals("ぐーぐる ほんやく"), "Curated reading");
    check(AppEditDefaults.reading("カメラ").equals("かめら"), "Pure kana title");
    check(AppEditDefaults.reading("ｶﾞｰﾄﾞ").equals("がーど"), "Normalized phonetic title");
    check(AppEditDefaults.reading("雲梟").isEmpty(), "Don't guess unknown kanji");
    check(AppEditDefaults.reading("カメラ Pro").isEmpty(), "Don't guess mixed-title remainder");
    check(!AppEditDefaults.shouldWriteName("変更名", "変更名", false), "Reading-only edit leaves name");
    check(!AppEditDefaults.shouldWriteName("変更名", "", false), "Blank name is ignored");
    check(AppEditDefaults.shouldWriteName("設定", "設定", true), "Explicit reset clears hidden override");
    check(AppEditDefaults.nameOverride("設定", "設定") == null, "Default name removes override");
    check("設定アプリ".equals(AppEditDefaults.nameOverride("設定", "設定アプリ")),
        "Typing a new name after resetting still allows a custom name");
    System.out.println("AppEditDefaultsTest: passed");
  }

  private static void check(boolean condition, String label) {
    if (!condition) throw new AssertionError(label);
  }
}
