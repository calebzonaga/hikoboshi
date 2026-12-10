package dev.kotoba.launcher;

public final class PlayerVolumeKeysTest {
  private static void check(boolean pass) {
    if (!pass) throw new AssertionError();
  }

  public static void main(String[] ignored) {
    PlayerVolumeKeys keys = new PlayerVolumeKeys();
    Object closedPlayer = new Object();
    Object newPlayer = new Object();
    PlayerVolumeKeys.Press up = keys.direction(true);
    PlayerVolumeKeys.Press down = keys.direction(false);
    check(up.owner(1, 100L) == null);
    up.start(1, 100L, closedPlayer);
    check(up.owner(1, 100L) == closedPlayer);
    check(!up.finish(2, 100L));
    check(!up.finish(1, 101L));
    check(down.owner(1, 100L) == null);
    down.start(1, 101L, null);
    check(!down.finish(1, 101L));
    check(up.finish(1, 100L));
    check(!up.finish(1, 100L));
    up.start(1, 102L, newPlayer);
    check(up.owner(1, 100L) == null && up.owner(1, 102L) == newPlayer);
    check(PlayerVolumeKeys.percent(0, 15, 8, false) == 53);
    check(PlayerVolumeKeys.percent(2, 16, 9, false) == 50);
    check(PlayerVolumeKeys.percent(0, 15, 15, true) == 0);
    check(PlayerVolumeKeys.percent(7, 7, 7, false) == 0);
    check(PlayerVolumeKeys.percent(0, 15, -1, false) == 0);
    check(PlayerVolumeKeys.percent(0, 15, 50, false) == 100);
    check(PlayerVolumeKeys.segments(0) == 0 && PlayerVolumeKeys.segments(1) == 1);
    check(PlayerVolumeKeys.segments(90) == 9 && PlayerVolumeKeys.segments(100) == 10);
  }
}
