package dev.kotoba.launcher;

/** Hand-set transport glyphs. Least significant bit is the leftmost pixel. */
enum PlayerPixelIcon {
  PLAY(7, 1, 7, 31, 127, 31, 7, 1),
  PAUSE(7, 99, 99, 99, 99, 99, 99, 99),
  PREVIOUS(9, 259, 451, 499, 507, 499, 451, 259),
  NEXT(9, 385, 391, 415, 447, 415, 391, 385);

  final int width;
  private final int[] rows;

  PlayerPixelIcon(int width, int... rows) {
    this.width = width;
    this.rows = rows;
  }

  int height() { return rows.length; }
  int row(int y) { return rows[y]; }

  int cellSize(int preferred, int widthAvailable, int heightAvailable) {
    return Math.max(0, Math.min(preferred, Math.min(widthAvailable / width,
        heightAvailable / height())));
  }
}
