package dev.kotoba.launcher;

import java.util.Arrays;

public final class ClockDrawWorkTest {
  public static void main(String[] args) {
    checkGlyphs("23:05", new int[] {2, 3, -2, 0, 5});
    checkGlyphs("٢٣：０５", new int[] {2, 3, -2, 0, 5});
    checkGlyphs(" 3:05", new int[] {-1, 3, -2, 0, 5});
    if (ClockGlyphLayout.read("2.35") != null || ClockGlyphLayout.read("") != null)
      throw new AssertionError("Unsupported glyphs should use native text");
    if (ClockPulseDeadline.next(999, 100) != 101
        || ClockPulseDeadline.next(500, 100) != 600
        || ClockPulseDeadline.next(130, 100) != 132)
      throw new AssertionError("Idle and in-pulse deadlines remain the same");
    ClockPulseDeadline deadline = new ClockPulseDeadline();
    long scheduled = -1;
    int oldWrites = 0, deduplicatedWrites = 0, originalInvocations = 0;
    int frame = 0;
    for (int ms = 0; ms < 60_000; ms++) {
      if (ms == scheduled) {
        if (!deadline.clear()) throw new AssertionError("Dispatch must consume pending flag");
        originalInvocations++;
      }
      if (ms != scheduled && ms != Math.round(frame * 1000f / 90)) continue;
      if (ms == Math.round(frame * 1000f / 90)) frame++;
      // Unrelated UI redraws can happen at display cadence; the clock's independent
      // animation time and timer calculations are identical under both schedulers.
      long next = ClockPulseDeadline.next(ClockColonPulse.phase(ms + 1234), ms);
      oldWrites++;
      if (!deadline.matches(next)) {
        deadline.clear();
        deadline.arm(next);
        deduplicatedWrites++;
      }
      scheduled = next;
    }
    if (oldWrites < 5400 || deduplicatedWrites >= oldWrites / 4 || originalInvocations < 400)
      throw new AssertionError("Expected redundant requests, not dropped deadlines or pulses");
    if (!deadline.clear() || deadline.clear()) throw new AssertionError("Detach cancels once");
    System.out.println("Clock draw-work checks passed; 90Hz redraw model scheduled "
        + oldWrites + " → " + deduplicatedWrites + " clock callbacks per minute.");
  }

  private static void checkGlyphs(String text, int[] expected) {
    ClockGlyphLayout layout = ClockGlyphLayout.read(text);
    if (layout == null || !Arrays.equals(expected, layout.glyphs)
        || Math.abs(layout.width - (4 * 22f + 8f + 4 * 2.4f)) > .001f)
      throw new AssertionError("Clock glyphs changed for " + text);
  }
}
