package dev.kotoba.launcher;

public class DrawerRowStyleTest {
  public static void main(String[] args) {
    DrawerRowStyle ruby = new DrawerRowStyle("ruby", true);
    DrawerRowStyle kana = new DrawerRowStyle("kana", false);
    DrawerRowStyle nativeText = new DrawerRowStyle("native", true);
    check(ruby.animate && !kana.animate, "Motion setting shared by all rows");
    check(!ruby.growForText, "Default font retains the exact row height");
    check(new DrawerRowStyle("ruby", true, 2f).growForText, "Large fonts can fit furigana");
    check(ruby.label("設定", "せってい").equals("設定"), "Ruby retains kanji");
    check(ruby.showReading("設定", "せってい"), "Ruby shows distinct reading");
    check(!ruby.showReading("メモ", "メモ"), "No duplicate ruby");
    check(!ruby.showReading("メモ", ""), "No blank ruby");
    check(kana.label("設定", "せってい").equals("せってい"), "Kana mode uses reading");
    check(kana.label("設定", "").equals("設定"), "Kana mode falls back to the title");
    check(!kana.showReading("設定", "せってい"), "No guide in kana mode");
    check(nativeText.label("設定", "せってい").equals("設定"), "Native mode retains kanji");
    check(!nativeText.showReading("設定", "せってい"), "No guide in native mode");
    check(!DrawerRowStyle.canPairInLandscape(689, 0, 1f), "Narrow window stays single column");
    check(DrawerRowStyle.canPairInLandscape(690, 0, 1f), "Standard phone landscape can pair");
    check(!DrawerRowStyle.canPairInLandscape(690, 140, 1f), "Cutouts can force one column");
    check(!DrawerRowStyle.canPairInLandscape(860, 0, 1.25f), "Larger lettering stays single column");
    check(DrawerRowStyle.canPairInLandscape(860, 80, .9f), "Wide safe group has two tracks");
    System.out.println("DrawerRowStyleTest: passed");
  }

  private static void check(boolean condition, String label) {
    if (!condition) throw new AssertionError(label);
  }
}
