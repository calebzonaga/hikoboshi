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
    int limit = SharedReaderInput.MAX_CHARS;
    String full = "猫".repeat(limit);
    var exact = SharedReaderInput.copyWithStatus(full);
    check(!exact.clipped && exact.text.equals(full));
    var clipped = SharedReaderInput.copyWithStatus(full + "犬");
    check(clipped.clipped && clipped.text.equals(full));
    String prefix = "猫".repeat(limit - 1);
    var splitPair = SharedReaderInput.copyWithStatus(prefix + "🐈");
    check(splitPair.clipped && splitPair.text.equals(prefix));
    check(SharedReaderInput.copyWithStatus(null) == SharedReaderInput.EMPTY);
    check(SharedReaderInput.copyWithStatus("　".repeat(limit) + "猫") == SharedReaderInput.EMPTY);
    check(SharedReaderInput.copyWithStatus("無\u0000効") == SharedReaderInput.EMPTY);
    check(!SharedReaderInput.EMPTY.clipped && SharedReaderInput.EMPTY.text.isEmpty());
    String original = "茶";
    check(SharedReaderInput.copy(original).equals(original)
        && SharedReaderInput.copy(original) != SharedReaderInput.copy(original));
    System.out.println("SharedReaderInputTest: bounded clean text and code point boundaries passed");
  }

  private static void check(boolean condition) {
    if (!condition) throw new AssertionError("Shared Reader input invariant failed");
  }
}
