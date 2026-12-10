package dev.kotoba.launcher;

public final class KanaCompositionTest {
  public static void main(String[] args) {
    KanaComposition owner = new KanaComposition();
    String text = "かな・かな・かな";
    KanaComposition.Candidate middle = owner.capture(text, 3, 5, 5);
    check(owner.owns(middle, text, 5, 5), "middle run");
    check((text.substring(0, middle.start) + "仮名" + text.substring(middle.end))
        .equals("かな・仮名・かな"), "replace exact range, not identical neighbors");
    check(!owner.owns(middle, text, 5, 3), "reversed selection");
    check(!owner.owns(middle, text, 2, 2), "caret moved");
    owner.invalidate();
    check(!owner.owns(middle, text, 5, 5), "move away and return, even with identical text");
    KanaComposition.Candidate fresh = owner.capture(text, 3, 5, 5);
    check(!owner.owns(fresh, "かな・かに・かな", 5, 5), "same-length text replacement");
    check(!new KanaComposition().owns(fresh, text, 5, 5), "recreated editor");
    check(owner.owns(fresh, text, 5, 5), "fresh matching selection");

    String emoji = "🐈かな・かな";
    KanaComposition.Candidate afterEmoji = owner.capture(emoji, 2, 4, 4);
    check(owner.owns(afterEmoji, emoji, 4, 4), "UTF-16 caret after complete surrogate");
    check(owner.capture(emoji, 1, 4, 4) == null, "reject split surrogate");
    check(owner.capture("かき\u3099", 0, 2, 2) == null, "reject boundary before combining dakuten");
    check(owner.capture("ｶｷﾞ", 0, 2, 2) == null, "reject boundary before halfwidth dakuten");
    KanaComposition.Candidate combining = owner.capture("かき\u3099", 0, 3, 3);
    check(combining != null && combining.raw.equals("かき\u3099")
        && combining.readingKey.equals("かぎ"), "preserve raw composition separately from lookup");
    check(owner.capture("あ".repeat(33), 0, 33, 33) == null, "raw input bounded");
    check(owner.capture("カナ", 0, 2, 2).raw.equals("カナ"), "literal can stay katakana");
    check(owner.capture(text, 3, 3, 5) == null, "no candidate on active selection");
    owner.invalidate();
    check(!owner.owns(afterEmoji, emoji, 4, 4), "close cancels asynchronous result");
    System.out.println("KanaCompositionTest passed");
  }

  private static void check(boolean condition, String problem) {
    if (!condition) throw new AssertionError(problem);
  }
}
