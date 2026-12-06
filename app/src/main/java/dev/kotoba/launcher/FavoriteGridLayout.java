package dev.kotoba.launcher;

/** Actual measured Home space mapped to the old Mixed-style tile grid; no empty rows. */
final class FavoriteGridLayout {
  static final String LIST = "list", GRID = "grid";

  static String arrangement(String stored) {
    return LIST.equals(stored) ? LIST : GRID; // Legacy "mixed" and "grid" both select this grid.
  }

  static final int MAX_CELLS = 8;

  static boolean canAdd(String layout, int savedPins) {
    return LIST.equals(arrangement(layout)) || savedPins < MAX_CELLS;
  }

  final int columns, rows, slots, pages, tileGap;
  private final int width, height;
  private final int minRow;

  private FavoriteGridLayout(int columns, int rows, int pages, int width, int height,
      int tileGap, int minRow) {
    this.columns = columns;
    this.rows = rows;
    slots = Math.min(MAX_CELLS, columns * rows);
    this.pages = pages;
    this.width = width;
    this.height = height;
    this.tileGap = tileGap;
    this.minRow = minRow;
  }

  static FavoriteGridLayout measure(int width, int height, int count, int plainHeader, int pagedHeader,
      int gap, int columnTarget, int minRow) {
    count = Math.min(MAX_CELLS, count);
    int columns = Math.max(1, Math.min(4, (width + gap) / (columnTarget + gap)));
    int plain = Math.max(0, height - plainHeader);
    int plainRows = rowCapacity(plain, minRow, gap);
    boolean paged = count > columns * plainRows;
    int tray = paged ? Math.max(0, height - pagedHeader) : plain;
    int rows = rowCapacity(tray, minRow, gap);
    int capacity = Math.min(MAX_CELLS, columns * rows);
    int pages = Math.max(1, (count + capacity - 1) / capacity);
    return new FavoriteGridLayout(columns, rows, pages, width, tray, gap, minRow);
  }

  private static int rowCapacity(int height, int minRow, int gap) {
    return Math.max(1, Math.min(3, (height + gap) / (minRow + gap)));
  }

  static final class Footprint {
    final int rows, columns, tileWidth, tileHeight, verticalInset;

    Footprint(int rows, int columns, int tileWidth, int tileHeight, int verticalInset) {
      this.rows = rows;
      this.columns = columns;
      this.tileWidth = tileWidth;
      this.tileHeight = tileHeight;
      this.verticalInset = verticalInset;
    }

    int width(int gap) { return columns * tileWidth + (columns - 1) * gap; }
    int height(int gap) { return rows * tileHeight + (rows - 1) * gap + verticalInset * 2; }
  }

  Footprint pack(int countOnPage, int maxTileWidth, int maxTileHeight, int desiredInset) {
    int cells = Math.max(1, Math.min(slots, countOnPage));
    int occupiedRows = (cells + columns - 1) / columns;
    int occupiedColumns = Math.min(columns, cells);
    int columnSpace = Math.max(0, width - (occupiedColumns - 1) * tileGap);
    int rowSpace = Math.max(0, height - (occupiedRows - 1) * tileGap);
    int inset = Math.min(desiredInset, Math.max(0, rowSpace - minRow * occupiedRows) / 2);
    int cellW = Math.min(maxTileWidth, columnSpace / occupiedColumns);
    int cellH = Math.min(maxTileHeight, (rowSpace - 2 * inset) / occupiedRows);
    return new Footprint(occupiedRows, occupiedColumns, cellW, cellH, inset);
  }
}
