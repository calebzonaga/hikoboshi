package dev.kotoba.launcher;

/** Main-thread ownership for an async Japanese Search conversion, independent of the Editor UI. */
final class KanaComposition {
  static final class Candidate {
    final int start;
    final int end;
    final String raw;
    final String readingKey;
    private final Object revision;

    private Candidate(int start, int end, String raw, String readingKey, Object revision) {
      this.start = start;
      this.end = end;
      this.raw = raw;
      this.readingKey = readingKey;
      this.revision = revision;
    }
  }

  private Candidate current;

  static final class LocalEdit {
    private final Object revision;
    private final int length, start, caret;
    private final String raw;

    private LocalEdit(Object revision, int length, int start, int caret, String raw) {
      this.revision = revision;
      this.length = length;
      this.start = start;
      this.caret = caret;
      this.raw = raw;
    }
  }

  // This marker never retains the native field. Use a separate owner per Search editor attachment.
  private Object revision = new Object();

  /**
   * Call on any text or caret/selection change, before closing or replacing the editor, and before
   * a keyboard-owned mutation. Capture again only after the new text and caret have settled.
   */
  void invalidate() {
    current = null;
    revision = new Object();
  }

  /**
   * Capture one exact local key edit before mutating the editor. The normal Android edit still
   * happens even if the plan ends composition. External edit signals must call invalidate().
   */
  LocalEdit planLocalEdit(CharSequence text, int a, int b, LauncherKeyEdit.Range range,
      String inserted, boolean rewriteTail) {
    if (text == null || range == null || inserted == null || range.start < 0
        || range.end < range.start || range.end > text.length()) return null;
    String next = null;
    int start = range.start;
    boolean contiguous = owns(current, text, a, b) && range.end == b;
    if (contiguous && rewriteTail) {
      LauncherKeyEdit.Range tail = LauncherKeyEdit.deletion(text, a, b);
      if (range.start == tail.start && range.start >= current.start && range.start < range.end) {
        start = current.start;
        next = current.raw.substring(0, range.start - start) + inserted;
      }
    } else if (!rewriteTail) {
      LauncherKeyEdit.Range selection = LauncherKeyEdit.selection(text, a, b);
      if (range.start == selection.start && range.end == selection.end) {
        boolean append = contiguous && range.start == range.end;
        start = append ? current.start : range.start;
        // A long vowel mark can only extend an existing kana run.
        if (!inserted.isEmpty()) next = append ? current.raw + inserted : inserted;
      }
    }
    if (next != null && KanaConversion.compositionKey(next).isEmpty()) next = null;
    return new LocalEdit(revision, text.length() - (range.end - range.start) + inserted.length(),
        start, range.start + inserted.length(), next);
  }

  /**
   * Finish after filters/watchers/caret settle. Only use this after the editor confirms one
   * matching local replace; if a nested external mutation was seen, call invalidate() instead.
   * A null/invalid result never changes text and never starts a dictionary query.
   */
  Candidate finishLocalEdit(LocalEdit edit, CharSequence text, int selectionStart, int selectionEnd) {
    if (edit == null || edit.revision != revision) return null;
    invalidate();
    if (edit.raw == null || text == null || text.length() != edit.length
        || selectionStart != edit.caret || selectionEnd != edit.caret) return null;
    if (!safeBoundary(text, edit.start) || !safeBoundary(text, edit.caret)
        || edit.caret - edit.start != edit.raw.length()) return null;
    for (int i = 0; i < edit.raw.length(); i++) {
      if (text.charAt(edit.start + i) != edit.raw.charAt(i)) return null;
    }
    current = new Candidate(edit.start, edit.caret, edit.raw, KanaConversion.readingKey(edit.raw), revision);
    return current.readingKey.isEmpty() ? null : current;
  }

  String tailModifier(CharSequence text, int a, int b) {
    if (!owns(current, text, a, b)) return "";
    String tail = current.raw.substring(current.raw.length() - 1);
    String modified = KanaFlick.cycleModifier(tail);
    return modified.equals(tail) ? "" : modified;
  }

  Candidate capture(CharSequence text, int start, int selectionStart, int selectionEnd) {
    int end = selectionEnd;
    if (text == null || selectionStart != end || start < 0 || start >= end || end > text.length()
        || end - start > KanaConversion.MAX_RAW_UTF16
        || !safeBoundary(text, start) || !safeBoundary(text, end)) return null;
    String raw = text.subSequence(start, end).toString();
    String reading = KanaConversion.readingKey(raw);
    if (reading.isEmpty()) return null;
    return new Candidate(start, end, raw, reading, revision);
  }

  /** Recheck both on publishing asynchronously computed choices and immediately before replacing. */
  boolean owns(Candidate choice, CharSequence text, int selectionStart, int selectionEnd) {
    if (choice == null || choice.revision != revision || text == null
        || selectionStart != choice.end || selectionEnd != choice.end || choice.end > text.length()
        || !safeBoundary(text, choice.start) || !safeBoundary(text, choice.end)) return false;
    for (int i = 0; i < choice.raw.length(); i++) {
      if (text.charAt(choice.start + i) != choice.raw.charAt(i)) return false;
    }
    return true;
  }

  private static boolean safeBoundary(CharSequence text, int index) {
    if (index == text.length()) return true;
    char c = text.charAt(index);
    if (index > 0 && Character.isHighSurrogate(text.charAt(index - 1))
        && Character.isLowSurrogate(c)) return false;
    int type = Character.getType(Character.codePointAt(text, index));
    return type != Character.NON_SPACING_MARK && type != Character.COMBINING_SPACING_MARK
        && type != Character.ENCLOSING_MARK && c != '\uFF9E' && c != '\uFF9F';
  }
}
