package dev.kotoba.launcher;

public class KanaPreviewPositionTest {
  public static void main(String[] args) {
    check(60, KanaPreviewPosition.left(6, 52, 350, 46, 8, 4));
    check(244, KanaPreviewPosition.left(298, 344, 350, 46, 8, 4));
    check(4, KanaPreviewPosition.top(10, 440, 44, 8, 4));
    check(392, KanaPreviewPosition.top(439, 440, 44, 8, 4));
    check(90, KanaPreviewPosition.top(120, 440, 44, 8, 4));
    check(0, KanaPreviewPosition.top(30, 44, 44, 8, 4));
    check(12, KanaPreviewPosition.left(5, 43, 62, 46, 8, 4));
    System.out.println("KanaPreviewPositionTest: passed");
  }

  private static void check(int expected, int actual) {
    if (actual != expected) throw new AssertionError("Expected " + expected + ", got " + actual);
  }
}
