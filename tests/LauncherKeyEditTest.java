package dev.kotoba.launcher;

public final class LauncherKeyEditTest {
  public static void main(String[] args) {
    String text = "猫🐈犬";
    range(LauncherKeyEdit.selection(text, 2, 2), 3, 3);
    range(LauncherKeyEdit.selection(text, 2, 1), 1, 3);
    range(LauncherKeyEdit.selection(text, 0, 2), 0, 3);
    range(LauncherKeyEdit.selection(text, 2, 4), 1, 4);
    range(LauncherKeyEdit.selection(text, -1, -1), 4, 4);
    range(LauncherKeyEdit.deletion(text, 3, 3), 1, 3);
    range(LauncherKeyEdit.deletion(text, 0, 0), 0, 0);
    range(LauncherKeyEdit.deletion(text, 20, 20), 3, 4);
    range(LauncherKeyEdit.deletion("猫か\u3099", 3, 3), 1, 3);
    range(LauncherKeyEdit.deletion("A\u3099", 2, 2), 1, 2);
    caret(new LauncherKeyEdit.Range(1, 3), 4, "猫鳥犬", 2);
    caret(new LauncherKeyEdit.Range(1, 3), 4, "猫犬", 1); // Rejected insertion/replaced selection.
    caret(new LauncherKeyEdit.Range(3, 3), 4, "猫🐈犬", 3); // No change.
    caret(new LauncherKeyEdit.Range(1, 3), 4, "", 0); // Reentrant watcher cleared text.
    System.out.println("Local keyboard selection and Unicode deletion passed");
  }

  private static void caret(LauncherKeyEdit.Range range, int before, String after, int expected) {
    int actual = LauncherKeyEdit.caretAfterReplace(range, before, after);
    if (actual != expected) throw new AssertionError(actual + " != " + expected);
  }

  private static void range(LauncherKeyEdit.Range r, int start, int end) {
    if (r.start != start || r.end != end)
      throw new AssertionError(r.start + "," + r.end + " != " + start + "," + end);
  }
}
