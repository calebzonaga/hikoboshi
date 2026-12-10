package dev.kotoba.launcher;

/** Range math for local keyboard edits against the real Android editor's UTF-16 selection. */
final class LauncherKeyEdit {
  static final class Range {
    final int start, end;
    Range(int start, int end) {
      this.start = start;
      this.end = end;
    }
  }

  private LauncherKeyEdit() {}

  static Range selection(CharSequence text, int a, int b) {
    int length = text.length();
    if (a < 0 || b < 0) return new Range(length, length);
    int start = Math.min(length, Math.min(a, b));
    int end = Math.min(length, Math.max(a, b));
    if (splitsPair(text, start)) start += start == end ? 1 : -1;
    if (splitsPair(text, end)) end++;
    return new Range(start, end);
  }

  static Range deletion(CharSequence text, int a, int b) {
    Range r = selection(text, a, b);
    if (r.start != r.end || r.start == 0) return r;
    int start = Character.offsetByCodePoints(text, r.start, -1);
    // A decomposed Japanese sound mark belongs to the preceding kana.
    int cp = Character.codePointAt(text, start);
    if (start > 0 && (cp == 0x3099 || cp == 0x309a)) {
      int previous = Character.codePointBefore(text, start);
      if (previous >= 0x3041 && previous <= 0x30fa)
        start = Character.offsetByCodePoints(text, start, -1);
    }
    return new Range(start, r.end);
  }

  /** An InputFilter may shorten or reject the replacement text. */
  static int caretAfterReplace(Range range, int originalLength, CharSequence editedText) {
    int retainedLength = originalLength - (range.end - range.start);
    int insertedLength = Math.max(0, editedText.length() - retainedLength);
    int at = Math.min(editedText.length(), range.start + insertedLength);
    return splitsPair(editedText, at) ? at + 1 : at;
  }

  private static boolean splitsPair(CharSequence text, int index) {
    return index > 0 && index < text.length()
        && Character.isHighSurrogate(text.charAt(index - 1))
        && Character.isLowSurrogate(text.charAt(index));
  }
}
