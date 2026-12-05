package dev.kotoba.launcher;

import static dev.kotoba.launcher.AppReadingEdit.Decision.*;

public class AppReadingEditTest {
  public static void main(String[] args) {
    check("セッテイ", "セッテイ", false, KEEP);
    check("legacy-value", "legacy-value", false, KEEP);
    check("", "　 ", false, KEEP);
    check("セッテイ", "", false, RESET_REQUIRED);
    check("セッテイ", "　 ", false, RESET_REQUIRED);
    check("セッテイ", "", true, CLEAR);
    check("セッテイ", "カメラabc", true, INVALID);
    for (String invalid : new String[] {"abc", "カメラ3", "設定", "カメラ😀", "ーア", "カ・・メ",
        "カ・", "・カ", "カ\tメ", "カ\u200dメ", "\u3099カ", "ガ\u3099", "カ\u309a\u3099"})
      check("セッテイ", invalid, false, INVALID);
    for (String text : new String[] {"せってい", "スーパー カメラ", "スーパー　カメラ", "カメラ・アプリ",
        "ティー", "ゔぃ", "いすゞ", "カ\u3099ード", "カ゛ード", "ﾊﾟｰﾃｨｰ", "カ\u309a"})
      check("セッテイ", text, false, SET);
    if (!"パーティー".equals(AppReadingEdit.evaluate("", " ﾊﾟｰﾃｨｰ ", true).reading))
      throw new AssertionError("Stored value must be width-normalized with marks composed");
    System.out.println("AppReadingEditTest: passed");
  }

  private static void check(String old, String draft, boolean reset, AppReadingEdit.Decision expected) {
    AppReadingEdit result = AppReadingEdit.evaluate(old, draft, reset);
    if (result.decision != expected) throw new AssertionError(draft + ": " + result.decision + " != " + expected);
  }
}
