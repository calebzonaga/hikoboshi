package dev.kotoba.launcher;

import java.io.StringReader;

final class ReleaseNotesTest {
  public static void main(String[] args) throws Exception {
    check(ReleaseNotes.isUnseen(16, 0), "New install can see release notes");
    check(ReleaseNotes.isUnseen(16, 15), "New version can see release notes");
    check(!ReleaseNotes.isUnseen(16, 16), "Same version is not repeated");
    check(!ReleaseNotes.isUnseen(15, 16), "Downgrade does not replay notes");
    check(!ReleaseNotes.isUnseen(0, 0), "Invalid version is not shown");
    check(ReleaseNotes.shouldShow(17, 16, true), "Automatic notes default to showing new versions");
    check(!ReleaseNotes.shouldShow(17, 16, false), "Opt-out suppresses the next update");
    check(!ReleaseNotes.shouldShow(23, 16, false), "Opt-out persists across version changes");
    long resumedAt = ReleaseNotes.handledThrough(23, 16);
    check(!ReleaseNotes.shouldShow(23, resumedAt, true), "Re-enabling does not show skipped notes");
    check(ReleaseNotes.shouldShow(24, resumedAt, true), "Re-enabling restores notices for future updates");
    check(ReleaseNotes.handledThrough(22, resumedAt) == resumedAt,
        "Re-enabling after downgrade does not lower the handled marker");
    check("• Test notes.\n• Another update.".equals(
        ReleaseNotes.read(new StringReader("0.2.14\n• Test notes.\n• Another update.\n"), "0.2.14")),
        "UTF-8 English changelog and bullets are preserved");
    check(ReleaseNotes.read(new StringReader("0.2.13\nPrevious notes"), "0.2.14").isEmpty(),
        "Out-of-date release content is not shown");
    check(ReleaseNotes.read(new StringReader("0.2.14\n  "), "0.2.14").isEmpty(),
        "Empty notes do not trigger a popup");
    check(ReleaseNotes.read(new StringReader("0.2.14\n" + "x".repeat(3100)), "0.2.14").isEmpty(),
        "Oversized notes do not trigger a popup");
    System.out.println("Release notes: version gating, content match, and one-time eligibility passed.");
  }

  private static void check(boolean value, String message) {
    if (!value) throw new AssertionError(message);
  }
}
