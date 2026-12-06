package dev.kotoba.launcher;

public final class ActionFeedbackTest {
  public static void main(String[] args) {
    ActionFeedback feedback = new ActionFeedback();
    if (feedback.captureSound("open") || feedback.captureHaptic("drag") || feedback.finish() != null)
      throw new AssertionError("Independent actions aren't captured");
    feedback.begin("select");
    check(feedback.finish(), "select", "select");
    feedback.begin("select");
    feedback.captureSound("navigate");
    check(feedback.finish(), "navigate", "navigate");
    feedback.begin("open");
    feedback.captureSound("open");
    feedback.captureSound("unavailable");
    feedback.captureSound("complete");
    check(feedback.finish(), "unavailable", "unavailable");
    feedback.begin("open");
    feedback.captureSound("select");
    check(feedback.finish(), "select", "select"); // Explicit, even if the fallback has higher rank.
    feedback.begin("select");
    feedback.begin("open");
    feedback.captureSound("complete");
    if (feedback.finish() != null) throw new AssertionError("Nested click played early");
    check(feedback.finish(), "complete", "complete");
    feedback.begin("select");
    feedback.captureHaptic("preview");
    check(feedback.finish(), "select", "preview");
    feedback.begin("select");
    feedback.audioHandledDirectly();
    check(feedback.finish(), null, "select");
    feedback.begin("");
    feedback.captureHaptic("drag");
    check(feedback.finish(), null, "drag");
    feedback.begin("");
    feedback.captureSound("bad-cue");
    check(feedback.finish(), null, null);
    feedback.begin("navigate");
    feedback.captureHaptic("tap");
    check(feedback.finish(), "navigate", "tap");
    for (int i = 0; i < 3; i++) {
      feedback.begin("select");
      check(feedback.finish(), "select", "select");
    }
    ActionFeedback.Detents wheel = new ActionFeedback.Detents();
    if (wheel.allows(false, 100) || !wheel.allows(true, 100)
        || wheel.allows(true, 100) || wheel.allows(true, 130)
        || wheel.allows(true, 164) || !wheel.allows(true, 165)
        || wheel.allows(false, 230) || !wheel.allows(true, 230)
        || !wheel.allows(true, 5))
      throw new AssertionError("Wheel feedback follows only meaningful, rate-limited detents");
    System.out.println("ActionFeedbackTest: single activation cues and bounded wheel detents passed");
  }

  private static void check(ActionFeedback.Cues cues, String expectedSound, String expectedHaptic) {
    if (cues == null || !java.util.Objects.equals(cues.sound, expectedSound)
        || !java.util.Objects.equals(cues.haptic, expectedHaptic))
      throw new AssertionError("Expected " + expectedSound + "/" + expectedHaptic);
  }
}
