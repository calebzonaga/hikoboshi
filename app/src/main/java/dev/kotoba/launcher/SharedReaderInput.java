package dev.kotoba.launcher;

/** A bounded plain-text copy. No external references, spans, or persistent storage. */
final class SharedReaderInput {
  static final int MAX_CHARS = 16_384;

  private SharedReaderInput() {}

  static String copy(CharSequence raw) {
    if (raw == null) return "";
    int length = raw.length(), end = Math.min(length, MAX_CHARS);
    if (end < length && Character.isHighSurrogate(raw.charAt(end - 1))
        && Character.isLowSurrogate(raw.charAt(end))) end--;
    StringBuilder result = new StringBuilder(end);
    boolean visible = false;
    for (int i = 0; i < end; i++) {
      char c = raw.charAt(i);
      if (Character.isHighSurrogate(c)) {
        if (i + 1 >= end || !Character.isLowSurrogate(raw.charAt(i + 1))) return "";
        result.append(c).append(raw.charAt(++i));
        visible = true;
      } else {
        if (Character.isLowSurrogate(c) || c == 0) return "";
        result.append(c);
        visible |= !Character.isWhitespace(c) && !Character.isSpaceChar(c);
      }
    }
    return visible ? result.toString() : "";
  }
}
