package dev.kotoba.launcher;

public final class PixelCoverSizeTest {
  private static void expect(int w, int h, int expectedW, int expectedH) {
    int actualW = PixelCoverSize.width(w, h);
    int actualH = PixelCoverSize.height(w, h);
    if (actualW != expectedW || actualH != expectedH)
      throw new AssertionError(w + "x" + h + " got " + actualW + "x" + actualH
          + " expected " + expectedW + "x" + expectedH);
    if ((w > 0 && actualW > w) || (h > 0 && actualH > h))
      throw new AssertionError("Upscaled source");
  }

  public static void main(String[] args) {
    expect(900, 900, 28, 28);
    expect(1200, 800, 28, 19);
    expect(800, 1200, 19, 28);
    expect(28, 14, 28, 14);
    expect(7, 3, 7, 3);
    expect(1, 1, 1, 1);
    expect(Integer.MAX_VALUE, 1, 28, 1);
    expect(1, Integer.MAX_VALUE, 1, 28);
    expect(Integer.MAX_VALUE, Integer.MAX_VALUE, 28, 28);
    expect(Integer.MAX_VALUE, Integer.MAX_VALUE / 2, 28, 14);
    expect(0, -50, 1, 1);
    System.out.println("PixelCoverSizeTest: 11 cases passed");
  }
}
