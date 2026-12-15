package dev.kotoba.launcher;

/** One explicit Scan action owns one permission result. All calls are on the UI thread. */
final class BetaScanConsent {
  private Object owner;
  private boolean waiting, approved;

  boolean begin(Object screen, boolean alreadyAllowed) {
    // Do not let an outstanding platform dialog adopt a newer panel as its owner.
    if (screen == null || waiting || owner != null) return false;
    owner = screen;
    waiting = !alreadyAllowed;
    approved = alreadyAllowed;
    return true;
  }

  /** Returns true only when the matching live owner was denied, for an inline hint. */
  boolean permissionResult(Object live, boolean allowed) {
    if (!waiting) return false;
    waiting = false;
    if (owner == null || owner != live) { invalidate(); return false; }
    if (!allowed) { invalidate(); return true; }
    approved = true;
    return false;
  }

  boolean pending() { return owner != null; }

  boolean consume(Object live, boolean foreground, boolean stillAllowed) {
    if (owner == null) return false;
    if (live != owner) { invalidate(); return false; }
    if (!approved || !foreground) return false;
    invalidate();
    return stillAllowed;
  }

  void invalidate() {
    owner = null;
    approved = false;
    // A platform request cannot be cancelled locally; drain its result before allowing a new one.
  }

  void requestFailed() {
    waiting = false;
    invalidate();
  }
}
