package dev.kotoba.launcher;

import java.text.Normalizer;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Compact, optional English glosses above launcher-owned Japanese controls. */
final class EnglishGuide {
  static final String MODE = "english";
  private static final int MAX_CAPTION = 27;
  private static final Pattern LEADING_MARKS = Pattern.compile("^[\\s✓✔★☆‹›〈〉←→＋+−–—]+");
  private static final Pattern SPACE = Pattern.compile("[\\s\\p{Z}]+");
  private static final Pattern EXPLANATION = Pattern.compile(
      "(?:[.!?](?:\\s|$)|:(?=\\s)|[;；。！？：\\n\\r]|\\s[·•–—|]\\s)");
  private static final Pattern PROSE_START = Pattern.compile(
      "^(?:tap|hold|press|swipe|pull|try|you|your|this|these|when|if|while|whether|the app|use your|choose which)(?:\\b|$)",
      Pattern.CASE_INSENSITIVE);
  private static final Pattern LATIN = Pattern.compile("[A-Za-z]");
  private static final Pattern ENGLISH_TITLE = Pattern.compile("[A-Za-z][A-Za-z /&'’().-]+");
  private static final Map<String, String> CAPTIONS = new HashMap<>();

  static {
    add("Home", "ホーム", "ホーム画面");
    add("Edit", "編集");
    add("Edit Home", "ホーム編集");
    add("Settings", "設定");
    add("Phone", "電話");
    add("Contacts", "連絡先");
    add("Camera", "カメラ");
    add("Calendar", "カレンダー");
    add("Gallery", "ギャラリー");
    add("Clock", "時計");
    add("Files", "ファイル");
    add("Messages", "メッセージ");
    add("Back to Settings", "設定に戻る");
    add("Back to Search", "検索に戻る");
    add("Back to Words", "言葉に戻る");
    add("Apps", "アプリ", "アプリ一覧", "アプリ一覧を開く");
    add("Favorites", "よく使うアプリ");
    add("Choose apps", "アプリを選ぶ");
    add("Search", "検索");
    add("Words", "言葉", "ことば");
    add("Saved Words", "保存した言葉");
    add("Read", "読む", "文章を読む");
    add("Dictionary", "辞書");
    add("Study", "学ぶ");
    add("Story", "物語");
    add("Notes", "メモ", "学習メモ");
    add("Greeting", "ご挨拶");
    add("Tokyo", "東京");
    add("Local", "現地");
    add("Home city", "ホーム都市");
    add("Choose city", "都市を選ぶ");
    add("Weather", "天気");
    add("Season", "季節");
    add("Clock", "時刻");
    add("Morning", "朝");
    add("Afternoon", "昼");
    add("Night", "夜");
    add("Spring", "春");
    add("Summer", "夏");
    add("Autumn", "秋");
    add("Winter", "冬");
    add("Layout", "画面配置");
    add("Appearance", "外観");
    add("Appearance sample", "外観の見本");
    add("Language", "言語設定");
    add("Sound & interaction", "音と操作");
    add("Permissions", "権限と連携");
    add("Playback", "再生");
    add("Data & backups", "データ");
    add("Palette", "配色", "テーマの色");
    add("Blue gray", "青灰");
    add("Ink black", "墨");
    add("Forest green", "深緑");
    add("Sand", "砂色");
    add("Display mode", "表示モード");
    add("Dark", "ダーク");
    add("Light", "ライト");
    add("Use system theme", "システム");
    add("Follow the clock", "時刻に合わせる");
    add("Seasonal colors", "季節の色");
    add("CRT filter", "CRTフィルター");
    add("OLED black", "OLEDブラック");
    add("Typeface", "文字の書体");
    add("Standard", "標準");
    add("Pixel font", "ドット（16×16）");
    add("English guides", "英語ガイド", "英語のガイド");
    add("Kana readings", "振り仮名", "ふりがな");
    add("Show readings", "読みを表示", "読み方を表示", "振り仮名を表示");
    add("Hide readings", "読み方を隠す");
    add("Kana", "ひらがな");
    add("Kanji", "漢字");
    add("Name", "名前", "アプリの名前");
    add("Sound effects", "操作音");
    add("Haptics", "操作時の振動");
    add("Try haptics", "振動を試す");
    add("Animations", "アニメーション");
    add("Volume", "音量");
    add("Default Home app", "ホームアプリ");
    add("Notification access", "通知へのアクセス");
    add("Playback wave", "波打つ再生バー");
    add("Mini visualizer", "ミニビジュアライザー");
    add("Slider side", "スライダーの位置");
    add("Left", "左");
    add("Right", "右");
    add("Help", "使い方");
    add("Updates", "アプリの更新");
    add("Save backup", "バックアップを保存");
    add("Restore backup", "バックアップを復元");
    add("Save backup first", "先に現在のデータを保存");
    add("Add", "追加");
    add("Remove", "外す");
    add("Remove saved word", "保存を解除");
    add("Restore", "復元");
    add("Save", "保存");
    add("Saved", "保存済み");
    add("Undo", "元に戻す");
    add("Reset", "リセット");
    add("Review", "復習");
    add("Quick review", "1分復習");
    add("All", "すべて");
    add("Other", "その他");
    add("Done", "完了");
    add("Close", "閉じる");
    add("Back", "戻る");
    add("Details", "詳細");
    add("Later", "後で");
    add("Download", "ダウンロード");
    add("Open permission", "権限を開く");
    add("Show on Home", "ホームに表示");
  }

