package dev.kotoba.launcher;

/** Geometry of a single handheld chassis (dp), projected at the window's physical orientation. */
final class BetaPlayerLayout {
  static final int EDGE = 6, GAP = 8, HUB_TARGET = 52, ACTION_WIDTH = 152, ACTION_HEIGHT = 144;
  static final int TOP = 0, RIGHT = 1, BOTTOM = 2, LEFT = 3;
  private static final int MIN_WHEEL = 104, MAX_WHEEL = 184, MAX_GLASS_SHORT = 420;
  private static final int MIN_DECK_WIDTH = MIN_WHEEL + GAP + ACTION_WIDTH;

  final int turn, glassWidth, glassHeight, deckWidth, wheel, actionsWidth, actionsHeight;
  final boolean wide, deckRow, wheelFirst, screenFirst;

  private BetaPlayerLayout(int turn, int glassShort, int glassLong, int wheel,
      boolean physicalRow, boolean wheelOnRight) {
    this.turn = turn;
    wide = (turn & 1) != 0;
    deckRow = physicalRow != wide;
    // A left turn brings the physical bottom (controls) rightward and physical left (wheel) down.
    screenFirst = turn <= 1;
    boolean physicalLeftFirst = physicalRow ? turn == 0 || turn == 3 : screenFirst;
    // Only the two control modules exchange sides. Their sockets and the glass keep
    // their original geometry/orientation, including in the narrow stacked fallback.
    wheelFirst = physicalLeftFirst != wheelOnRight;
    glassWidth = wide ? glassLong : glassShort;
    glassHeight = wide ? glassShort : glassLong;
    this.wheel = wheel;
    actionsWidth = wide ? ACTION_HEIGHT : ACTION_WIDTH;
    actionsHeight = wide ? ACTION_WIDTH : ACTION_HEIGHT;
    deckWidth = deckRow ? wheel + GAP + actionsWidth : Math.max(wheel, actionsWidth);
  }

  static BetaPlayerLayout measure(int width, int height, int deviceShort, int deviceLong, int turn) {
    return measure(width, height, deviceShort, deviceLong, turn, false);
  }

  static BetaPlayerLayout measure(int width, int height, int deviceShort, int deviceLong,
      int turn, boolean wheelOnRight) {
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
        if (wheel < 80) {
          // In a very short, wide window put the wheel and bank on one visual row
          // so OK still has a full-size target with a usable ring around it.
          int briefGlass = Math.min(160, Math.max(96, usableW / 3));
          int compactWheel = Math.min(MAX_WHEEL, Math.min(usableH, usableW - ACTION_HEIGHT - 2 * GAP - briefGlass));
          if (compactWheel >= 80) {
            int compactGlass = usableW - ACTION_HEIGHT - 2 * GAP - compactWheel;
            return new BetaPlayerLayout(orientation, Math.min(MAX_GLASS_SHORT, usableH),
                compactGlass, compactWheel, false, wheelOnRight);
          }
        }
        int glassWidth = Math.min(Math.round(usableH * 1.7f),
            usableW - GAP - Math.max(wheel, ACTION_HEIGHT));
        return new BetaPlayerLayout(orientation, Math.min(MAX_GLASS_SHORT, usableH),
            glassWidth, wheel, true, wheelOnRight);
      }
      // Tight split-screen windows still get complete targets and a scrollable upright face.
      int innerWidth = Math.max(0, width - 2 * EDGE);
      int innerHeight = Math.max(0, height - 2 * EDGE);
      int shortGlass = Math.min(MAX_GLASS_SHORT, Math.min(innerWidth, innerHeight));
      boolean row = innerWidth >= MIN_DECK_WIDTH;
      int wheel = row ? Math.min(MAX_WHEEL, innerWidth - ACTION_WIDTH - GAP)
          : Math.min(MAX_WHEEL, innerWidth);
      return new BetaPlayerLayout(0, shortGlass, shortGlass, wheel, row, wheelOnRight);
    }
    int wheel = Math.min(MAX_WHEEL, safeShort - ACTION_WIDTH - GAP);
    int shortGlass = Math.min(MAX_GLASS_SHORT, safeShort);
    int longGlass = Math.max(shortGlass, Math.min(Math.round(shortGlass * 1.7f),
        safeLong - GAP - Math.max(wheel, ACTION_HEIGHT)));
    return new BetaPlayerLayout(orientation, shortGlass, longGlass, wheel, true, wheelOnRight);
  }

  static int landscapeMetadataReserve(float fontScale) {
    return 128 + Math.min(64, Math.round(Math.max(0f, fontScale - 1f) * 76f));
  }

  static int landscapeArtworkRoom(int width, int textReserve, int portraitCap) {
    // Never take more than 72%: on very narrow split screens share what remains.
    return Math.max(0, Math.min(portraitCap, Math.min(width * 72 / 100,
        width - Math.min(textReserve, width / 2))));
  }

  static int landscapeArtworkSide(int width, int height) {
    return Math.max(0, Math.min(width, height));
  }

  static int landscapeSceneryWidth(int headerWidth) {
    // Reserve enough of the existing header for the Now Playing / menu caption.
    int room = headerWidth - 144;
    return room >= 68 ? Math.min(128, room) : 0;
  }

  int hubSize() { return Math.min(HUB_TARGET, Math.max(0, wheel - 20)); }

  /** Touches captured by the OK view must never also seed a ring gesture. */
  static boolean ringPoint(float x, float y, int width, int height,
      int hubLeft, int hubTop, int hubRight, int hubBottom) {
    if (width <= 0 || height <= 0 || x >= hubLeft && x < hubRight && y >= hubTop && y < hubBottom)
      return false;
    float dx = x - width / 2f, dy = y - height / 2f;
    float distance = dx * dx + dy * dy, radius = Math.min(width, height) / 2f;
    return distance >= radius * radius * .13f && distance <= radius * radius * 1.13f;
  }

  static boolean surfaceCanScroll(int width, int height) { return height > width; }

  int projectButton(int position) { return (position - turn) & 3; }
  /** The touch targets use the same physical sockets even after device rotation. */
  ButtonBounds button(int socket) {
    int left, top, width;
    switch (socket) {
      case TOP: left = 50; top = 0; width = 52; break;
      case LEFT: left = 12; top = 48; width = 56; break;
      case RIGHT: left = 84; top = 48; width = 56; break;
      default: left = 36; top = 96; width = 80;
    }
    int h = 48;
    switch (turn) {
      case 1: return new ButtonBounds(top, ACTION_WIDTH - left - width, h, width);
      case 2: return new ButtonBounds(ACTION_WIDTH - left - width, ACTION_HEIGHT - top - h, width, h);
      case 3: return new ButtonBounds(ACTION_HEIGHT - top - h, left, h, width);
      default: return new ButtonBounds(left, top, width, h);
    }
  }

  static final class ButtonBounds {
    final int left, top, width, height;

    ButtonBounds(int left, int top, int width, int height) {
      this.left = left;
      this.top = top;
      this.width = width;
      this.height = height;
    }
  }


}
