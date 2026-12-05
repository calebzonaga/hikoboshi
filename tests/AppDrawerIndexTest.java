package dev.kotoba.launcher;

import java.util.Arrays;

public final class AppDrawerIndexTest {
  public static void main(String[] args) {
    if (KanaJump.clamp(600, 700, 300) != 400 || KanaJump.clamp(40, 100, 150) != 0
        || KanaJump.clamp(-16, 700, 300) != 0 || !KanaJump.isApproachingOrAt(400, 350, 400)
        || !KanaJump.isApproachingOrAt(375, 350, 400) || !KanaJump.isApproachingOrAt(450, 500, 400)
        || KanaJump.isApproachingOrAt(380, 400, 400) || KanaJump.isApproachingOrAt(420, 390, 400))
      throw new AssertionError("Kana jumps keep the requested highlight at clamped scroll limits");
    System.out.println("8 kana-jump boundary and smooth-scroll checks passed.");
    String[][] readings = {
        {"あ", "アマゾン"}, {"か", "がっこう"}, {"さ", "ジーメール"},
        {"た", "ディスコード"}, {"な", "ノート"}, {"は", "Ｐ", "パソコン"},
        {"ま", "メッセージ"}, {"や", "ュ"}, {"ら", "れんしゅう"}, {"わ", "ヲ"},
        {"あ", "ヴァイオリン"}, {"あ", "ｳﾞｧｲｵﾘﾝ"}, {"は", "  「ﾊﾟｰｸ」"},
        {"は", "は\u309a"}, {"た", "っぽい"}, {"わ", "ヷ"}, {"わ", "ん"},
        {"か", "ゕ"}, {"は", "ㇷ゚"}, {"さ", "🎮 シミュレーター"},
        {"あ", "ァ"}, {"わ", "ゎ"}, {"か", "𛄲"}, {"わ", "𛅧"},
        {"その他", "東京カメラ"}, {"た", "東京カメラ", "とうきょうカメラ"},
        {"その他", "CloudLab"}, {"その他", "1Password"}, {"その他", "ー…"},
        {"わ", null, "", "渡部", "わたなべ"}
    };
    for (String[] row : readings) {
      String[] candidates = Arrays.copyOfRange(row, 1, row.length);
      check(row[0], AppDrawerIndex.kanaRow(candidates), Arrays.toString(candidates));
    }
    String[] important = {
        "com.android.settings", "com.sec.android.app.camera", "com.sec.android.gallery3d",
        "com.google.android.apps.messaging", "com.samsung.android.dialer",
        "com.google.android.contacts", "com.samsung.android.calendar",
        "com.sec.android.app.clockpackage", "com.sec.android.app.myfiles",
        "com.sec.android.app.popupcalculator", "com.sec.android.app.sbrowser"
    };
    for (String pkg : important)
      check("★", AppDrawerIndex.sectionFor(pkg, "その他"), pkg);
    check("か", AppDrawerIndex.sectionFor("third.party.dialer", "カメラ"), "third-party alias");
    check("た", AppDrawerIndex.sectionFor("com.android.settings.fake", "でんわ"), "exact match");
    check("その他", AppDrawerIndex.sectionFor(null), "absent IDs and readings");
    check("★あかさたなはまやらわその他", String.join("", AppDrawerIndex.SECTION_ORDER), "section order");
    System.out.println((readings.length + important.length + 4) + " drawer index checks passed");
  }

  private static void check(String expected, String actual, String example) {
    if (!expected.equals(actual))
      throw new AssertionError(example + ": expected [" + expected + "], got [" + actual + "]");
  }
}
