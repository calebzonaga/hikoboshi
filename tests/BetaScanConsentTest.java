package dev.kotoba.launcher;
public final class BetaScanConsentTest {
  public static void main(String[] args) {
    Object old = new Object(), live = new Object();
    BetaScanConsent c = new BetaScanConsent();
    check(!c.consume(old, true, true)); // Opening the sheet does not scan.
    check(c.begin(old, false)); check(!c.consume(old, true, true));
    check(!c.permissionResult(old, true)); // Permission result before resume.
    check(!c.consume(old, false, true)); check(c.consume(old, true, true));
    check(!c.consume(old, true, true));
    check(c.begin(old, false)); c.invalidate();
    check(!c.begin(live, false)); check(!c.permissionResult(live, true));
    check(!c.consume(live, true, true)); check(c.begin(live, true));
    check(c.consume(live, true, true));
    check(c.begin(live, false)); check(c.permissionResult(live, false));
    check(!c.consume(live, true, true));
    check(c.begin(live, true)); check(!c.consume(live, true, false));
    check(!c.consume(live, true, true));
    check(c.begin(live, false)); c.requestFailed(); check(c.begin(live, true));
    check(c.consume(live, true, true));
  }
  private static void check(boolean ok) { if (!ok) throw new AssertionError(); }
}
