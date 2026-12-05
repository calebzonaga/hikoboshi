package dev.kotoba.launcher;

/** Prevent recursive JSON parsing from exhausting the stack before backup validation. */
final class BackupJsonDepth {
  private static final int MAX_NESTING = 32;

  private BackupJsonDepth() {}

  static boolean bounded(String json) {
    char[] stack = new char[MAX_NESTING];
    int depth = 0;
    char quote = 0;
    boolean canStartQuote = true;
    for (int i = 0; i < json.length(); i++) {
      char c = json.charAt(i);
      if (quote != 0) {
        if (c == '\\') i++;
        else if (c == quote) {
          quote = 0;
          canStartQuote = false;
        }
      } else if (c == '"' || c == '\'') {
        // Android's JSONTokener also permits legacy single-quoted strings.
        // Reject a quote embedded in an unquoted literal. Otherwise Android's permissive
        // tokenizer could see raw nested arrays where this scanner sees a quoted string.
        if (!canStartQuote) return false;
        quote = c;
      } else if (c == '#' || (c == '/' && i + 1 < json.length() && json.charAt(i + 1) == '/')) {
        while (i + 1 < json.length() && json.charAt(i + 1) != '\n' && json.charAt(i + 1) != '\r') i++;
      } else if (c == '/' && i + 1 < json.length() && json.charAt(i + 1) == '*') {
        int closing = json.indexOf("*/", i + 2);
        if (closing < 0) return false;
        i = closing + 1;
      } else if (c == '{' || c == '[') {
        if (depth == MAX_NESTING) return false;
        stack[depth++] = c == '{' ? '}' : ']';
        canStartQuote = true;
      } else if (c == '}' || c == ']') {
        if (depth == 0 || stack[--depth] != c) return false;
        canStartQuote = false;
      } else if (!Character.isWhitespace(c)) {
        canStartQuote = c == ':' || c == '=' || (c == '>' && i > 0 && json.charAt(i - 1) == '=')
            || c == ',' || c == ';';
      }
    }
    return depth == 0 && quote == 0;
  }
}
