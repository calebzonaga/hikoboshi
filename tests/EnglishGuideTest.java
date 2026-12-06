package dev.kotoba.launcher;

final class EnglishGuideTest {
  public static void main(String[] args) {
    check("english".equals(EnglishGuide.MODE), "Language preference value");
    expect("読む", "Launch a supported reading app or open the in-app Reader.", "Read");
    expect("辞書", null, "Dictionary");
    expect("編集", "Edit shortcuts and reorder them.", "Edit");
    expect("設定", "Open the Home launcher settings.", "Settings");
    expect("電話", "電話", "Phone");
    expect("カメラ", "カメラ", "Camera");
    expect("バックアップを復元", "Replace your settings and notes from a backup.", "Restore backup");
    expect(" ‹  設定に戻る", null, "Back to Settings");
    expect("★ 復習", "Practice starred words only.", "Review");
    expect("ドット（１６×１６）", null, "Pixel font");
    expect("CRTフィルター", null, "CRT filter");
    expect("通知へのアクセス", "Open the system menu for notification access.", "Notification access");
    expect("表示する内容", "Content preview. This shows the currently selected content.", "Content preview");
    expect("地域の設定", "Location: choose the city nearest you.", "Location");
    expect("もう一度", "Again · repeat the action", "Again");
    expect("案内", "Tap any item to see its reading.", "");
    expect("案内", "A rather long caption should not wrap into the Japanese headline.", "");
    expect("検索 · Search", "Search", "");
    expect("検索・Find", "Find", "");
    expect("学", "Study icon", "");
    expect("★", "Review", "");
    expect("OK", "Close this message.", "");
    expect("Wi-Fi", "Wireless network", "");
    expect("CRT", "CRT filter", "");
    expect("新版", "完了。", "");
    expect(null, "Settings", "");
    expect("未知のラベル", null, "");
    check("CRTフィルター · CRT filter".equals(
        EnglishGuide.rowDescription("CRTフィルター", "CRTフィルター · CRT filter", "", true)),
        "Settings switch reads the visible English guide once");
    check("ダーク · Dark · 選択中".equals(
        EnglishGuide.rowDescription("ダーク", "ダーク · Dark", " · 選択中", true)),
        "Settings choice preserves selected status after the guide");
    check("ダーク · 選択中".equals(
        EnglishGuide.rowDescription("ダーク", "ダーク · Dark", " · 選択中", false)),
        "Other language modes preserve the original announcement");
    check("不明".equals(EnglishGuide.rowDescription("不明", null, "", true)),
        "Missing caption falls back to the Japanese title");
    System.out.println("EnglishGuideTest passed");
  }

  private static void expect(String label, String fallback, String wanted) {
    String actual = EnglishGuide.caption(label, fallback);
    check(wanted.equals(actual), label + " expected " + wanted + ", got " + actual);
  }

  private static void check(boolean condition, String label) {
    if (!condition) throw new AssertionError(label);
  }
}
