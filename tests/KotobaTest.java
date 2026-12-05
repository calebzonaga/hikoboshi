package dev.kotoba.launcher;

import java.nio.file.*;
import java.time.*;
import java.util.*;

public final class KotobaTest {
  static int count;

  public static void main(String[] args) throws Exception {
    check(AppInitial.of("設定", "").equals("セ"), "app initial: 設定");
    check(AppInitial.of("写真", "").equals("シ"), "app initial: 写真");
    check(AppInitial.of("アンキ", "").equals("ア"), "app initial: アンキ");
    check(AppInitial.of("れんしゅう", "").equals("レ"), "app initial: れんしゅう");
    check(AppInitial.of("Spotify", "").equals("ス"), "app initial: Spotify");
    check(AppInitial.of("Chrome", "").equals("ク"), "app initial: Chrome");
    check(AppInitial.of("Google Maps", "").equals("グ"), "app initial: Google Maps");
    check(AppInitial.of("Gmail", "").equals("ジ"), "app initial: Gmail");
    check(AppInitial.of("ChatGPT", "").equals("チ"), "app initial: ChatGPT");
    check(AppInitial.of("X", "").equals("エ"), "app initial: X");
    check(AppInitial.of("  ｶﾒﾗ", "").equals("カ"), "app initial:   ｶﾒﾗ");
    check(AppInitial.of("銀行", "シンキン").equals("シ"), "app initial: 銀行");
    check(AppInitial.of("💬 メッセージ", "").equals("メ"), "app initial: 💬 メッセージ");
    check(AppInitial.of("🧪 Quantum", "").equals("ク"), "app initial: 🧪 Quantum");
    check(AppInitial.of("🪴", "").equals("・"), "app initial: 🪴");
    check(AppInitial.of("未知", "").equals("未"), "app initial: 未知");
    check(AppInitial.of("Camera", "かすたむ").equals("カ"), "app initial: Camera");
    check(AppInitial.of("Dropbox", "").equals("ド"), "app initial: Dropbox");
    check(AppInitial.of("Discord", "").equals("デ"), "app initial: Discord");
    check(AppNames.japanese("Settings").equals("設定"), "Japanese label: Settings: " + AppNames.japanese("Settings"));
    check(AppNames.japanese("Gallery").equals("ギャラリー"), "Japanese label: Gallery: " + AppNames.japanese("Gallery"));
    check(AppNames.japanese("ChatGPT").equals("チャットジーピーティー"), "Japanese label: ChatGPT: " + AppNames.japanese("ChatGPT"));
    check(AppNames.japanese("Google Maps").equals("地図"), "Japanese label: Google Maps: " + AppNames.japanese("Google Maps"));
    check(AppNames.japanese("Weather").equals("天気"), "Japanese label: Weather: " + AppNames.japanese("Weather"));
    check(AppNames.japanese("Samsung Notes").equals("サムスンノート"), "Japanese label: Samsung Notes: " + AppNames.japanese("Samsung Notes"));
    check(AppNames.japanese("CloudLab").equals("クラウド ラブ"), "Japanese label: CloudLab: " + AppNames.japanese("CloudLab"));
    check(AppNames.japanese("あいうえお").equals("あいうえお"), "Japanese label: あいうえお: " + AppNames.japanese("あいうえお"));
    check(AppNames.japanese("Unknown Studio").equals("アンノウン スタジオ"), "Japanese label: Unknown Studio: " + AppNames.japanese("Unknown Studio"));
    check(AppNames.japanese("PDF").equals("ピーディーエフ"), "Japanese label: PDF: " + AppNames.japanese("PDF"));
    check(AppNames.japanese("Café").equals("カフェ"), "Latin accents localize");
    check(AppNames.japanese("ガイド").equals("ガイド"), "Do not strip dakuten from Japanese");
    check(AppNames.safeLabel(null).isEmpty(), "missing app name");
    check(AppNames.safeLabel("  " + (char) 0x202E + "Calculator\n") .equals("Calculator"), "remove bidi override");
    check(AppNames.safeLabel("😀".repeat(140)).codePointCount(0, 256) == 128, "bound labels at a Unicode boundary");
    check(AppNames.hasNonLatinLetters("Привет"), "non-Latin app label");
    check(!AppNames.hasNonLatinLetters("Café 🚀"), "Latin with accents and emoji");
    check(AppNames.drawerInitial("設定", "セ").equals("設"), "kanji icon stays kanji");
    check(AppNames.drawerInitial("「日本語日記（β版）」", "ニ").equals("日"), "kanji icon ignores punctuation");
    check(AppNames.drawerInitial("カメラ", "カ").equals("カ"), "katakana brand icon stays katakana");
    ZoneId ny = ZoneId.of("America/New_York"), jp = ZoneId.of("Asia/Tokyo");
    check(CalendarText.us(2026).containsKey(LocalDate.parse("2026-11-26")), "Thanksgiving");
    check(
        CalendarText.us(2026).containsKey(LocalDate.parse("2026-07-03")), "Friday observed July 4");
    check(
        CalendarText.us(2028).containsKey(LocalDate.parse("2027-12-31")),
        "observed New Year across year");
    check(
        CalendarText.us(2026).size() == 12,
        "2026 federal dates including observed Independence Day");
    check(CalendarText.season(LocalDate.parse("2026-12-24"), true).equals("夏"), "southern summer");
    check(CalendarText.season(LocalDate.parse("2027-07-01"), true).equals("冬"), "southern winter");
    check(CalendarText.season(LocalDate.parse("2026-12-24"), false).equals("冬"), "northern winter");
    check(CalendarText.season(LocalDate.parse("2026-12-24")).equals("冬"), "winter");
    check(CalendarText.season(LocalDate.parse("2027-04-05")).equals("春"), "spring");
    check(
        CalendarText.dateReading(LocalDate.parse("2027-07-20")).equals("しちがつ はつか"),
        "irregular date reading");
    Set<LocalDate> expected = new TreeSet<>();
    for (String row : Files.readAllLines(Path.of("tests/fixtures/jp-holidays-2026-2027.tsv"))) {
      LocalDate day = LocalDate.parse(row.split("\\t")[0]);
      expected.add(day);
      check(CalendarText.jp(day.getYear()).containsKey(day), "official Cabinet Office date " + day);
    }
    Set<LocalDate> actual = new TreeSet<>(CalendarText.jp(2026).keySet());
    actual.addAll(CalendarText.jp(2027).keySet());
    check(actual.equals(expected), "exactly matching the Cabinet Office dates for both years");
    ZonedDateTime local = ZonedDateTime.of(LocalDate.parse("2026-01-11"), LocalTime.of(12, 0), ny);
    check(
        local.withZoneSameInstant(jp).toLocalDate().equals(LocalDate.parse("2026-01-12")),
        "Tokyo date rolls ahead");
    check(
        events(local, local.withZoneSameInstant(jp)).stream().anyMatch(t -> t.contains("成人")),
        "holiday follows Japan local date");
    local = ZonedDateTime.of(LocalDate.parse("2026-11-26"), LocalTime.of(12, 0), ny);
    check(
        events(local, local.withZoneSameInstant(jp)).stream().anyMatch(t -> t.contains("感謝祭")),
        "U.S. holiday follows local date");
    check(events(local, local.withZoneSameInstant(jp)).size() >= 2, "holiday phrase variety");
    local = ZonedDateTime.of(LocalDate.parse("2026-12-02"), LocalTime.of(8, 0), ny);
    check(events(local, local.withZoneSameInstant(jp)).size() >= 5, "ordinary greeting variety");
    check(
        events(local, local.withZoneSameInstant(jp)).stream().anyMatch(t -> t.contains("ケイレブさん")),
        "optional name");
    check(ReadingText.kana("今日は春分の日。").equals("きょうはしゅんぶんのひ。"), "compound reading");
    check(ReadingText.kana("今日は今日。").equals("きょうはきょう。"), "all occurrences annotated");
    check(ReadingText.kana("天皇誕生日").equals("てんのうたんじょうび"), "longest match");
    check(
        Lexicon.search("habit").stream().anyMatch(w -> w.kanji.equals("習慣")), "starter definition");
    Set<String> annual = new HashSet<>();
    for (int day = 0; day < 730; day++)
      for (int hour = 0; hour < 24; hour += 6) {
        ZonedDateTime time = LocalDate.of(2026, 1, 1).plusDays(day).atTime(hour, 0).atZone(ny);
        for (int salt = 0; salt < 6; salt++)
          annual.add(CalendarText.greeting(time, time.withZoneSameInstant(jp), false, "", salt));
      }
    for (String line : annual)
      check(
          ReadingText.kana(line)
              .codePoints()
              .noneMatch(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.HAN),
          "full kana assistance for authored greeting " + line);
    System.out.println(count + " core assertions passed");
  }

  private static Set<String> events(ZonedDateTime local, ZonedDateTime jp) {
    Set<String> result = new HashSet<>();
    for (int i = 0; i < 10; i++) result.add(CalendarText.greeting(local, jp, false, "ケイレブ", i));
    return result;
  }

  static void check(boolean result, String label) {
    count++;
    if (!result) throw new AssertionError(label);
  }
}
