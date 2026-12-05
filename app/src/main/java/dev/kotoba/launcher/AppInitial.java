package dev.kotoba.launcher;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Map;
import java.util.HashMap;

/** Derives a launcher glyph from a supplied reading or a name. No generic ア fallback. */
final class AppInitial {
  static String katakana(String input) {
    String normalized = Normalizer.normalize(input, Normalizer.Form.NFKC).trim();
    for (int i = 0; i < normalized.length();) {
      int c = normalized.codePointAt(i);
      if (c >= 'ぁ' && c <= 'ゖ') return new String(Character.toChars(c + 0x60));
      if (c >= 'ァ' && c <= 'ヺ') return new String(Character.toChars(c));
      if (Character.isLetterOrDigit(c)) break;
      i += Character.charCount(c);
    }
    return "";
  }

  private static final Map<String, String> READINGS = new HashMap<>();
  static {
    READINGS.put("連携", "レンケイ");
    READINGS.put("翻訳", "ホンヤク");
    READINGS.put("単語帳", "タンゴチョウ");
    READINGS.put("手帳", "テチョウ");
    READINGS.put("家計簿", "カケイボ");
    READINGS.put("買い物", "カイモノ");
    READINGS.put("懐中電灯", "カイチュウデントウ");
    READINGS.put("拡大鏡", "カクダイキョウ");
    READINGS.put("認証", "ニンショウ");
    READINGS.put("音声", "オンセイ");
    READINGS.put("録音", "ロクオン");
    READINGS.put("学習", "ガクシュウ");
    READINGS.put("読書", "ドクショ");
    READINGS.put("漫画", "マンガ");
    READINGS.put("天気予報", "テンキヨホウ");
    READINGS.put("交通", "コウツウ");
    READINGS.put("乗換案内", "ノリカエアンナイ");
    READINGS.put("乗換", "ノリカエ");
    READINGS.put("地下鉄", "チカテツ");
    READINGS.put("予約", "ヨヤク");
    READINGS.put("健康", "ケンコウ");
    READINGS.put("歩数", "ホスウ");
    READINGS.put("睡眠", "スイミン");
    READINGS.put("仕事", "シゴト");
    READINGS.put("学校", "ガッコウ");
    READINGS.put("大学", "ダイガク");
    READINGS.put("新聞", "シンブン");
    READINGS.put("番組", "バングミ");
    READINGS.put("無料", "ムリョウ");
    READINGS.put("動画編集", "ドウガヘンシュウ");
    READINGS.put("書類", "ショルイ");
    READINGS.put("文書", "ブンショ");
    READINGS.put("辞典", "ジテン");
    READINGS.put("日本語", "ニホンゴ");
    READINGS.put("日本", "ニホン");
    READINGS.put("英語", "エイゴ");
    READINGS.put("手書き", "テガキ");
    READINGS.put("漢字", "カンジ");
    READINGS.put("入力", "ニュウリョク");
    READINGS.put("共有", "キョウユウ");
    READINGS.put("連絡", "レンラク");
    READINGS.put("時計", "トケイ");
    READINGS.put("電子", "デンシ");
    READINGS.put("地図", "チズ");
    READINGS.put("決済", "ケッサイ");
    READINGS.put("支払い", "シハライ");
    READINGS.put("写真", "シャシン");
    READINGS.put("保存", "ホゾン");
    READINGS.put("転送", "テンソウ");
    READINGS.put("投資", "トウシ");
    READINGS.put("株", "カブ");
    READINGS.put("配達", "ハイタツ");
    READINGS.put("注文", "チュウモン");
    READINGS.put("設定", "セッテイ");
    READINGS.put("電話", "デンワ");
    READINGS.put("連絡先", "レンラクサキ");
    READINGS.put("予定", "ヨテイ");
    READINGS.put("計算機", "ケイサンキ");
    READINGS.put("電卓", "デンタク");
    READINGS.put("音楽", "オンガク");
    READINGS.put("天気", "テンキ");
    READINGS.put("動画", "ドウガ");
    READINGS.put("辞書", "ジショ");
    READINGS.put("検索", "ケンサク");
    READINGS.put("銀行", "ギンコウ");
    READINGS.put("Chrome", "クローム");
    READINGS.put("Google Maps", "グーグルマップ");
    READINGS.put("Dropbox", "ドロップボックス");
    READINGS.put("Spotify", "スポティファイ");
    READINGS.put("Files", "ファイル");
    READINGS.put("Photos", "フォト");
    READINGS.put("Phone", "フォン");
    READINGS.put("Calendar", "カレンダー");
    READINGS.put("Clock", "クロック");
    READINGS.put("Settings", "セッティング");
    READINGS.put("Maps", "マップ");
    READINGS.put("YouTube", "ユーチューブ");
    READINGS.put("Gmail", "ジーメール");
    READINGS.put("ChatGPT", "チャットジーピーティー");
    READINGS.put("Slack", "スラック");
    READINGS.put("Discord", "ディスコード");
    READINGS.put("Reddit", "レディット");
    READINGS.put("Instagram", "インスタグラム");
    READINGS.put("WhatsApp", "ワッツアップ");
    READINGS.put("TikTok", "ティックトック");
    READINGS.put("Netflix", "ネットフリックス");
    READINGS.put("X", "エックス");
    READINGS.put("Xbox", "エックスボックス");
    READINGS.put("QR", "キューアール");
    READINGS.put("Amazon", "アマゾン");
    READINGS.put("Apple", "アップル");
    READINGS.put("OneDrive", "ワンドライブ");
    READINGS.put("Outlook", "アウトルック");
    READINGS.put("Uber", "ウーバー");
    READINGS.put("LINE", "ライン");
    READINGS.put("AnkiDroid", "アンキドロイド");
    READINGS.put("Renshuu", "レンシュウ");
    READINGS.put("Galaxy Store", "ギャラクシーストア");
    READINGS.put("Play Store", "プレイストア");
    READINGS.put("Calculator", "カルキュレーター");
    READINGS.put("Camera", "カメラ");
    READINGS.put("Gallery", "ギャラリー");
    READINGS.put("Contacts", "コンタクト");
    READINGS.put("Messages", "メッセージ");
    READINGS.put("Notes", "ノート");
    READINGS.put("Browser", "ブラウザー");
  }

