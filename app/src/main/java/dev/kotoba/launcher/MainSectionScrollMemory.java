package dev.kotoba.launcher;

/** Activity-session positions for scrollable main sections. */
final class MainSectionScrollMemory {
  private Position apps, allWords, reviewWords;

  static boolean canCarryPending(boolean sameSection, boolean pendingView, boolean uninterrupted,
      int currentY) {
    return sameSection && pendingView && uninterrupted && currentY == 0;
  }

  static final class Position {
    final int y;
    final String section;
    final boolean railPinned;
    private final int sectionOffset;

    Position(int y, String section, int oldSectionTop, boolean railPinned) {
      this.y = y;
      this.section = section;
      this.sectionOffset = y - oldSectionTop;
      this.railPinned = railPinned;
    }

    int restoredY(int sectionTop) {
      return y > 0 && section != null && sectionTop >= 0 ? Math.max(0, sectionTop + sectionOffset) : y;
    }
  }

  /** A single in-activity return route, independent from tab-swipe positions. */
  static final class WordToolReturn {
    private final String tool;
    final Position position;

    private WordToolReturn(String tool, Position position) {
      this.tool = tool;
      this.position = position;
    }

    static WordToolReturn capture(String origin, String tool, Position position) {
      if (!"vocab".equals(origin) || (!"reader".equals(tool) && !"dictionary".equals(tool))) return null;
      return new WordToolReturn(tool, position);
    }

    boolean matches(String activeTool) { return tool.equals(activeTool); }
  }

  void remember(String page, boolean review, Position position) {
    if ("apps".equals(page)) apps = position;
    else if ("vocab".equals(page)) {
      if (review) reviewWords = position;
      else allWords = position;
    }
  }

  Position recall(String page, boolean review) {
    if ("apps".equals(page)) return apps;
    if ("vocab".equals(page)) return review ? reviewWords : allWords;
    return null;
  }
}
