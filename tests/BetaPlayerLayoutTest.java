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
    check(!BetaPlayerLayout.ringPoint(52, 52, 104, 104, 28, 28, 76, 76),
        "center OK taps do not start ring scroll");
    check(!BetaPlayerLayout.ringPoint(73, 73, 104, 104, 28, 28, 76, 76),
        "the accessible OK corner does not steal ring rotation");
    check(BetaPlayerLayout.ringPoint(52, 10, 104, 104, 28, 28, 76, 76),
        "the ring alone detects rotary gestures");
    check(!BetaPlayerLayout.ringPoint(0, 0, 104, 104, 28, 28, 76, 76),
        "outside the ring cannot rotate it");
    BetaPlayerLayout shallow = BetaPlayerLayout.measure(560, 220, 360, 780, 1);
    check(shallow.wide && shallow.deckRow && shallow.hubSize() >= 48 && shallow.wheel - shallow.hubSize() >= 20,
        "short landscape preserves both OK and the rotary ring");
    check(shallow.glassWidth + shallow.deckWidth + BetaPlayerLayout.GAP + 2 * BetaPlayerLayout.EDGE <= 560,
        "short landscape ring fits without dragging");
    for (int turn = 0; turn < 4; turn++) {
      boolean wide = turn % 2 != 0;
      BetaPlayerLayout fit = BetaPlayerLayout.measure(wide ? 748 : 360, wide ? 346 : 748, 360, 780, turn);
      check(fit.screenFirst == (turn <= 1), "deck stays at the phone's physical bottom");
      check(fit.wheelFirst == (turn == 0 || turn == 3), "wheel sits on the diamond's physical left");
      check(fit.deckRow == !wide, "one physical row rotates with the handset");
      check(fit.projectButton(BetaPlayerLayout.TOP) == ((4 - turn) & 3), "menu socket stays fixed");
      check(fit.projectButton(BetaPlayerLayout.LEFT) == ((7 - turn) & 3), "previous socket stays fixed");
      checkButtonBank(fit);
      checkMirrored(fit, BetaPlayerLayout.measure(wide ? 748 : 360, wide ? 346 : 748,
          360, 780, turn, true));
    }
    checkMirrored(stacked, BetaPlayerLayout.measure(252, 470, 360, 780, 0, true));
    checkMirrored(split, BetaPlayerLayout.measure(420, 260, 360, 780, 1, true));
    checkMirrored(shallow, BetaPlayerLayout.measure(560, 220, 360, 780, 1, true));
    // Room starts below an existing fixed header and consumes no additional band.
    int standardRoom = BetaPlayerLayout.landscapeArtworkRoom(527, 128, 320);
    check(BetaPlayerLayout.landscapeArtworkSide(standardRoom, 250) == 250,
        "wide LCD grows a square to its measured height while preserving metadata width");
    int tightRoom = BetaPlayerLayout.landscapeArtworkRoom(155, 128, 320);
    check(BetaPlayerLayout.landscapeArtworkSide(tightRoom, 255) == 78
        && BetaPlayerLayout.landscapeArtworkSide(standardRoom, 160) == 160,
        "compact width and short height cap the same square side");
    check(BetaPlayerLayout.landscapeMetadataReserve(1.3f) > BetaPlayerLayout.landscapeMetadataReserve(1f),
        "large text reserves additional lane width");
    check(BetaPlayerLayout.landscapeSceneryWidth(527) == 128
        && BetaPlayerLayout.landscapeSceneryWidth(230) == 86
        && BetaPlayerLayout.landscapeSceneryWidth(190) == 0,
        "header train shrinks or hides before competing with captions");
    System.out.println("MP3 glass, wheel and button sockets remain fixed in phone coordinates across rotation.");
  }

  private static void checkMirrored(BetaPlayerLayout left, BetaPlayerLayout right) {
    check(left.wheelFirst != right.wheelFirst && left.deckRow == right.deckRow
        && left.screenFirst == right.screenFirst && left.turn == right.turn,
        "right swaps control modules along the existing deck axis only");
    check(left.glassWidth == right.glassWidth && left.glassHeight == right.glassHeight
        && left.deckWidth == right.deckWidth && left.wheel == right.wheel
        && left.hubSize() == right.hubSize(), "glass and target sizes stay identical");
    for (int socket = 0; socket < 4; socket++) {
      BetaPlayerLayout.ButtonBounds a = left.button(socket), b = right.button(socket);
      check(a.left == b.left && a.top == b.top && a.width == b.width && a.height == b.height
          && left.projectButton(socket) == right.projectButton(socket),
          "Menu, Previous, Next and Play stay in the same sockets");
    }
    checkButtonBank(right);
  }

  private static void checkButtonBank(BetaPlayerLayout layout) {
    BetaPlayerLayout.ButtonBounds play = layout.button(BetaPlayerLayout.BOTTOM);
    BetaPlayerLayout.ButtonBounds[] targets = {
        layout.button(BetaPlayerLayout.TOP), layout.button(BetaPlayerLayout.LEFT),
        layout.button(BetaPlayerLayout.RIGHT), play
    };
    check(Math.max(play.width, play.height) == 80, "play/pause remains the widest target");
    for (int i = 0; i < targets.length; i++) {
      BetaPlayerLayout.ButtonBounds a = targets[i];
      check(Math.min(a.width, a.height) >= 48 && a.left >= 0 && a.top >= 0
          && a.left + a.width <= layout.actionsWidth && a.top + a.height <= layout.actionsHeight,
          "every button has a full touch target inside the fixed deck");
      for (int j = i + 1; j < targets.length; j++) {
        BetaPlayerLayout.ButtonBounds b = targets[j];
        check(a.left + a.width <= b.left || b.left + b.width <= a.left
            || a.top + a.height <= b.top || b.top + b.height <= a.top, "buttons never overlap");
      }
    }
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
