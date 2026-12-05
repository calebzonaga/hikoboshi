package dev.kotoba.launcher;

public final class GreetingTickerMotionTest {
  public static void main(String[] args) {
    pass(90, 320); // Short everyday greeting.
    pass(530, 280); // Long line with readings on a compact Home.
    if (GreetingTickerMotion.DWELL_MS < 2000)
      throw new AssertionError("First reading must have a stationary dwell");
    long mdpi = GreetingTickerMotion.durationMs(80, 320, 1f);
    long xhdpi = GreetingTickerMotion.durationMs(160, 640, 2f);
    if (mdpi != xhdpi) throw new AssertionError("Different apparent speed by density");
    System.out.println("Greeting ticker: right-to-left exits and entries, reading dwell and density parity.");
  }

  private static void pass(int line, int width) {
    check(0, 0, line, width);
    check(1, 1, line, width);
    check(line, line, line, width);            // Out of sight to the left.
    check(1 - width, line + 1, line, width);  // Re-enters at the far right.
    check(-1, line + width - 1, line, width);
    check(0, line + width, line, width);
  }

  private static void check(int expected, int distance, int line, int width) {
    if (GreetingTickerMotion.position(distance, line, width) != expected)
      throw new AssertionError("Wrong position at " + distance);
  }
}
