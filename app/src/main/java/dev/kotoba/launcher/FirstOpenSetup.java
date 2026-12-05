package dev.kotoba.launcher;

/** Install-local onboarding; never imported from a user's settings backup. */
final class FirstOpenSetup {
  static final int UNDECIDED = 0;
  static final int PENDING = 1;
  static final int COMPLETE = 2;

  private FirstOpenSetup() {}

  static int resolve(int state, long installedAt, long updatedAt, long notesHandledVersion) {
    if (state == PENDING || state == COMPLETE) return state;
    return installedAt > 0L && installedAt == updatedAt && notesHandledVersion == 0L
        ? PENDING : COMPLETE;
  }
}
