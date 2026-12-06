package dev.kotoba.launcher;

/** Computes insertion after accounting for the dragged entry being removed first. */
final class FavoriteReorder {
  private FavoriteReorder() {}

  static int insertionIndex(int size, int source, int target, boolean insertAfter) {
    if (source < 0 || source >= size || target < 0 || target >= size || source == target)
      return -1;
    int newIndex = target + (insertAfter ? 1 : 0) - (source < target ? 1 : 0);
    return newIndex == source ? -1 : newIndex;
  }

  /** Drop on an occupied tile to take its current logical position. */
  static int dropIndex(int size, int source, int target) {
    return insertionIndex(size, source, target, target > source);
  }

  static boolean crossedGripSlop(float dx, float dy, int threshold) {
    return threshold > 0 && dx * dx + dy * dy >= (float) threshold * threshold;
  }
}