  private static final String[][] PREFIX = {
    {"screen", "ス"}, {"snap", "ス"}, {"stack", "ス"}, {"street", "ス"}, {"stream", "ス"},
    {"smart", "ス"}, {"share", "シ"}, {"shop", "シ"}, {"sheet", "シ"}, {"ship", "シ"},
    {"phone", "フ"}, {"photo", "フ"}, {"phon", "フ"}, {"phys", "フ"},
    {"christ", "ク"}, {"chrome", "ク"}, {"chron", "ク"}, {"che", "チ"}, {"cha", "チ"},
    {"chi", "チ"}, {"cho", "チ"}, {"chu", "チ"}, {"cloud", "ク"}, {"cle", "ク"},
    {"pla", "プ"}, {"pre", "プ"}, {"pro", "プ"}, {"bro", "ブ"}, {"bra", "ブ"},
    {"dra", "ド"}, {"dri", "ド"}, {"tra", "ト"}, {"tri", "ト"}, {"tre", "ト"},
    {"geo", "ジ"}, {"gem", "ジ"}, {"git", "ギ"}, {"gen", "ジ"},
    {"cy", "サ"}, {"ci", "シ"}, {"ce", "セ"}, {"you", "ユ"}, {"yout", "ユ"},
    {"qua", "ク"}, {"que", "ク"}, {"qui", "ク"}, {"ou", "ア"}, {"au", "オ"},
    {"ai", "ア"}, {"ay", "エ"}, {"who", "フ"}, {"wha", "ワ"}, {"whe", "ホ"},
    {"the", "ザ"}, {"tha", "ザ"}, {"than", "サ"}, {"thi", "シ"}, {"tho", "ソ"},
  };

  private static final String ROMAN = "bcdfghjklmnpqrstvwxyz";
  private static final String[] SYLLABLES = {
    "バビブベボ", "カキクケコ", "ダディデド", "ファフフェフォ", "ガギグゲゴ",
    "ハヒフヘホ", "ジャジジュジェジョ", "カキクケコ", "ラリルレロ",
    "マミムメモ", "ナニヌネノ", "パピプペポ", "カキクケコ", "ラリルレロ",
    "サシスセソ", "タチツテト", "ヴァヴィヴヴェヴォ", "ワウィウウェウォ",
    "ザジズゼゾ", "ヤイユイヨ", "ザジズゼゾ"
  };
  private static final String[] CONSONANT = {
    "ブ","ク","ド","フ","グ","ハ","ジ","ク","ル","ム","ン","プ","ク","ル","ス","ト","ヴ","ウ","エ","ヤ","ズ"
  };

  static String of(String name, String reading) {
    String fromReading = katakana(reading);
    if (!fromReading.isEmpty()) return fromReading;
    String direct = katakana(name);
    if (!direct.isEmpty()) return direct;
    String normalized = Normalizer.normalize(name, Normalizer.Form.NFKC)
        .replaceFirst("^[^\\p{L}\\p{N}]+", "");
    for (var entry : READINGS.entrySet())
      if (normalized.equalsIgnoreCase(entry.getKey())) return entry.getValue().substring(0, 1);
    String best = "", readingMatch = "";
    for (var entry : READINGS.entrySet()) {
      String key = entry.getKey();
      if (key.length() > best.length() && key.charAt(0) > 127 && normalized.startsWith(key)) {
        best = key;
        readingMatch = entry.getValue();
      }
    }
    if (!readingMatch.isEmpty()) return readingMatch.substring(0, 1);
    String lower = Normalizer.normalize(normalized, Normalizer.Form.NFD)
        .replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT);
    for (String[] entry : PREFIX) if (lower.startsWith(entry[0])) return entry[1];
    if (lower.isEmpty()) return "・";
    char first = lower.charAt(0);
    int vowel = "aiueo".indexOf(first);
    if (vowel >= 0) return "アイウエオ".substring(vowel, vowel + 1);
    int idx = ROMAN.indexOf(first);
    if (idx < 0) return normalized.substring(0, normalized.offsetByCodePoints(0, 1));
    // A native initial is preferable to a fabricated kana for an unrecognized writing system.
    if (normalized.matches("[A-Z]{2,5}(\\b.*)?")) {
      String[] letters = {"エ","ビ","シ","デ","イ","エ","ジ","エ","ア","ジ","ケ","エ","エ",
        "エ","オ","ピ","キ","ア","エ","テ","ユ","ブ","ダ","エ","ワ","ゼ"};
      return letters[first - 'a'];
    }
    if (lower.length() == 1) return CONSONANT[idx];
    int v = "aiueo".indexOf(lower.charAt(1));
    if (v < 0) return CONSONANT[idx];
    if (first == 'd') return new String[]{"ダ","デ","ド","デ","ド"}[v];
    if (first == 'f') return "フ";
    if (first == 'j') return "ジ";
    if (first == 'v') return "ヴ";
    if (first == 'w') return v == 0 ? "ワ" : "ウ";
    return SYLLABLES[idx].substring(v, v + 1);
  }
}
