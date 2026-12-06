package dev.kotoba.launcher;

public final class ConfigurationRenderPolicyTest {
  public static void main(String[] args) {
    // Real Android diff bits are passed by MainActivity; their recognition here must not
    // drop live orientation/geometry/appearance changes mixed with keyboard flags.
    int keyboard = 1 | 2, orientation = 4, size = 8, other = 16;
    check(!ConfigurationRenderPolicy.rebuild(true, false, 0, keyboard), "skip duplicate");
    check(!ConfigurationRenderPolicy.rebuild(true, false, keyboard, keyboard), "skip keyboard-only");
    check(ConfigurationRenderPolicy.rebuild(false, false, 0, keyboard), "first layout");
    check(ConfigurationRenderPolicy.rebuild(true, true, keyboard, keyboard), "multi-window transition");
    for (int bit : new int[] {orientation, size, other, Integer.MIN_VALUE})
      check(ConfigurationRenderPolicy.rebuild(true, false, bit | keyboard, keyboard), "mixed config change");
    check(!ConfigurationRenderPolicy.notchChanged(-1, 31, 48, 8, 170, -1, 31, 48, 8, 170),
        "equal notch geometry cannot allocate/request layout");
    check(ConfigurationRenderPolicy.notchChanged(-1, 0, 48, 8, 170, -1, 31, 48, 8, 170),
        "first real notch");
    check(ConfigurationRenderPolicy.notchChanged(-1, 31, 48, 8, 170, -1, 31, 48, 12, 170)
        && ConfigurationRenderPolicy.notchChanged(-1, 31, 48, 8, 170, -1, 31, 48, 8, 190),
        "coordinate and inset changes stay live");
    System.out.println("Configuration render gates preserve genuine layout changes and ignore duplicate keyboard/inset work.");
  }

  private static void check(boolean condition, String clue) {
    if (!condition) throw new AssertionError(clue);
  }
}
