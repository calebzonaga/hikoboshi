package dev.kotoba.launcher;

import java.util.Objects;
import java.util.function.Supplier;

/** Default-network availability hint owned by one registered callback, on its handler thread. */
final class DefaultNetworkState<N> {
  private boolean known;
  private N network;

  boolean canAttempt(Supplier<N> activeNetwork) {
    // An available default can still be blocked for this app. Only a confirmed
    // loss lets us skip the original permission-aware system query.
    return (!known || network != null) && activeNetwork.get() != null;
  }

  void available(N next) {
    network = Objects.requireNonNull(next);
    known = true;
  }

  void lost(N previous) {
    if (network != null && network.equals(previous)) network = null;
  }

  void reset() {
    known = false;
    network = null;
  }
}
