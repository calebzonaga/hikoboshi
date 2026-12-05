package dev.kotoba.launcher;

public final class ConnectionIndicatorRefreshTest {
  private static final class Clock implements ConnectionIndicatorRefresh.Queue {
    Runnable pending;
    long now, due;
    int posts, removes;
    boolean accepts = true;

    @Override public boolean postDelayed(Runnable action, long millis) {
      if (!accepts) return false;
      check(pending == null, "more than one refresh scheduled");
      pending = action;
      due = now + millis;
      posts++;
      return true;
    }

    @Override public void remove(Runnable action) {
      check(pending == action, "removed a different event");
      pending = null;
      removes++;
    }

    void advance(long time) {
      now = time;
      if (pending == null || time < due) return;
      Runnable action = pending;
      pending = null;
      action.run();
    }
  }

  private static void check(boolean condition, String message) {
    if (!condition) throw new AssertionError(message);
  }

  public static void main(String[] ignored) {
    Clock clock = new Clock();
    boolean[] visible = {true};
    int[] reads = {0};
    ConnectionIndicatorRefresh work = new ConnectionIndicatorRefresh(
        () -> visible[0], () -> reads[0]++, clock);

    // 120 events across <100 ms must not postpone the first deadline or poll
    // the battery/network services until the single queued refresh.
    for (int i = 0; i < 120; i++) {
      clock.advance(i * 3 / 4);
      work.schedule();
    }
    check(clock.posts == 1 && reads[0] == 0, "burst was not coalesced");
    clock.advance(99);
    check(reads[0] == 0, "refreshed before deadline");
    clock.advance(100);
    check(reads[0] == 1, "events postponed refresh");

    work.schedule();
    visible[0] = false;
    work.cancel();
    for (int i = 0; i < 120; i++) work.schedule();
    clock.advance(1000);
    check(clock.posts == 2 && clock.removes == 1 && reads[0] == 1,
        "off-screen callbacks still queued work");
    visible[0] = true;
    work.refreshNow();
    check(clock.posts == 2 && reads[0] == 2, "wake did not update immediately");

    work.schedule();
    visible[0] = false; // Guard if a callback is already being dequeued.
    clock.advance(1200);
    check(reads[0] == 2, "queued action refreshed a hidden screen");

    visible[0] = true;
    clock.accepts = false;
    work.schedule();
    clock.accepts = true;
    work.schedule();
    check(clock.posts == 4, "posting failure left stuck state");
    work.refreshNow();
    clock.advance(1400);
    check(reads[0] == 3 && clock.removes == 2, "immediate refresh failed to supersede queued one");
    System.out.println("Connection indicators: 120-event burst yields 1 refresh; 120 screen-off events yield 0");
  }
}
