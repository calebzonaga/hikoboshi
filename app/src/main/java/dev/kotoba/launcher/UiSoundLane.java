package dev.kotoba.launcher;

import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Runs Android audio creation, playback and release in one FIFO off the UI thread. */
final class UiSoundLane {
  interface Engine {
    boolean play(String name, float volume);
    void close();
  }

  private final Executor worker;
  private final Supplier<Engine> factory;
  private final Consumer<Throwable> failure;
  private volatile long generation;
  private boolean requested;  // UI thread only.
  private Engine engine;      // FIFO worker only.
  private boolean attempted;  // FIFO worker only.

  UiSoundLane(Executor worker, Supplier<Engine> factory, Consumer<Throwable> failure) {
    this.worker = worker;
    this.factory = factory;
    this.failure = failure;
  }

  boolean requested() {
    return requested;
  }

  void play(String name, float volume, Runnable unavailable) {
    long issued = generation;
    requested = true;
    worker.execute(() -> {
      if (issued != generation) return;
      boolean played = false;
      try {
        if (!attempted) {
          attempted = true;
          engine = factory.get();
        }
        // Audio initialization can finish after the user disables sound or leaves.
        if (issued == generation && engine != null) played = engine.play(name, volume);
      } catch (RuntimeException | LinkageError e) {
        failure.accept(e);
      }
      if (!played && unavailable != null && issued == generation) unavailable.run();
    });
  }

  void release() {
    if (!requested) return;
    requested = false;
    ++generation;
    worker.execute(() -> {
      Engine retired = engine;
      engine = null;
      attempted = false;
      if (retired != null) try {
        retired.close();
      } catch (RuntimeException | LinkageError e) {
        failure.accept(e);
      }
    });
  }
}
