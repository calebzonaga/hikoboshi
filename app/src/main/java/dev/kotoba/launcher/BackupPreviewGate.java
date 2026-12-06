package dev.kotoba.launcher;

/** Main-thread generation fence for asynchronous backup picker results. */
final class BackupPreviewGate {
  private long generation;
  private Runnable ready;

  long generation() { return generation; }

  void invalidate() {
    generation++;
    ready = null;
  }

  boolean current(long expected) { return expected == generation; }

  void complete(long expected, Runnable present) {
    if (current(expected)) ready = present;
  }

  Runnable take(boolean surfaceReady) {
    if (!surfaceReady) return null;
    Runnable result = ready;
    ready = null;
    return result;
  }
}
