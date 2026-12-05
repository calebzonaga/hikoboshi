package dev.kotoba.launcher;

public final class ClockColonPulseTest {
  public static void main(String[] args) {
    check(0, ClockColonPulse.phase(1_000), "whole second");
    check(123, ClockColonPulse.phase(45_123), "epoch-independent phase");
    check(999, ClockColonPulse.phase(-1), "pre-epoch phase");
    check(255, ClockColonPulse.alpha(255, 0), "second boundary starts steady");
    check(171, ClockColonPulse.alpha(255, 115), "soft but legible dip at midpoint");
    check(255, ClockColonPulse.alpha(255, 230), "returns to full brightness");
    check(200, ClockColonPulse.alpha(200, 999), "idle remainder of second");
    check(0, ClockColonPulse.alpha(0, 115), "respects transparent base");
    System.out.println("8 clock colon pulse checks passed");
  }

  private static void check(int expected, int actual, String label) {
    if (expected != actual) throw new AssertionError(label + ": " + actual);
  }
}
