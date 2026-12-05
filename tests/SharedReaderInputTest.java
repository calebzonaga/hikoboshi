package dev.kotoba.launcher;

final class SharedReaderInputTest {
  public static void main(String[] args) {
    check(SharedReaderInput.copy(null).isEmpty());
    check(SharedReaderInput.copy(" \t\r\n　").isEmpty());
    check(SharedReaderInput.copy("朝です。\n次の駅へ。").equals("朝です。\n次の駅へ。"));
    check(SharedReaderInput.copy("無\u0000効").isEmpty());
    check(SharedReaderInput.copy("行\udc00").isEmpty());
    check(SharedReaderInput.copy("行\ud800").isEmpty());
    check(SharedReaderInput.copy("あ".repeat(16_383) + "𠮷尾").length() == 16_383);
    String bounded = SharedReaderInput.copy("あ".repeat(16_382) + "𠮷尾");
    check(bounded.length() == 16_384 && bounded.endsWith("𠮷"));
    String original = "茶";
    check(SharedReaderInput.copy(original).equals(original)
        && SharedReaderInput.copy(original) != SharedReaderInput.copy(original));
    System.out.println("SharedReaderInputTest: bounded clean text and code point boundaries passed");
  }

  private static void check(boolean condition) {
    if (!condition) throw new AssertionError("Shared Reader input invariant failed");
  }
}
