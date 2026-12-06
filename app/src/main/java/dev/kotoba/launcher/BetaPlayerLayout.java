package dev.kotoba.launcher;

/** Geometry of a single handheld chassis (dp), projected at the window's physical orientation. */
final class BetaPlayerLayout {
  static final int EDGE = 6, GAP = 8, TARGET = 48, ACTION_WIDTH = 152, ACTION_HEIGHT = 144;
  static final int TOP = 0, RIGHT = 1, BOTTOM = 2, LEFT = 3;
  private static final int MIN_WHEEL = 104, MAX_WHEEL = 184, MAX_GLASS_SHORT = 420;
  private static final int MIN_DECK_WIDTH = MIN_WHEEL + GAP + ACTION_WIDTH;

  final int turn, glassWidth, glassHeight, deckWidth, wheel, actionsWidth, actionsHeight;
  final boolean wide, deckRow, wheelFirst, screenFirst;

  private BetaPlayerLayout(int turn, int glassShort, int glassLong, int wheel, boolean physicalRow) {
    this.turn = turn;
    wide = (turn & 1) != 0;
    deckRow = physicalRow != wide;
    // A left turn brings the physical bottom (controls) rightward and physical left (wheel) down.
    screenFirst = turn <= 1;
    wheelFirst = physicalRow ? turn == 0 || turn == 3 : screenFirst;
    glassWidth = wide ? glassLong : glassShort;
    glassHeight = wide ? glassShort : glassLong;
    this.wheel = wheel;
    actionsWidth = wide ? ACTION_HEIGHT : ACTION_WIDTH;
    actionsHeight = wide ? ACTION_WIDTH : ACTION_HEIGHT;
    deckWidth = deckRow ? wheel + GAP + actionsWidth : Math.max(wheel, actionsWidth);
  }

  static BetaPlayerLayout measure(int width, int height, int deviceShort, int deviceLong, int turn) {
    int orientation = turn & 3;
    boolean wide = (orientation & 1) != 0;
    // Stable reserves absorb portrait/landscape differences in system bars and notches.
    int shortLimit = Math.max(0, deviceShort - 24 - 2 * EDGE);
    int longLimit = Math.max(0, deviceLong - 40 - 2 * EDGE);
    int safeShort = Math.min(shortLimit, Math.max(0, (wide ? height : width) - 2 * EDGE));
    int safeLong = Math.min(longLimit, Math.max(0, (wide ? width : height) - 2 * EDGE));
    if (safeShort < MIN_DECK_WIDTH || safeLong < safeShort + GAP + ACTION_HEIGHT) {
      if (wide && width >= ACTION_HEIGHT + GAP + 2 * EDGE
          && height >= ACTION_WIDTH + GAP + 2 * EDGE) {
        // Keep even split-screen landscape fixed. Fit its smaller glass and deck side by side.
        int usableW = width - 2 * EDGE, usableH = height - 2 * EDGE;
        int wheel = Math.min(Math.min(MAX_WHEEL, usableH - ACTION_WIDTH - GAP),
            Math.max(0, usableW / 2 - GAP));
        int glassWidth = Math.min(Math.round(usableH * 1.7f),
            usableW - GAP - Math.max(wheel, ACTION_HEIGHT));
        return new BetaPlayerLayout(orientation, Math.min(MAX_GLASS_SHORT, usableH),
            glassWidth, wheel, true);
      }
      // Tight split-screen windows still get complete targets and a scrollable upright face.
      int innerWidth = Math.max(0, width - 2 * EDGE);
      int innerHeight = Math.max(0, height - 2 * EDGE);
      int shortGlass = Math.min(MAX_GLASS_SHORT, Math.min(innerWidth, innerHeight));
      boolean row = innerWidth >= MIN_DECK_WIDTH;
      int wheel = row ? Math.min(MAX_WHEEL, innerWidth - ACTION_WIDTH - GAP)
          : Math.min(MAX_WHEEL, innerWidth);
      return new BetaPlayerLayout(0, shortGlass, shortGlass, wheel, row);
    }
    int wheel = Math.min(MAX_WHEEL, safeShort - ACTION_WIDTH - GAP);
    int shortGlass = Math.min(MAX_GLASS_SHORT, safeShort);
    int longGlass = Math.max(shortGlass, Math.min(Math.round(shortGlass * 1.7f),
        safeLong - GAP - Math.max(wheel, ACTION_HEIGHT)));
    return new BetaPlayerLayout(orientation, shortGlass, longGlass, wheel, true);
  }

  static boolean surfaceCanScroll(int width, int height) { return height > width; }

  int projectButton(int position) { return (position - turn) & 3; }
  int confirmSocket() { return -1; } // Center of the separate diamond.
  int playPauseSocket() { return projectButton(BOTTOM); }

  // Bit 0 = right edge, bit 1 = bottom edge. This is the same physical upper-right LED.
  int powerLedCorner() { return (turn & 2) | ((turn ^ 1 ^ (turn >> 1)) & 1); }
}
