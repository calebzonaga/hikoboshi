package dev.kotoba.launcher;

public final class FavoriteGridLayoutTest {
  public static void main(String[] args) {
    check(FavoriteGridLayout.arrangement("mixed").equals("grid"), "Legacy Mixed stays on the new Grid");
    check(FavoriteGridLayout.arrangement("grid").equals("grid"), "Legacy dense Grid uses the new Grid");
    check(FavoriteGridLayout.arrangement("list").equals("list"), "List stays List");
    check(FavoriteGridLayout.arrangement(null).equals("grid"), "Unselected layout defaults to Grid");

    FavoriteGridLayout landscape = layout(312, 183, 3);
    FavoriteGridLayout.Footprint sparse = landscape.pack(3, 112, 90, 5);
    check(sparse.rows == 1 && sparse.columns == 3, "three landscape favorites have no fourth well or extra row");
    check(sparse.tileHeight == 90 && sparse.height(5) == 100, "sparse row grows naturally without a blank recess");
    check(sparse.tileWidth >= 95 && sparse.tileWidth <= 112, "sparse row balances width without stretching");
    FavoriteGridLayout.Footprint one = landscape.pack(1, 112, 90, 5);
    check(one.width(5) == 112 && one.height(5) == 100, "single favorite remains a tile, not a full-width card");

    FavoriteGridLayout paged = layout(312, 146, 13);
    int capacity = paged.slots;
    check(paged.pages * capacity >= 8 && (paged.pages - 1) * capacity < 8, "all eight cells reachable");
    check(FavoriteGridLayout.canAdd("grid", 7) && !FavoriteGridLayout.canAdd("grid", 8)
        && !FavoriteGridLayout.canAdd("mixed", 10) && FavoriteGridLayout.canAdd("list", 10), "Grid-only pin cap");
    check(paged.pack(capacity, 112, 90, 5).height(5) <= 146 - 34, "paged heading fits with complete rows");
    int finalCount = 8 - (paged.pages - 1) * capacity;
    FavoriteGridLayout.Footprint finalPage = paged.pack(finalCount, 112, 90, 5);
    check(finalPage.rows == (finalCount + paged.columns - 1) / paged.columns,
        "last page contains only real occupied rows");

    for (int width = 80; width <= 500; width += 23)
      for (int height = 36; height <= 330; height += 11)
        for (int count = 1; count <= 45; count++) {
          FavoriteGridLayout fit = layout(width, height, count);
          int slots = fit.slots;
          check(slots <= 8, "at most eight cells");
          int visible = Math.min(count, slots);
          FavoriteGridLayout.Footprint page = fit.pack(visible, 112, 90, 5);
          int cap = height - (fit.pages > 1 ? 34 : 24);
          check(page.width(5) <= width && page.height(5) <= cap, "safe bounds after measured header");
          check(page.rows * fit.columns >= visible && page.rows <= 3, "all occupied rows visible");
        }
    System.out.println("Favorites Grid fits measured safe space, centers sparse footprints, and retains legacy layout choices.");
  }

  private static FavoriteGridLayout layout(int width, int height, int count) {
    return FavoriteGridLayout.measure(width, height, count, 24, 34, 5, 76, 54);
  }

  private static void check(boolean ok, String message) {
    if (!ok) throw new AssertionError(message);
  }
}
