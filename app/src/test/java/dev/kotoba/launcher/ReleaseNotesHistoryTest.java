package dev.kotoba.launcher;

import java.io.StringReader;

public final class ReleaseNotesHistoryTest {
  public static void main(String[] args) throws Exception {
    String archive = "@95\t0.2.93\ncurrent\n@94\t0.2.92\nsecond\n@93\t0.2.91\nfirst\n";
    eq("current\n\nHikoboshi 0.2.92\nsecond\n\nHikoboshi 0.2.91\nfirst", archive, 95, 92);
    eq("current", archive, 95, 94);
    eq("current", archive, 95, 0);
    eq("current", archive, 95, 95);
    eq("current", "@bad\t0.2.92\nsecond\n", 95, 92);
    eq("current", archive + "@94\t0.2.90\nwrong order\n", 95, 92);
    if (ReleaseNotes.shouldShow(95, 92, false)) throw new AssertionError("Opt-out ignored");
  }

  private static void eq(String expected, String archive, long installed, long handled)
      throws Exception {
    String actual = ReleaseNotes.withSkipped("current", new StringReader(archive), installed, handled);
    if (!expected.equals(actual)) throw new AssertionError(actual);
  }
}
