package dev.kotoba.launcher;

import java.util.Arrays;
import java.util.List;

public final class AppSearchOrderTest {
  public static void main(String[] args) {
    String exact = AppSearchOrder.labelKey("　ＧＯＯＧＬＥ   Maps ");
    check(exact.equals("google maps"), "case, width, and spacing");
    check(AppSearchOrder.labelKey("ﾏｯﾌﾟ").equals(AppSearchOrder.labelKey("マップ")),
        "half-width Japanese");
    check(!AppSearchOrder.labelKey("マップ").equals(AppSearchOrder.labelKey("まっぷ")),
        "kana conversion remains partial, not exact");
    check(reading("　ｸﾞｰｸﾞﾙ  ﾌｫﾄ ").equals("ぐーぐる ふぉと"),
        "reading folds width, separators, and dakuten");
    check(reading("じしょ").equals(reading("ジショ")),
        "decomposed and precomposed voiced kana agree");
    check(!reading("ふおと").equals(reading("フォト")),
        "small kana are preserved");
    check(!reading("か").equals(reading("ガ")),
        "voiced and unvoiced queries remain distinct");
    check(AppSearchOrder.readingOnly(false, reading("ほんやく"), reading("ﾎﾝ")),
        "matches only a known reading, including a partial kana query");
    check(!AppSearchOrder.readingOnly(true, reading("ほんやく"), reading("ホン")),
        "a matching name or glyph suppresses the additional reading");
    check(!AppSearchOrder.readingOnly(false, "", reading("ホン"))
         && !AppSearchOrder.readingOnly(false, reading("ほんやく"), ""),
        "unknown reading or empty query does not produce a subtitle");
    check(!exact.equals(AppSearchOrder.labelKey("Google Maps Go")), "not a substring");

    List<String> entries = Arrays.asList("Google Maps Go", "Google Maps Navigation",
        "Other", "Ｇｏｏｇｌｅ Maps");
    List<String> results = AppSearchOrder.matches(entries,
        name -> exact.equals(AppSearchOrder.labelKey(name)),
        name -> AppSearchOrder.labelKey(name).contains(exact), 2);
    check(results.equals(Arrays.asList("Ｇｏｏｇｌｅ Maps", "Google Maps Go")),
        "late exact outranks capped partial results, no duplicate exact");
    check(AppSearchOrder.matches(entries, name -> false, name -> true, 0).isEmpty(),
        "zero-limit");
    check("Ｇｏｏｇｌｅ Maps".equals(AppSearchOrder.singleExact(entries,
        name -> exact.equals(AppSearchOrder.labelKey(name)))), "unique exact match");
    check(AppSearchOrder.singleExact(entries, name -> "maps".equals(AppSearchOrder.labelKey(name)))
        == null, "partial cannot submit");
    check(AppSearchOrder.singleExact(Arrays.asList("Google Maps", "Ｇｏｏｇｌｅ Maps"),
        name -> exact.equals(AppSearchOrder.labelKey(name))) == null,
        "ambiguous canonical match cannot submit");
    List<String> kanaEntries = Arrays.asList("辞書", "辞書未詳", "ジショ");
    String kanaExact = AppSearchOrder.labelKey("ｼﾞｼｮ");
    String kanaReading = reading("ｼﾞｼｮ");
    List<String> kanaResults = AppSearchOrder.matches(kanaEntries,
        name -> kanaExact.equals(AppSearchOrder.labelKey(name)),
        name -> name.equals("辞書") && reading("じしょ").contains(kanaReading), 12);
    check(kanaResults.equals(Arrays.asList("ジショ", "辞書")),
        "an actual name outranks a known reading; unknown names get no inferred match");
    check(AppSearchOrder.singleExact(kanaEntries,
        name -> AppSearchOrder.labelKey("じしょ").equals(AppSearchOrder.labelKey(name))) == null,
        "an exact-looking phonetic suggestion never submits");
    checkSearchProjection();
    System.out.println("AppSearchOrderTest passed");
  }

  private static String reading(String value) {
    return AppSearchOrder.readingKey(AppSearchOrder.labelKey(value));
  }

  private static void checkSearchProjection() {
    Object first = new Object(), second = new Object();
    var apps = Arrays.asList(first, second);
    var shown = new AppSearchOrder.Projection<>(apps, List.of("CRT"), 1, 0, 0);
    check(shown.sameContent(new AppSearchOrder.Projection<>(List.of(first, second),
        List.of("CRT"), 1, 0, 0)), "identical visible apps and actions can keep their views");
    check(!shown.sameContent(new AppSearchOrder.Projection<>(List.of(second, first),
        List.of("CRT"), 1, 0, 0)), "promoting an exact result changes order");
    check(!shown.sameContent(new AppSearchOrder.Projection<>(apps, List.of("CRT"), 0, 0, 0)),
        "a name match replacing a reading-only hit changes its subtitle");
    check(!shown.sameContent(new AppSearchOrder.Projection<>(apps, List.of("OLED"), 1, 0, 0)),
        "a different settings target needs new action rows");
    check(!shown.sameContent(new AppSearchOrder.Projection<>(apps, List.of("CRT"), 1, 1, 0)),
        "changed built-in shortcuts need new action rows");
    check(!shown.sameContent(new AppSearchOrder.Projection<>(List.of(new Object(), second),
        List.of("CRT"), 1, 0, 0)), "replaced catalog entries are not reused");
    var loading = new AppSearchOrder.Projection<>(List.of(), List.of(), 0, 0, 1);
    check(!loading.sameContent(new AppSearchOrder.Projection<>(List.of(), List.of(), 0, 0, 2)),
        "an empty loaded catalog replaces its loading message");
  }

  private static void check(boolean valid, String rule) {
    if (!valid) throw new AssertionError(rule);
  }
}
