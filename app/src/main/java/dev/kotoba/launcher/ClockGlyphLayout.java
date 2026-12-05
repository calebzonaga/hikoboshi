package dev.kotoba.launcher;

/** Parses the displayed string once. Canvas geometry keeps the original character spacing. */
final class ClockGlyphLayout {
  static final int COLON_GLYPH = -2, BLANK_GLYPH = -1;
  static final float DIGIT_WIDTH = 22f, COLON_WIDTH = 8f, GAP = 2.4f;

  final int[] glyphs;
  final float width;

  private ClockGlyphLayout(int[] glyphs, float width) {
    this.glyphs = glyphs;
    this.width = width;
  }

  static ClockGlyphLayout read(String text) {
    if (text.isEmpty()) return null;
    int[] glyphs = new int[text.length()];
    float width = -GAP;
    for (int i = 0; i < glyphs.length; i++) {
      char symbol = text.charAt(i);
      if (symbol == ':' || symbol == '：') {
        glyphs[i] = COLON_GLYPH;
        width += COLON_WIDTH + GAP;
      } else {
        int digit = Character.digit(symbol, 10);
        if (digit < 0 && symbol != ' ') return null;
        glyphs[i] = digit;
        width += DIGIT_WIDTH + GAP;
      }
    }
    return new ClockGlyphLayout(glyphs, width);
  }
}
