package dev.kotoba.launcher;

/** A bounded plain-text copy. No external references, spans, or persistent storage. */
final class SharedReaderInput {
  static final int MAX_CHARS = 16_384;

  static final Result EMPTY = new Result("", false);

  static final class Result {
    final String text;
    final boolean clipped;

    private Result(String text, boolean clipped) {
      this.text = text;
      this.clipped = clipped;
    }
  }

  private SharedReaderInput() {}

  static String copy(CharSequence raw) {
    return copyWithStatus(raw).text;
  }

  static Result copyWithStatus(CharSequence raw) {
    if (raw == null) return EMPTY;
    int length = raw.length(), end = Math.min(length, MAX_CHARS);
    if (end < length && Character.isHighSurrogate(raw.charAt(end - 1))
        && Character.isLowSurrogate(raw.charAt(end))) end--;
    StringBuilder result = new StringBuilder(end);
    boolean visible = false;
    for (int i = 0; i < end; i++) {
      char c = raw.charAt(i);
      if (Character.isHighSurrogate(c)) {
        if (i + 1 >= end || !Character.isLowSurrogate(raw.charAt(i + 1))) return EMPTY;
        result.append(c).append(raw.charAt(++i));
        visible = true;
      } else {
        if (Character.isLowSurrogate(c) || c == 0) return EMPTY;
        result.append(c);
        visible |= !Character.isWhitespace(c) && !Character.isSpaceChar(c);
      }
    }
    return visible ? new Result(result.toString(), length > MAX_CHARS) : EMPTY;
  }
}
