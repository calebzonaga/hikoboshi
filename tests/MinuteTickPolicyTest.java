package dev.kotoba.launcher;

public final class MinuteTickPolicyTest {
  public static void main(String[] args) {
    for (String fixed : new String[] {AppearanceMode.DARK, AppearanceMode.LIGHT, AppearanceMode.SYSTEM}) {
      check(!MinuteTickPolicy.needed(true, true, false, false, fixed),
          "Away from Home, fixed appearance should schedule no minute wakes");
      check(MinuteTickPolicy.needed(true, true, false, true, fixed),
          "Returning Home must restore its normal tick");
    }
    check(MinuteTickPolicy.needed(true, true, false, false, AppearanceMode.DAY_NIGHT),
        "Day/night appearance still changes away from Home");
    check(!MinuteTickPolicy.needed(false, true, false, true, AppearanceMode.DAY_NIGHT),
        "Pause must turn the timer off");
    check(!MinuteTickPolicy.needed(true, false, false, true, AppearanceMode.DAY_NIGHT),
        "Screen-off must turn the timer off");
    check(!MinuteTickPolicy.needed(true, true, true, true, AppearanceMode.DAY_NIGHT),
        "Degraded UI must not keep a timer");
    check(MinuteTickPolicy.nextDelayMs(0L) == 60_075L, "Aligned minute delay");
    check(MinuteTickPolicy.nextDelayMs(59_999L) == 76L, "Near-boundary delay");
    check(MinuteTickPolicy.nextDelayMs(-1L) == 76L, "Negative wall clock");
    System.out.println("Minute tick: 0 vs 60 scheduled callbacks per steady hour away from Home in fixed appearance; Home/day-night unchanged.");
  }

  private static void check(boolean condition, String detail) {
    if (!condition) throw new AssertionError(detail);
  }
}
