package dev.kotoba.launcher;

import java.util.function.Consumer;

/** Main-thread generations checked by the serial catalog worker. */
final class CatalogScanGate {
  private volatile int latestGeneration;

  int advance() { return ++latestGeneration; }

  boolean isCurrent(int generation) { return generation == latestGeneration; }

  boolean canContinue(int generation) {
    return isCurrent(generation) && !Thread.currentThread().isInterrupted();
  }

  /** Cancels between entries; false also prevents sorting and publishing a partial scan. */
  <T> boolean visit(int generation, Iterable<T> entries, Consumer<T> visitor) {
    for (T entry : entries) {
      if (!canContinue(generation)) return false;
      visitor.accept(entry);
    }
    return canContinue(generation);
  }
}
