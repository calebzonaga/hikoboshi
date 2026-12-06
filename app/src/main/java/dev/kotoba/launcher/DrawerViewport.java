package dev.kotoba.launcher;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/** Old positions are used only for rows intersecting the viewport before the catalog changes. */
final class DrawerViewport<T> {
  private final int scrollY, visibleBottom;
  final String railSelection;
  private final List<T> visible = new ArrayList<>();
  private final List<Integer> offsets = new ArrayList<>();

  DrawerViewport(int scrollY, int height, String railSelection) {
    this.scrollY = scrollY;
    this.visibleBottom = scrollY + height;
    this.railSelection = railSelection;
  }

  void addUnchangedRow(T row, int top, int bottom) {
    if (top >= visibleBottom || bottom <= scrollY) return;
    visible.add(row);
    offsets.add(top - scrollY);
  }

  int restoredScrollY(ToIntFunction<T> updatedTop) {
    return restoredScrollY(updatedTop, scrollY);
  }

  int restoredScrollY(ToIntFunction<T> updatedTop, int fallback) {
    for (int i = 0; i < visible.size(); i++) {
      int top = updatedTop.applyAsInt(visible.get(i));
      if (top >= 0) return Math.max(0, top - offsets.get(i));
    }
    return fallback;
  }
}
