package dev.kotoba.launcher;

public final class FavoriteCrtTimingTest {
  public static void main(String[] args) {
    check(FavoriteCrtTiming.rest(0) == 7500, "earliest next pulse");
    check(FavoriteCrtTiming.rest(FavoriteCrtTiming.REST_CHOICES - 1) == 13500, "latest next pulse");
    check(FavoriteCrtTiming.step(-1) == -1, "no pre-pulse state");
    check(FavoriteCrtTiming.step(0) == 0 && FavoriteCrtTiming.step(63) == 0, "stable first scan band");
    check(FavoriteCrtTiming.step(64) == 1, "steps at elapsed deadline");
    check(FavoriteCrtTiming.next(95) == 33, "late callback returns to fixed cadence");
    check(FavoriteCrtTiming.step(447) == 6 && FavoriteCrtTiming.step(448) == -1, "short bounded pulse");
    for (int i = 0; i < FavoriteCrtTiming.STEPS; i++) {
      check(FavoriteCrtTiming.light(i) <= 21 && FavoriteCrtTiming.dark(i) <= 27,
          "only faint local scanlines");
    }
    check(FavoriteCrtTiming.light(0) < FavoriteCrtTiming.light(2)
        && FavoriteCrtTiming.light(6) < FavoriteCrtTiming.light(2), "low-risk eased start and tail");
    System.out.println("Favorites CRT timing stays sparse, stepped, and low opacity.");
  }

  private static void check(boolean ok, String label) {
    if (!ok) throw new AssertionError(label);
  }
}
