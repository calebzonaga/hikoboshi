package dev.kotoba.launcher;

import java.text.Normalizer;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Offline Japanese labels for apps that do not ship a Japanese title. */
final class AppNames {
  private static final Map<String, String> TITLES = new HashMap<>();
  private static final Map<String, String> TITLE_READINGS = new HashMap<>();
  private static final Pattern WORDS = Pattern.compile("[A-Za-z]+(?:['’][A-Za-z]+)?|[0-9]+|[^A-Za-z0-9]+");
  static {
    register("設定", "settings", "system settings");
    register("時計", "clock", "desk clock", "alarm clock");
    register("電卓", "calculator", "calc");
    register("カメラ", "camera", "pixel camera");
    register("写真", "photos", "google photos");
    register("ギャラリー", "gallery");
    register("ファイル", "files", "my files", "file manager", "documents");
    register("ダウンロード", "downloads", "download manager");
    register("連絡先", "contacts", "address book");
    register("電話", "phone", "dialer");
    register("メッセージ", "messages", "messaging", "google messages", "samsung messages");
    register("カレンダー", "calendar", "google calendar");
    register("天気", "weather");
    register("メモ", "notes", "notepad");
    register("ボイスレコーダー", "voice recorder", "sound recorder", "recorder");
    register("音楽", "music", "music player");
    register("動画", "video", "videos", "video player");
    register("メール", "email", "mail");
    register("地図", "maps", "google maps");
    register("ブラウザー", "browser", "web browser");
    register("ユーチューブ", "youtube");
    register("ユーチューブ ミュージック", "youtube music");
    register("ユーチューブ スタジオ", "youtube studio");
    register("スポティファイ", "spotify");
    register("クローム", "chrome", "google chrome");
    register("サムスンインターネット", "samsung internet");
    register("ジーメール", "gmail");
    register("グーグル", "google");
    register("グーグル ドライブ", "google drive", "drive");
    register("グーグル ドキュメント", "google docs", "docs");
    register("グーグル スプレッドシート", "google sheets", "sheets");
    register("グーグル スライド", "google slides", "slides");
    register("グーグル キープ", "google keep", "keep notes");
    register("グーグル翻訳", "google translate", "translate");
    register("グーグル プレイ ストア", "google play store", "play store");
    register("ギャラクシーストア", "galaxy store");
    register("ギャラクシーウェアラブル", "galaxy wearable");
    register("サムスンノート", "samsung notes");
    register("サムスンヘルス", "samsung health");
    register("サムスンウォレット", "samsung wallet");
    register("スマートスイッチ", "smart switch");
    register("スマートシングス", "smartthings");
    register("セキュリティフォルダ", "secure folder");
    register("ゲームランチャー", "game launcher", "gaming hub");
    register("クイック共有", "quick share");
    register("サムスンメンバーズ", "samsung members");
    register("マイクロソフト", "microsoft");
    register("ワンドライブ", "onedrive", "one drive");
    register("アウトルック", "outlook");
    register("マイクロソフト チームズ", "microsoft teams", "teams");
    register("ワード", "word", "microsoft word");
    register("エクセル", "excel", "microsoft excel");
    register("パワーポイント", "powerpoint", "microsoft powerpoint");
    register("エッジ", "edge", "microsoft edge");
    register("チャットジーピーティー", "chatgpt");
    register("クロード", "claude");
    register("ジェミニ", "gemini");
    register("アンキドロイド", "ankidroid");
    register("れんしゅう", "renshuu");
    register("デュオリンゴ", "duolingo");
    register("キンドル", "kindle", "amazon kindle");
    register("リングタン", "ringotan");
    register("アマゾン", "amazon", "amazon shopping");
    register("インスタグラム", "instagram");
    register("フェイスブック", "facebook");
    register("メッセンジャー", "messenger");
    register("ワッツアップ", "whatsapp");
    register("シグナル", "signal");
    register("テレグラム", "telegram");
    register("ライン", "line");
    register("エックス", "x");
    register("ツイッター", "twitter");
    register("スレッズ", "threads");
    register("レディット", "reddit");
    register("ディスコード", "discord");
    register("スラック", "slack");
    register("ティックトック", "tiktok");
    register("スナップチャット", "snapchat");
    register("ネットフリックス", "netflix");
    register("ディズニープラス", "disney+", "disney plus");
    register("プライムビデオ", "prime video");
    register("ツイッチ", "twitch");
    register("ウーバー", "uber");
    register("ウーバーイーツ", "uber eats");
    register("ドアダッシュ", "doordash");
    register("ドロップボックス", "dropbox");
    register("ズーム", "zoom");
    register("キャンバ", "canva");
    register("ノーション", "notion");
    register("ギットハブ", "github");
    register("リンクトイン", "linkedin");
    register("ファイアフォックス", "firefox", "mozilla firefox");
    register("ブレイブ", "brave", "brave browser");
    register("ブルースカイ", "bluesky");
    register("オーディブル", "audible", "amazon audible");
    register("アドビ アクロバット", "adobe acrobat", "adobe acrobat reader", "acrobat reader");
    register("ビットウォーデン", "bitwarden");
    register("ワンパスワード", "1password");
    register("プロトンメール", "proton mail", "protonmail");
    register("タコボト", "takoboto", "takoboto japanese dictionary");
    register("ヨミタン", "yomitan");
    register("キャンバス", "canvas", "canvas student");
    register("オープンテーブル", "opentable");
    register("キューディー", "qd");
    register("キューアール", "qr");
    register("エーピーケー", "apk");
    register("ディーブイディー", "dvd");
    register("プレーヤー", "player");
    register("翻訳", "translator", "translation");
    register("辞書", "dictionary");
    register("単語帳", "flashcards", "vocabulary");
    register("手帳", "planner");
    register("家計簿", "budget");
    register("銀行", "bank");
    register("買い物", "shopping");
    register("懐中電灯", "flashlight", "torch");
    register("拡大鏡", "magnifier");
    register("認証", "authenticator");
    register("連携", "connect");
    register("テレビ", "tv");
    register("エーアイ", "ai");
    register("アンノウン", "unknown");
    register("カフェ", "cafe");

    // Exact native or mixed-script titles with established readings. Never treat an English
    // translation as proof of how an unfamiliar Japanese title is pronounced.
    reading("せってい", "設定");
    reading("でんたく", "電卓");
    reading("けいさんき", "計算機");
    reading("おんがく", "音楽");
    reading("ちず", "地図");
    reading("てんき", "天気");
    reading("てんきよほう", "天気予報");
    reading("どうが", "動画");
    reading("ほんやく", "翻訳");
    reading("たんごちょう", "単語帳");
    reading("とけい", "時計");
    reading("しゃしん", "写真");
    reading("でんわ", "電話");
    reading("れんらくさき", "連絡先");
    reading("よてい", "予定");
    reading("じしょ", "辞書");
    reading("じてん", "辞典");
    reading("のりかえあんない", "乗換案内", "乗り換え案内");
    reading("しんぶん", "新聞");
    reading("かけいぼ", "家計簿");
    reading("かいもの", "買い物");
    reading("かいちゅうでんとう", "懐中電灯");
    reading("かくだいきょう", "拡大鏡");
    reading("にんしょう", "認証");
    reading("れんけい", "連携");
    reading("ぐーぐる ふぉと", "Google フォト", "Googleフォト");
    reading("ぐーぐる ほんやく", "Google 翻訳", "Google翻訳", "グーグル翻訳");
    reading("ぐーぐる まっぷ", "Google マップ", "Googleマップ");
    reading("えぬえいちけー にゅーす", "NHK ニュース", "NHKニュース");
    reading("やふー にゅーす", "Yahoo! ニュース", "Yahoo!ニュース");
    reading("じぇいあーる ひがしにほん", "JR東日本", "JR 東日本");
    reading("よしのや", "吉野家", "𠮷野家");
    reading("わんぱすわーど", "1Password");
    reading("くいっくきょうゆう", "クイック共有");
  }

