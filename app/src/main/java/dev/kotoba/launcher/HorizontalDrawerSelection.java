package dev.kotoba.launcher;

/** Cursor over the indexed catalog without duplicating its sort order or app objects. */
final class HorizontalDrawerSelection {
  private HorizontalDrawerSelection() {}

  static int step(int current, int direction, int count) {
    return count == 0 ? -1 : Math.max(0, Math.min(count - 1, current + Integer.signum(direction)));
  }

  static int section(DrawerCatalogProjection projection, int offset) {
    for (int i = 0; i < AppDrawerIndex.SECTION_ORDER.size(); i++)
      if (offset >= projection.start(i) && offset < projection.end(i)) return i;
    return -1;
  }

  static int neighbor(DrawerCatalogProjection projection, int offset, int direction) {
    int section = section(projection, offset);
    if (section < 0) return -1;
    int neighbor = offset + Integer.signum(direction);
    return neighbor >= projection.start(section) && neighbor < projection.end(section) ? neighbor : -1;
  }

  static boolean horizontalDrag(float dx, float dy, int threshold) {
    return Math.abs(dx) >= threshold && Math.abs(dx) > Math.abs(dy) * 1.4f;
  }
}
