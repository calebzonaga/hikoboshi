package dev.kotoba.launcher;
final class CrtFilterStyleTest {
  public static void main(String[] args) {
    if (!CrtFilterStyle.DEFAULT_ENABLED) throw new AssertionError("CRT must default to on");
    if (CrtFilterStyle.periodPixels(1) != 3 || CrtFilterStyle.periodPixels(2) != 5
        || CrtFilterStyle.periodPixels(3) != 7 || CrtFilterStyle.periodPixels(5) != 8)
      throw new AssertionError("Incorrect scanline spacing");
    for (int value : new int[] {CrtFilterStyle.SCANLINE, CrtFilterStyle.CORNER}) {
      if ((value & 0xffffff) != 0 || (value >>> 24) > 48 || (value >>> 24) == 0)
        throw new AssertionError("Filter should be dark-only and subtle");
    }
    System.out.println("CRT filter spacing and opacity checks passed");
  }
}
