package dev.kotoba.launcher;

final class FavoriteListLayout {
  final int rows, rowHeight;
  private FavoriteListLayout(int rows, int rowHeight) { this.rows = rows; this.rowHeight = rowHeight; }

  static FavoriteListLayout measure(int space, int appCount, int plainHeader, int pagedHeader,
      int gap, int minimumRow, int preferredRow) {
    int plainSpace = Math.max(0, space - plainHeader);
    int rowSpace = appCount <= capacity(plainSpace, gap, minimumRow)
        ? plainSpace : Math.max(0, space - pagedHeader);
    int rows = capacity(rowSpace, gap, minimumRow);
    int occupied = Math.max(1, Math.min(rows, appCount));
    return new FavoriteListLayout(rows,
        Math.min(preferredRow, Math.max(0, (rowSpace - gap * (occupied - 1)) / occupied)));
  }

  private static int capacity(int space, int gap, int minimumRow) {
    return Math.max(1, Math.min(4, (space + gap) / (minimumRow + gap)));
  }
}