  private EnglishGuide() {}

  private static void add(String english, String... labels) {
    for (String label : labels) CAPTIONS.put(labelKey(label), english);
  }

  static String caption(CharSequence japanese, String englishFallback) {
    if (japanese == null) return "";
    String label = labelKey(japanese.toString());
    String known = CAPTIONS.get(label);
    if (known != null) return known;
    boolean hasJapanese = label.codePoints().anyMatch(cp -> {
      Character.UnicodeScript script = Character.UnicodeScript.of(cp);
      return script == Character.UnicodeScript.HAN || script == Character.UnicodeScript.HIRAGANA
          || script == Character.UnicodeScript.KATAKANA;
    });
    if (!hasJapanese || alreadyBilingual(label)) return "";
    // Alphabet letters and standalone app/section icon glyphs are decoration, not labels.
    if (label.codePointCount(0, label.length()) < 2 || englishFallback == null) return "";
    String fallback = EXPLANATION.split(englishFallback.trim(), 2)[0].trim();
    fallback = SPACE.matcher(fallback).replaceAll(" ").trim();
    if (fallback.length() < 2 || fallback.length() > MAX_CAPTION || PROSE_START.matcher(fallback).find()
        || !LATIN.matcher(fallback).find() || duplicate(label, fallback)) return "";
    return fallback;
  }

  /** Reuse the same combined label as the visual caption; let the control own its status. */
  static String rowDescription(String japanese, CharSequence captionedLabel, String suffix,
      boolean useEnglishGuides) {
    CharSequence label = useEnglishGuides && captionedLabel != null && captionedLabel.length() > 0
        ? captionedLabel : japanese;
    return label.toString() + suffix;
  }

  private static String labelKey(String label) {
    return LEADING_MARKS.matcher(Normalizer.normalize(label, Normalizer.Form.NFKC).trim())
        .replaceFirst("").trim();
  }

  private static boolean alreadyBilingual(String label) {
    if (label.indexOf('·') < 0 && label.indexOf('•') < 0 && label.indexOf('・') < 0) return false;
    for (String piece : label.split("[·•・]", -1))
      if (ENGLISH_TITLE.matcher(piece.trim()).matches()) return true;
    return false;
  }

  private static boolean duplicate(String label, String fallback) {
    String title = label.toLowerCase(Locale.ROOT);
    String caption = fallback.toLowerCase(Locale.ROOT);
    return title.equals(caption) || (caption.length() >= 3 && title.contains(caption));
  }
}
