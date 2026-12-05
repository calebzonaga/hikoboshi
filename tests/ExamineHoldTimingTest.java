package dev.kotoba.launcher;

final class ExamineHoldTimingTest {
  public static void main(String[] args) {
    check(ExamineHoldTiming.delay(500) == 215, "Standard Examine takes half the old 430ms");
    check(ExamineHoldTiming.delay(450) == 190, "Shorter default takes half the old 380ms");
    check(ExamineHoldTiming.delay(400) == 175, "Shorter default takes half the old 350ms");
    check(ExamineHoldTiming.delay(499) == 215, "Fractional milliseconds round up");
    check(ExamineHoldTiming.delay(351) == 175, "Lower eligible boundary is shortened");
    check(ExamineHoldTiming.delay(350) == 350, "Already short stays unchanged");
    check(ExamineHoldTiming.delay(501) == 501, "Above normal range retains the platform delay");
    check(ExamineHoldTiming.delay(1000) == 1000, "Accessibility long timing is unchanged");
    check(ExamineHoldTiming.delay(1500) == 1500, "Longest timing is unchanged");
    check(!ExamineHoldTiming.outsideSlop(10, 10, 13, 14, 5), "Small hold jitter stays eligible");
    check(ExamineHoldTiming.outsideSlop(10, 10, 16, 10, 5), "Clear drag cancels Examine");
    check(ExamineHoldTiming.outsideSlop(10, 10, 14, 14, 5), "Diagonal movement cancels Examine");
    check(ExamineHoldTiming.abandonsTouch(true, false, 10, 10, 10, 10, 5),
        "A second pointer cancels even without movement");
    check(!ExamineHoldTiming.abandonsTouch(false, true, 10, 10, 13, 14, 5),
        "Finger jitter at the slop boundary does not suppress taps");
    check(ExamineHoldTiming.abandonsTouch(false, true, 10, 10, 10, 4, 5),
        "A vertical drag cancels the child without firing Examine");
    System.out.println("Examine timing, accessibility timeout, and movement boundary checks passed.");
  }

  private static void check(boolean value, String label) {
    if (!value) throw new AssertionError(label);
  }
}