  private static void register(String label, String... keys) {
    for (String key : keys) TITLES.put(key, label);
  }

  private static String readingKey(String label) {
    return Normalizer.normalize(safeLabel(label), Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
  }

  private static void reading(String kana, String... labels) {
    for (String label : labels) TITLE_READINGS.put(readingKey(label), kana);
  }

  static String appReading(String label, String override) {
    String supplied = Normalizer.normalize(safeLabel(override), Normalizer.Form.NFKC);
    if (!supplied.isEmpty()) {
      StringBuilder hira = new StringBuilder();
      for (int i = 0; i < supplied.length(); i++) {
        char c = supplied.charAt(i);
        hira.append(c >= 'ァ' && c <= 'ヶ' ? (char) (c - 0x60) : c);
      }
      return hira.toString();
    }
    return TITLE_READINGS.getOrDefault(readingKey(label), "");
  }

  static String indexInitial(String label, String reading) {
    String initial = AppInitial.katakana(reading);
    if (!initial.isEmpty()) return initial;
    initial = AppInitial.katakana(safeLabel(label));
    return initial.isEmpty() ? "・" : initial;
  }

  static boolean hasJapanese(String label) {
    if (label == null) return false;
    for (int at = 0; at < label.length();) {
      int c = label.codePointAt(at);
      at += Character.charCount(c);
      Character.UnicodeScript script = Character.UnicodeScript.of(c);
      if (script == Character.UnicodeScript.HIRAGANA
          || script == Character.UnicodeScript.KATAKANA
          || script == Character.UnicodeScript.HAN) return true;
    }
    return false;
  }

  /**
   * Prefer the label loaded for the Japanese locale, then an already Japanese current label.
   * Han-only titles are ambiguous without a reading, so preserve their spelling rather than guess.
   * Empty means the caller should use its curated or transliterated fallback.
   */
  static String nativeJapaneseLabel(String japaneseResource, String currentLabel) {
    String localized = safeLabel(japaneseResource);
    if (hasJapanese(localized)) return localized;
    String current = safeLabel(currentLabel);
    return hasJapanese(current) ? current : "";
  }

  static String safeLabel(String value) {
    if (value == null) return "";
    StringBuilder result = new StringBuilder();
    for (int at = 0, seen = 0; at < value.length() && seen < 128; seen++) {
      int c = value.codePointAt(at);
      at += Character.charCount(c);
      int type = Character.getType(c);
      if ((Character.isWhitespace(c) && type != Character.SPACE_SEPARATOR)
          || type == Character.LINE_SEPARATOR || type == Character.PARAGRAPH_SEPARATOR) {
        result.append(' ');
      } else if (!Character.isISOControl(c) && type != Character.SURROGATE
          && (type != Character.FORMAT || c == '\u200c' || c == '\u200d')) {
        result.appendCodePoint(c);
      }
    }
    return result.toString().trim();
  }

  static boolean hasNonLatinLetters(String label) {
    for (int at = 0; at < label.length();) {
      int c = label.codePointAt(at);
      at += Character.charCount(c);
      if (Character.isLetter(c) && Character.UnicodeScript.of(c) != Character.UnicodeScript.LATIN)
        return true;
    }
    return false;
  }

  /** Optional, curated icon art. Exact package matches never rename or reindex an app. */
  static String knownKanjiIcon(String packageName) {
    if (packageName == null) return "";
    switch (packageName) {
      case "com.Ringotan":
        return "書"; // Kanji handwriting.
      case "com.lagradost.cloudstream3":
      case "com.lagradost.cloudstream3.prerelease":
        return "流"; // Streaming.
      case "com.brave.browser":
      case "com.brave.browser_beta":
      case "com.brave.browser_nightly":
        return "勇"; // Brave.
      case "com.zarz.mornye":
        return "響"; // Resonance.
      case "com.sec.android.app.myfiles":
      case "com.google.android.apps.nbu.files":
      case "com.google.android.documentsui":
      case "com.android.documentsui":
        return "文"; // Files and documents.
      default:
        return "";
    }
  }

  static String drawerIcon(String packageName, String label, String kanaInitial) {
    String icon = knownKanjiIcon(packageName);
    return icon.isEmpty() ? drawerInitial(label, kanaInitial) : icon;
  }

  // Kanji is a meaningful part of a native label, not a reading to turn into katakana.
  static String drawerInitial(String label, String kanaInitial) {
    String title = safeLabel(label);
    for (int at = 0; at < title.length();) {
      int cp = title.codePointAt(at);
      at += Character.charCount(cp);
      if (Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN)
        return new String(Character.toChars(cp));
      if (Character.isLetterOrDigit(cp)) break;
    }
    return kanaInitial;
  }

  /** A Favorites face uses one kanji or katakana, never the full title or artwork. */
  static String favoriteGlyph(String preferred, String label, String kanaInitial) {
    String glyph = japaneseInitial(preferred);
    if (!glyph.isEmpty()) return glyph;
    glyph = japaneseInitial(drawerInitial(label, kanaInitial));
    return glyph.isEmpty() ? "他" : glyph;
  }

  private static String japaneseInitial(String input) {
    String normalized = Normalizer.normalize(input == null ? "" : input, Normalizer.Form.NFKC).trim();
    if (normalized.isEmpty()) return "";
    int cp = normalized.codePointAt(0);
    if (Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN)
      return new String(Character.toChars(cp));
    return AppInitial.katakana(normalized);
  }

  static String japanese(String label) {
    String sanitized = safeLabel(label);
    if (hasJapanese(sanitized)) return sanitized;
    String value = Normalizer.normalize(sanitized, Normalizer.Form.NFKC).trim();
    StringBuilder normalized = new StringBuilder();
    boolean latinBefore = false;
    for (int at = 0; at < value.length();) {
      int c = value.codePointAt(at);
      at += Character.charCount(c);
      int type = Character.getType(c);
      boolean mark = type == Character.NON_SPACING_MARK || type == Character.COMBINING_SPACING_MARK
          || type == Character.ENCLOSING_MARK;
      if (mark && latinBefore) continue;
      latinBefore = c < 128 ? Character.isLetter(c) :
          Character.UnicodeScript.of(c) == Character.UnicodeScript.LATIN;
      if (latinBefore && c >= 128) {
        String decomposed = Normalizer.normalize(new String(Character.toChars(c)), Normalizer.Form.NFD);
        normalized.append(decomposed.replaceAll("[\\u0300-\\u036f]+", ""));
      } else normalized.appendCodePoint(c);
    }
    value = normalized.toString();
    String fixed = TITLES.get(value.toLowerCase(Locale.ROOT));
    if (fixed != null) return fixed;
    // There is no Japanese source title, so build one from the candidate text.
    value = value.replaceAll("([a-z])([A-Z][a-z])", "$1 $2");
    Matcher words = WORDS.matcher(value);
    StringBuilder out = new StringBuilder();
    while (words.find()) {
      String word = words.group();
      if (word.matches("[A-Za-z].*")) {
        String known = TITLES.get(word.toLowerCase(Locale.ROOT));
        out.append(known != null ? known : kana(word));
      } else if (word.trim().isEmpty()) {
        if (out.length() > 0) out.append(' ');
      } else out.append(word);
    }
    String result = out.toString().trim();
    return result.isEmpty() ? "アプリ" : result;
  }

  private static final String[] PHRASES = {
      "tion:ション","sion:ジョン","ture:チャー","sure:ジャー","tch:ッチ","igh:アイ",
      "phone:フォン","photo:フォト","night:ナイト","light:ライト","right:ライト",
      "share:シェア","ware:ウェア","work:ワーク","world:ワールド","name:ネーム",
      "game:ゲーム","book:ブック","face:フェイス","note:ノート","home:ホーム",
      "news:ニュース","life:ライフ","live:ライブ","line:ライン","drive:ドライブ",
      "time:タイム","fine:ファイン","care:ケア","store:ストア","food:フード",
      "studio:スタジオ","search:サーチ","chat:チャット","mail:メール","push:プッシュ",
      "watch:ウォッチ","track:トラック","water:ウォーター","sound:サウンド",
      "audio:オーディオ","stream:ストリーム","cloud:クラウド","smart:スマート",
      "shop:ショップ","scan:スキャン","snap:スナップ","sync:シンク",
      "school:スクール","study:スタディ","bank:バンク","link:リンク","play:プレイ",
      "check:チェック","test:テスト","sport:スポーツ","score:スコア","daily:デイリー",
      "wrap:ラップ","fruit:フルーツ","blue:ブルー","green:グリーン",
      "train:トレイン","trip:トリップ","city:シティ","desk:デスク","pixel:ピクセル",
      "pro:プロ","plus:プラス","mini:ミニ","max:マックス","free:フリー",
      "she:シー","sh:シュ","ch:チ","ph:フ","th:ス","ck:ク","qu:ク","wh:ホ",
      "ee:イー","oo:ウー","ea:イー","ai:エイ","ay:エイ","ow:オー","oa:オー",
      "ou:アウ","oi:オイ","oy:オイ","au:オー","aw:オー","ar:アー","er:アー",
      "or:オー","ir:アー","ur:アー","ng:ング","wr:ル","kn:ン",
  };
  private static final String ALPHABET = "abcdefghijklmnopqrstuvwxyz";
  private static final String[] LETTER = {"エー","ビー","シー","ディー","イー","エフ","ジー","エイチ",
      "アイ","ジェイ","ケー","エル","エム","エヌ","オー","ピー","キュー","アール","エス",
      "ティー","ユー","ブイ","ダブリュー","エックス","ワイ","ゼット"};
  private static final String[] TAIL = {"ア","ブ","ク","ド","エ","フ","グ","ハ","イ","ジ","ク","ル",
      "ム","ン","オ","プ","ク","ル","ス","ト","ウ","ヴ","ウ","ックス","イ","ズ"};
  private static final String[] CV = {"ア イ ウ エ オ","バ ビ ブ ベ ボ","カ キ ク ケ コ",
      "ダ ディ ドゥ デ ド","ア イ ウ エ オ","ファ フィ フ フェ フォ","ガ ギ グ ゲ ゴ",
      "ハ ヒ フ ヘ ホ","ア イ ウ エ オ","ジャ ジ ジュ ジェ ジョ","カ キ ク ケ コ",
      "ラ リ ル レ ロ","マ ミ ム メ モ","ナ ニ ヌ ネ ノ","ア イ ウ エ オ","パ ピ プ ペ ポ",
      "クァ クィ ク クェ クォ","ラ リ ル レ ロ","サ シ ス セ ソ","タ ティ トゥ テ ト",
      "ア イ ウ エ オ","ヴァ ヴィ ヴ ヴェ ヴォ","ワ ウィ ウ ウェ ウォ",
      "ザ ジ ズ ゼ ゾ","ヤ イ ユ イェ ヨ","ザ ジ ズ ゼ ゾ"};
  private static final Pattern ALL_CAPS = Pattern.compile("[A-Z]{1,5}");
  private static final String VOWELS = "aiueo";

  private static String kana(String display) {
    String raw = display.toLowerCase(Locale.ROOT).replace("'", "").replace("’", "");
    StringBuilder out = new StringBuilder();
    if (ALL_CAPS.matcher(display).matches()) {
      for (int i = 0; i < raw.length(); i++)
        out.append(LETTER[ALPHABET.indexOf(raw.charAt(i))]);
      return out.toString();
    }
    for (int i = 0; i < raw.length();) {
      char c = raw.charAt(i);
      int n = ALPHABET.indexOf(c);
      if (n < 0) { i++; continue; }
      String match = null;
      for (String phrase : PHRASES) {
        int split = phrase.indexOf(':');
        if (raw.regionMatches(i, phrase, 0, split)) {
          // At the start of a syllable, combine sh/ch/th/ph with the following vowel.
          if (split == 2 && i + 2 < raw.length() && VOWELS.indexOf(raw.charAt(i + 2)) >= 0 &&
              (phrase.startsWith("sh:") || phrase.startsWith("ch:") ||
                  phrase.startsWith("th:") || phrase.startsWith("ph:"))) {
            String syllables = phrase.startsWith("sh:") ? "シャ シ シュ シェ ショ" :
                phrase.startsWith("ch:") ? "チャ チ チュ チェ チョ" :
                phrase.startsWith("ph:") ? "ファ フィ フ フェ フォ" : "サ シ ス セ ソ";
            out.append(syllables.split(" ")[VOWELS.indexOf(raw.charAt(i + 2))]);
            i += 3;
          } else {
            out.append(phrase.substring(split + 1));
            i += split;
          }
          match = phrase;
          break;
        }
      }
      if (match != null) continue;
      if (VOWELS.indexOf(c) >= 0) {
        boolean silentE = c == 'e' && i == raw.length() - 1 && raw.length() > 2;
        if (!silentE) out.append("アイウエオ".charAt(VOWELS.indexOf(c)));
        i++;
        continue;
      }
      if (i + 1 < raw.length()) {
        char next = raw.charAt(i + 1);
        int v = VOWELS.indexOf(next);
        if (v >= 0) {
          int row = c == 'c' && (next == 'e' || next == 'i') ? ALPHABET.indexOf('s')
              : c == 'g' && next == 'e' ? ALPHABET.indexOf('j') : n;
          if (next == 'e' && i + 2 == raw.length() && i > 1)
            out.append(TAIL[n]);
          else out.append(CV[row].split(" ")[v]);
          i += 2;
          continue;
        }
        if (next == c) {
          if ("ckpt".indexOf(c) >= 0) out.append('ッ');
          i++;
          continue;
        }
      }
      out.append(TAIL[n]);
      i++;
    }
    return out.length() == 0 ? display : out.toString();
  }
}
