package dev.kotoba.launcher;

final class BackupJsonDepthTest {
  public static void main(String[] args) {
    String deep = "[".repeat(10_000) + "0" + "]".repeat(10_000);
    check(!BackupJsonDepth.bounded("{\"preferences\":{\"unknown\":" + deep + "}}"),
        "deep outer values must be rejected before Android's recursive parser");
    check(!BackupJsonDepth.bounded(deep), "saved word strings must be checked on their own");
    check(BackupJsonDepth.bounded("\"[" + "{".repeat(100) + "]\""),
        "delimiters in quoted notes are not nesting");
    check(BackupJsonDepth.bounded("{\"note\":\"an escaped \\\" and " + "[".repeat(500) + "\"}"),
        "escaped quotes cannot expose note brackets");
    check(BackupJsonDepth.bounded("{'note':'" + "{".repeat(80) + "'}"),
        "legacy single-quoted notes remain readable");
    check(BackupJsonDepth.bounded("{ /* [" + "{".repeat(100) + " */\"note\":1}"),
        "Android JSON comments do not increase depth");
    check(!BackupJsonDepth.bounded("{[}]") && !BackupJsonDepth.bounded("{\"x\":1"),
        "mismatched and unfinished structures never reach parsing");
    check(!BackupJsonDepth.bounded("{broken'key:" + deep + ", term: 'value'}"),
        "an embedded quote in a bare key cannot conceal nesting");
    check(BackupJsonDepth.bounded("[[\"j:1\",\"雪\",\"ゆき\",\"snow\",\"雪です。\"]]"),
        "valid saved-word rows pass");
    System.out.println("BackupJsonDepthTest passed");
  }

  private static void check(boolean condition, String label) {
    if (!condition) throw new AssertionError(label);
  }
}
