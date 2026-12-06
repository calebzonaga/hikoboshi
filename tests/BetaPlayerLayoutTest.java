package dev.kotoba.launcher;

public final class BetaPlayerLayoutTest {
  public static void main(String[] args) {
    invariant(360, 780, 360, 748, 748, 346, 324, 551, 164);
    invariant(412, 840, 402, 823, 811, 399, 376, 596, 184);
    invariant(320, 568, 320, 544, 544, 304, 284, 364, 124);
    invariant(540, 920, 530, 892, 885, 520, 420, 676, 184);
    BetaPlayerLayout stacked = BetaPlayerLayout.measure(252, 470, 360, 780, 0);
    check(!stacked.wide && !stacked.deckRow && stacked.wheel >= 104, "compact split permits vertical scrolling");
    check(BetaPlayerLayout.surfaceCanScroll(360, 748), "compact portrait keeps its vertical fallback");
    check(!BetaPlayerLayout.surfaceCanScroll(748, 346), "landscape chassis cannot scroll");
    BetaPlayerLayout split = BetaPlayerLayout.measure(420, 260, 360, 780, 1);
    check(split.wide && !split.deckRow
        && split.wheel + split.actionsHeight + BetaPlayerLayout.GAP + 2 * BetaPlayerLayout.EDGE <= 260
        && split.glassWidth + split.deckWidth + BetaPlayerLayout.GAP + 2 * BetaPlayerLayout.EDGE <= 420,
        "compact landscape still fits the glass and control deck without dragging");
    for (int turn = 0; turn < 4; turn++) {
      boolean wide = turn % 2 != 0;
      BetaPlayerLayout fit = BetaPlayerLayout.measure(wide ? 748 : 360, wide ? 346 : 748, 360, 780, turn);
      check(fit.screenFirst == (turn <= 1), "deck stays at the phone's physical bottom");
      check(fit.wheelFirst == (turn == 0 || turn == 3), "wheel sits on the diamond's physical left");
      check(fit.deckRow == !wide, "one physical row rotates with the handset");
      check(fit.projectButton(BetaPlayerLayout.TOP) == ((4 - turn) & 3), "menu socket stays fixed");
      check(fit.projectButton(BetaPlayerLayout.LEFT) == ((7 - turn) & 3), "previous socket stays fixed");
      check(fit.confirmSocket() == -1, "OK is always in the center");
      check(fit.playPauseSocket() == ((6 - turn) & 3), "play/pause stays at physical bottom");
      check(fit.powerLedCorner() == new int[] {1, 0, 2, 3}[turn], "LED stays fixed to its physical corner");
    }
    System.out.println("MP3 glass, wheel and button sockets remain fixed in phone coordinates across rotation.");
  }

  private static void invariant(int devShort, int devLong, int pWidth, int pHeight, int lWidth,
      int lHeight, int small, int large, int wheel) {
    BetaPlayerLayout p = BetaPlayerLayout.measure(pWidth, pHeight, devShort, devLong, 0);
    BetaPlayerLayout l = BetaPlayerLayout.measure(lWidth, lHeight, devShort, devLong, 1);
    check(p.glassWidth == small && p.glassHeight == large && l.glassWidth == large
        && l.glassHeight == small && p.wheel == wheel && l.wheel == wheel,
        "same physical display and wheel on rotation: " + devShort + ", actual "
            + p.glassWidth + "×" + p.glassHeight + " wheel " + p.wheel);
    check(l.actionsWidth == p.actionsHeight && l.actionsHeight == p.actionsWidth,
        "same physical action deck");
    check(l.glassWidth + BetaPlayerLayout.GAP + l.deckWidth + 2 * BetaPlayerLayout.EDGE <= lWidth,
        "wide chassis fits safe window");
  }

  private static void check(boolean value, String message) {
    if (!value) throw new AssertionError(message);
  }
}
