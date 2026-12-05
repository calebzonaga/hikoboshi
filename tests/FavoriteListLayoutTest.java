package dev.kotoba.launcher;
final class FavoriteListLayoutTest {
  private static FavoriteListLayout fit(int h, int apps) {
    return FavoriteListLayout.measure(h, apps, 31, 35, 3, 36, 45);
  }
  public static void main(String[] args) {
    if (fit(195, 8).rows != 4 || fit(188, 8).rows != 4 || fit(187, 8).rows != 3
        || fit(185, 4).rows != 4 || fit(420, 12).rows != 4 || fit(420, 12).rowHeight != 45)
      throw new AssertionError("Invalid list capacity");
    for (int h = 35; h < 420; h++) for (int a = 1; a <= 30; a++) {
      FavoriteListLayout layout = fit(h, a);
      int n = Math.min(layout.rows, a);
      if (layout.rowHeight > 0 && (a > layout.rows ? 35 : 31) + n * layout.rowHeight + (n - 1) * 3 > h)
        throw new AssertionError("List clipped");
    }
    System.out.println("Home list four-app capacity and short-window fit passed");
  }
}
