package dev.kotoba.launcher;

public final class EnglishKeySequenceTest {
  public static void main(String[] args) {
    Object editor = new Object(), revision = new Object();
    StringBuilder live = new StringBuilder("ab cat");
    EnglishKeySequence origin = EnglishKeySequence.capture(editor, revision, live, 6, 3);
    EnglishKeySequence one = origin.append('2'), two = one.append('2');
    check(origin.digits().isEmpty() && one.digits().equals("2") && two.digits().equals("22"));
    check(live.toString().equals("ab cat") && two.selectionStart == 6 && two.selectionEnd == 3);
    check(two.canCommit(two, editor, revision, live, 6, 3));
    check(!two.canCommit(one, editor, revision, live, 6, 3));
    check(!two.canCommit(two, new Object(), revision, live, 6, 3));
    check(!two.canCommit(two, editor, new Object(), live, 6, 3));
    check(!two.canCommit(two, editor, revision, live, 3, 6));
    live.setCharAt(3, 'b');
    check(!two.canCommit(two, editor, revision, live, 6, 3));
    live.setCharAt(3, 'c');
    check(!EnglishKeySequence.EMPTY.canCommit(two, editor, revision, live, 6, 3));
    check(two.append('1') == two && two.append('a') == two);
    EnglishKeySequence twoAgain = two.backspace().append('2');
    check(twoAgain.digits().equals(two.digits()) && !twoAgain.canCommit(two, editor, revision, live, 6, 3));
    EnglishKeySequence limit = origin;
    for (int i = 0; i < 30; i++) limit = limit.append('9');
    check(limit.digits().length() == EnglishT9.MAX_WORD_LENGTH && limit.append('9') == limit);
    check(EnglishKeySequence.capture(editor, revision, "🐈", 1, 1) == EnglishKeySequence.EMPTY);
    check(EnglishKeySequence.capture(editor, revision, live, -1, 0) == EnglishKeySequence.EMPTY);
    System.out.println("EnglishKeySequence ownership passed");
  }

  private static void check(boolean condition) {
    if (!condition) throw new AssertionError("EnglishKeySequence invariant failed");
  }
}
