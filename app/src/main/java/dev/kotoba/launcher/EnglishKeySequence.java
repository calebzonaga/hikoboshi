package dev.kotoba.launcher;

/** Immutable T9 draft. The caller owns lifecycle and replaces current state on each edit. */
final class EnglishKeySequence {
  static final EnglishKeySequence EMPTY = new EnglishKeySequence(null, null, "", 0, 0, "");

  private final Object editor, editorRevision;
  private final String text, digits;
  final int selectionStart, selectionEnd;

  private EnglishKeySequence(Object editor, Object revision, String text, int start, int end,
      String digits) {
    this.editor = editor;
    editorRevision = revision;
    this.text = text;
    selectionStart = start;
    selectionEnd = end;
    this.digits = digits;
  }

  static EnglishKeySequence capture(Object editor, Object revision, CharSequence text,
      int start, int end) {
    if (editor == null || revision == null || text == null) return EMPTY;
    String snapshot = text.toString();
    if (!boundary(snapshot, start) || !boundary(snapshot, end)) return EMPTY;
    return new EnglishKeySequence(editor, revision, snapshot, start, end, "");
  }

  String digits() { return digits; }

  boolean matches(Object liveEditor, Object liveRevision, CharSequence liveText,
      int start, int end) {
    return editor != null && editor == liveEditor && editorRevision == liveRevision
        && liveText != null && start == selectionStart && end == selectionEnd
        && text.contentEquals(liveText);
  }

  EnglishKeySequence append(char digit) {
    if (editor == null || digit < '2' || digit > '9'
        || digits.length() >= EnglishT9.MAX_WORD_LENGTH) return this;
    return copy(digits + digit);
  }

  EnglishKeySequence backspace() {
    return digits.isEmpty() ? this : copy(digits.substring(0, digits.length() - 1));
  }

  /** The caller must invoke this on the current state, not on a state held by an old chip. */
  boolean canCommit(EnglishKeySequence offered, Object liveEditor, Object liveRevision,
      CharSequence liveText, int start, int end) {
    return offered == this && !digits.isEmpty()
        && matches(liveEditor, liveRevision, liveText, start, end);
  }

  private EnglishKeySequence copy(String updated) {
    return new EnglishKeySequence(editor, editorRevision, text, selectionStart, selectionEnd, updated);
  }

  private static boolean boundary(String text, int index) {
    return index >= 0 && index <= text.length() && (index == 0 || index == text.length()
        || !Character.isHighSurrogate(text.charAt(index - 1))
        || !Character.isLowSurrogate(text.charAt(index)));
  }
}
