package dev.kotoba.launcher;

/** Responsive layout choices for the fixed Home surface, in configuration dp. */
final class HomeWindowLayout {
  private HomeWindowLayout() {}

  static boolean spread(int width, int height) {
    return width >= 700 || shortWide(width, height);
  }

  static boolean shortWide(int width, int height) {
    return width >= 560 && height > 0 && height < 540;
  }

  // Minimum includes body padding; a regular phone has ample room above the dock.
  static final int PHONE_LANDSCAPE_HOME_MIN = 228;

  static boolean phoneLandscape(boolean rotated, boolean multiWindow, int smallestWidth,
      int width, int height) {
    return rotated && !multiWindow && smallestWidth < 600
        && width > height && width >= 560 && height > 0 && height <= 430;
  }

  /** Home-only safety band: keep controls out of the tall portrait stack. */
  static boolean compactLandscapeHome(boolean rotated, boolean multiWindow, int smallestWidth,
      int width, int height) {
    return rotated && !multiWindow && smallestWidth < 600 && width > height
        && width >= 480 && width < 560 && height > 0 && height <= 430;
  }

  // Measured after system cutout/navigation padding. Leave 244dp for favorites
  // and their pager after the 76dp thumb rail and its 8dp separator.
  static boolean landscapeThumbRail(int actionPaneWidthDp) {
    return actionPaneWidthDp >= 328;
  }

  /** Portion of a physical cutout band still inside this window's horizontal bounds. */
  static int cutoutOverlap(int displayInset, int outsideWindow, int windowWidth) {
    if (displayInset <= 0 || windowWidth <= 0) return 0;
    return Math.min(windowWidth, Math.max(0, displayInset - Math.max(0, outsideWindow)));
  }

  static int reclaimSide(int padded, int physicalBand, int protectedSystem,
      int rowTop, int rowBottom, int lensTop, int lensBottom, int clearance) {
    if (padded <= 0 || physicalBand != padded || protectedSystem >= padded
        || rowTop >= rowBottom || lensTop >= lensBottom) return 0;
    if ((long) rowBottom + clearance > lensTop && (long) rowTop - clearance < lensBottom) return 0;
    return padded - Math.max(0, protectedSystem);
  }

  static int bottomReserve(int bottom, int outsideWindow, boolean keyboard) {
    // An inset already entirely outside the measured window is not reserved twice.
    // A partly fitted band is ambiguous on old devices; don't assume coordinates.
    return !keyboard && outsideWindow >= bottom ? 0 : bottom;
  }

  static boolean compact(int height) {
    return height > 0 && height < 690;
  }

  static int maxHomeWidth(int width, int height) {
    return spread(width, height) ? 860 : 540;
  }
}
