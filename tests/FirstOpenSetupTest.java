package dev.kotoba.launcher;

public final class FirstOpenSetupTest {
  public static void main(String[] args) {
    check(FirstOpenSetup.PENDING, FirstOpenSetup.UNDECIDED, 42, 42, 0, "fresh install");
    check(FirstOpenSetup.COMPLETE, FirstOpenSetup.UNDECIDED, 42, 81, 0, "existing install on upgrade");
    check(FirstOpenSetup.COMPLETE, FirstOpenSetup.UNDECIDED, 42, 42, 27, "existing patch history");
    check(FirstOpenSetup.COMPLETE, FirstOpenSetup.UNDECIDED, 0, 0, 0, "unknown install time");
    check(FirstOpenSetup.PENDING, FirstOpenSetup.PENDING, 42, 81, 27, "interrupted setup on upgrade");
    check(FirstOpenSetup.COMPLETE, FirstOpenSetup.COMPLETE, 42, 42, 0, "skip persists");
    System.out.println("First-open setup policy passed");
  }

  private static void check(int expected, int state, long installedAt, long updatedAt, long version,
      String scenario) {
    int actual = FirstOpenSetup.resolve(state, installedAt, updatedAt, version);
    if (actual != expected) throw new AssertionError(scenario + ": expected " + expected + ", got " + actual);
  }
}
