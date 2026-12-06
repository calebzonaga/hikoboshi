package dev.kotoba.launcher;

import java.util.function.BiConsumer;

/** Keeps visual changes local to the two kana marks whose state actually changes. */
final class AppRailSelection<T> {
  private final BiConsumer<T, Boolean> paint;
  private T current;

  AppRailSelection(BiConsumer<T, Boolean> paint) {
    this.paint = paint;
  }

  void select(T next) {
    if (current == next) return;
    T previous = current;
    current = next;
    if (previous != null) paint.accept(previous, false);
    if (next != null) paint.accept(next, true);
  }

  void clearDetached() {
    current = null;
  }
}
