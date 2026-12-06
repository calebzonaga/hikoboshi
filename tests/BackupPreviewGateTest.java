package dev.kotoba.launcher;

final class BackupPreviewGateTest {
  public static void main(String[] args) {
    BackupPreviewGate gate = new BackupPreviewGate();
    long first = gate.generation();
    Runnable stale = () -> { throw new AssertionError("Stale preview presented"); };
    Runnable valid = () -> {};
    gate.complete(first, valid);
    check(gate.take(false) == null, "Wait while backgrounded, picker focused, or another dialog is open");
    check(gate.take(true) == valid && gate.take(true) == null, "Show exactly once after return");

    gate.invalidate();
    long second = gate.generation();
    gate.complete(second, stale);
    gate.invalidate(); // Left the Data route even if it will be reopened immediately.
    gate.complete(second, stale);
    check(gate.take(true) == null && !gate.current(second), "Leave or reentry cannot resurrect old preview");

    long newer = gate.generation();
    gate.complete(newer, valid);
    gate.complete(first, stale);
    check(gate.take(true) == valid, "Stale result cannot replace newer valid preview");

    // Back/scrim dismissal while an optional backup is still saving ends the preview,
    // not the user's approved disk write. A same-route redraw alone does not invalidate.
    long saving = gate.generation();
    check(gate.current(saving), "Same-route redraw may still revalidate the preview");
    gate.invalidate();
    gate.complete(saving, stale);
    check(gate.take(true) == null, "Optional backup cannot reopen a user-dismissed preview");
    System.out.println("Backup previews defer, invalidate, and deliver once.");
  }

  private static void check(boolean ok, String message) {
    if (!ok) throw new AssertionError(message);
  }
}
