package dev.kotoba.launcher;

public final class JishoDeskTest {
  public static void main(String[] args) {
    check(JishoDesk.palette(true, true) == JishoDesk.PAPER, "OLED option does not recolor light mode");
    check(JishoDesk.palette(false, true).page == 0xff000000, "OLED results are true black");
    check(JishoDesk.palette(false, false) == JishoDesk.INK, "ordinary dark uses a deep ink tint");
    for (JishoDesk desk : new JishoDesk[] {JishoDesk.PAPER, JishoDesk.INK, JishoDesk.OLED}) {
      for (int background : new int[] {desk.page, desk.field}) {
        contrast(desk.ink, background);
        contrast(desk.muted, background);
        contrast(desk.accent, background);
      }
      contrast(desk.tabInk, desk.accent);
    }
    System.out.println("Jisho light, dark and OLED palettes maintain 4.5:1 text contrast.");
  }

  private static void contrast(int fg, int bg) {
    double a = luminance(fg), b = luminance(bg);
    check((Math.max(a, b) + .05) / (Math.min(a, b) + .05) >= 4.5,
        Integer.toHexString(fg) + " against " + Integer.toHexString(bg));
  }

  private static double luminance(int rgb) {
    return .2126 * linear(rgb >> 16 & 255) + .7152 * linear(rgb >> 8 & 255)
        + .0722 * linear(rgb & 255);
  }

  private static double linear(int component) {
    double value = component / 255.0;
    return value <= .04045 ? value / 12.92 : Math.pow((value + .055) / 1.055, 2.4);
  }

  private static void check(boolean accepted, String label) {
    if (!accepted) throw new AssertionError(label);
  }
}
