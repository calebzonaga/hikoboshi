package dev.kotoba.launcher;

/** Pure Java checks for keeping the source title separate from generated drawer text. */
public final class AppNamesRegression {
  public static void main(String[] args) {
    check("Google 翻訳", AppNames.japanese("Google 翻訳"));
    check("ＡＢＣ　銀行！", AppNames.japanese("ＡＢＣ　銀行！"));
    check(" Yahoo! ニュース ".trim(), AppNames.japanese(" Yahoo! ニュース "));
    check("ゲーム「か\u3099」", AppNames.japanese("ゲーム「か\u3099」"));
    check("𠮷", AppNames.japanese("𠮷"));
    check("ｶﾒﾗ", AppNames.japanese("ｶﾒﾗ"));
    check("👩‍👩‍👦 写真", AppNames.japanese("👩‍👩‍👦 写真"));
    check("Google 地図", AppNames.japanese("\u202eGoogle 地図\n"));
    check("Google フォト", AppNames.nativeJapaneseLabel("Google フォト", "Photos"));
    check("カメラ Pro", AppNames.nativeJapaneseLabel("Camera", "カメラ Pro"));
    check("", AppNames.nativeJapaneseLabel("Maps", "Google Maps"));
    check("地図", AppNames.japanese("Google Maps"));
    check("セ", AppInitial.of("設定", "セッテイ"));
    check("設", AppNames.favoriteGlyph("", "設定", "セ"));
    check("カ", AppNames.favoriteGlyph("カメラ", "カメラ", "カ"));
    check("レ", AppNames.favoriteGlyph("れんしゅう", "レンシュウ", "レ"));
    check("字", AppNames.favoriteGlyph("字", "アンキドロイド", "ア"));
    check("𠮷", AppNames.favoriteGlyph("𠮷野家", "𠮷野家", "ヨ"));
    check("ガ", AppNames.favoriteGlyph("ｶﾞ", "ゲーム", "ゲ"));
    check("ス", AppNames.favoriteGlyph("AB", "スポティファイ", "ス"));
    check("他", AppNames.favoriteGlyph("🎵", "♪", "・"));
    check("ギットハブ", AppNames.japanese("GitHub"));
    check("リンクトイン", AppNames.japanese("LinkedIn"));
    check("ファイアフォックス", AppNames.japanese("Mozilla Firefox"));
    check("ワンパスワード", AppNames.japanese("1Password"));
    check("ユーチューブ スタジオ", AppNames.japanese("YouTube Studio"));
    check("NHKニュース", AppNames.japanese("NHKニュース"));
    check("えぬえいちけー にゅーす", AppNames.appReading("NHKニュース", ""));
    check("ぐーぐる ほんやく", AppNames.appReading("Google　翻訳", ""));
    check("のりかえあんない", AppNames.appReading("乗り換え案内", ""));
    check("よしのや", AppNames.appReading("𠮷野家", ""));
    check("かすたむ", AppNames.appReading("Google フォト", "ｶｽﾀﾑ"));
    check("・", AppNames.indexInitial("雲梟", AppNames.appReading("雲梟", "")));
    check("雲", AppNames.drawerInitial("雲梟", AppNames.indexInitial("雲梟", "")));
    check(AppDrawerIndex.OTHER, AppDrawerIndex.kanaRow(AppNames.indexInitial("雲梟", ""), "雲梟"));
    check("か", AppDrawerIndex.kanaRow(AppNames.appReading("Google フォト", "")));
    check("え", AppNames.appReading("NHKニュース", "").substring(0, 1));
    check("カ", AppNames.indexInitial("Google フォト", AppNames.appReading("Google フォト", "カスタム")));
    check("ワ", AppNames.indexInitial("1Password", AppNames.appReading("1Password", "")));
    check("ド", AppNames.indexInitial("ドロップボックス", ""));
    checkKnownIcon("com.Ringotan", "リングタン", "リ", "書");
    checkKnownIcon("com.lagradost.cloudstream3", "CloudStream", "ク", "流");
    checkKnownIcon("com.lagradost.cloudstream3.prerelease", "CloudStream Beta", "ク", "流");
    checkKnownIcon("com.brave.browser", "ブレイブ", "ブ", "勇");
    checkKnownIcon("com.brave.browser_beta", "Brave Beta", "ブ", "勇");
    checkKnownIcon("com.brave.browser_nightly", "Brave Nightly", "ブ", "勇");
    checkKnownIcon("com.zarz.mornye", "Mornye", "モ", "響");
    checkKnownIcon("com.sec.android.app.myfiles", "マイファイル", "マ", "文");
    checkKnownIcon("com.google.android.apps.nbu.files", "Files by Google", "フ", "文");
    checkKnownIcon("com.google.android.documentsui", "ファイル", "フ", "文");
    checkKnownIcon("com.android.documentsui", "ファイル", "フ", "文");
    check("", AppNames.knownKanjiIcon(null));
    check("", AppNames.knownKanjiIcon("com.brave.browser.unofficial"));
    check("", AppNames.knownKanjiIcon("com.lagradost.cloudstream3.clone"));
    check("", AppNames.knownKanjiIcon("com.example.mornye"));
    check("フ", AppNames.drawerIcon("com.example.files", "Files", "フ"));
    check("文", AppNames.drawerIcon("com.example.viewer", "文書", "ブ"));
    check("別", AppNames.favoriteGlyph("別", "リングタン", "リ"));
    System.out.println("Drawer locale, exact reading, index and curated app icon checks passed");
  }

  private static void checkKnownIcon(String packageName, String label, String kana, String glyph) {
    check(glyph, AppNames.knownKanjiIcon(packageName));
    check(glyph, AppNames.drawerIcon(packageName, label, kana));
    check(glyph, AppNames.favoriteGlyph(AppNames.knownKanjiIcon(packageName), label, kana));
  }

  private static void check(String expected, String actual) {
    if (!expected.equals(actual))
      throw new AssertionError("Expected [" + expected + "] but got [" + actual + "]");
  }
}
