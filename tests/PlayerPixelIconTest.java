package dev.kotoba.launcher;

public final class PlayerPixelIconTest {
  public static void main(String[] args) {
    for (PlayerPixelIcon icon : PlayerPixelIcon.values()) {
      if (icon.height() != 7 || icon.cellSize(2, 48, 48) != 2
          || icon.cellSize(3, icon.width, icon.height()) != 1
          || icon.cellSize(3, icon.width - 1, 48) != 0) throw new AssertionError(icon);
      for (int y = 0; y < icon.height(); y++)
        if (icon.row(y) == 0 || (icon.row(y) >>> icon.width) != 0)
          throw new AssertionError("mask outside canvas");
    }
    for (int y = 0; y < PlayerPixelIcon.NEXT.height(); y++) {
      int mirror = Integer.reverse(PlayerPixelIcon.PREVIOUS.row(y)) >>> (32 - PlayerPixelIcon.PREVIOUS.width);
      if (mirror != PlayerPixelIcon.NEXT.row(y)) throw new AssertionError("transport arrows are not mirrored");
    }
    if (PlayerPixelIcon.PLAY.row(3) == PlayerPixelIcon.PAUSE.row(3))
      throw new AssertionError("play and pause should be visually distinct");
    System.out.println("PlayerPixelIconTest passed");
  }
}
