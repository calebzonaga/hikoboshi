package dev.kotoba.launcher;

import java.util.function.BooleanSupplier;

/** Coalesces network events without letting them poll services while the screen is off. */
final class ConnectionIndicatorRefresh implements Runnable {
  static final long MAX_DELAY_MS = 100L;

  interface Queue {
    boolean postDelayed(Runnable action, long millis);
    void remove(Runnable action);
  }

  private final BooleanSupplier visible;
  private final Runnable refresh;
  private final Queue queue;
  private boolean pending;

  ConnectionIndicatorRefresh(BooleanSupplier visible, Runnable refresh, Queue queue) {
    this.visible = visible;
    this.refresh = refresh;
    this.queue = queue;
  }

  // All methods run on the UI thread. The first event fixes the deadline, even
  // if capability changes keep arriving.
  void schedule() {
    if (!pending && visible.getAsBoolean()) pending = queue.postDelayed(this, MAX_DELAY_MS);
  }

  void refreshNow() {
    cancel();
    if (visible.getAsBoolean()) refresh.run();
  }

  void cancel() {
    if (!pending) return;
    pending = false;
    queue.remove(this);
  }

  @Override public void run() {
    if (!pending) return;
    pending = false;
    if (visible.getAsBoolean()) refresh.run();
  }
}
