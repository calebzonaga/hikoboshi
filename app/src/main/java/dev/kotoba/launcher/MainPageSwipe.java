package dev.kotoba.launcher;

/** Direction and page rules for the launcher workspace, independent of Android touch dispatch. */
final class MainPageSwipe {
  enum Axis { UNDECIDED, HORIZONTAL, VERTICAL }

  static final long RETURN_MS = 36L;
  private static final long SWIPE_ENTRY_MS = 46L;
  private static final long TAB_ENTRY_MS = 64L;
  static final int CLAIM_DP = 18, COMMIT_DP = 38;
  private static final String[] TABS = {"vocab", "home", "apps"};

  private MainPageSwipe() {}

  static long entryDurationMs(boolean fromSwipe) {
    return fromSwipe ? SWIPE_ENTRY_MS : TAB_ENTRY_MS;
  }

  static long searchTransitionMs(boolean landscape, boolean entering) {
    return entering ? (landscape ? 64L : 78L) : (landscape ? 56L : 68L);
  }

  static String[] orderedPages() { return TABS.clone(); }

  static int orderOf(String page) {
    for (int i = 0; i < TABS.length; i++) if (TABS[i].equals(page)) return i;
    return -1;
  }

  static boolean isMainPage(String page) {
    return orderOf(page) >= 0;
  }

  /** The landscape gesture begins on the dock's actual navigation region, not the body. */
  static boolean containsTabOrigin(float x, float y, int left, int top, int width, int height) {
    return width > 0 && height > 0 && x >= left && x < (float) left + width
        && y >= top && y < (float) top + height;
  }

  static Axis axis(float dx, float dy, float slop) {
    float x = Math.abs(dx), y = Math.abs(dy);
    if (x >= slop && x >= 1.4f * y) return Axis.HORIZONTAL;
    // If the angle is ambiguous, protect vertical list scrolling before horizontal navigation.
    if (y >= slop && (y >= 1.1f * x || y >= slop * 2f)) return Axis.VERTICAL;
    return Axis.UNDECIDED;
  }

  static boolean qualifies(float dx, float dy, float threshold) {
    return Math.abs(dx) >= threshold && Math.abs(dx) >= 1.4f * Math.abs(dy);
  }

  static float previewOffset(float dx, float limit, boolean hasNeighbor) {
    float amount = hasNeighbor ? Math.min(limit, Math.abs(dx) * .48f)
        : Math.min(limit * .24f, Math.abs(dx) * .16f);
    return Math.copySign(amount, dx);
  }

  /** Blend from the in-flight animation position when the next drag grabs it. */
  static float grabbedPreviewOffset(float dx, float grabbedAt, float grabbedOffset,
      float blendDistance, float limit, boolean hasNeighbor) {
    float normal = previewOffset(dx, limit, hasNeighbor);
    float travel = Math.abs(dx - grabbedAt);
    if (travel >= blendDistance) return normal;
    return grabbedOffset + (normal - grabbedOffset) * (travel / blendDistance);
  }

  /** Once a horizontal drag owns the gesture, the final signed travel decides the page. */
  static String releaseTarget(String page, float dx, float dy, float threshold,
      boolean horizontalDragClaimed) {
    return (horizontalDragClaimed ? Math.abs(dx) >= threshold : qualifies(dx, dy, threshold))
        ? target(page, dx) : null;
  }

  static boolean containsHomeVerticalOrigin(float x, float y, int left, int width, int top,
      int height, int leftInset, int rightInset, int verticalInset) {
    return width > 0 && height > 0 && x > left + leftInset && x < (float) left + width - rightInset
        && y > top + verticalInset && y < (float) top + height - verticalInset;
  }

  /** Extra portrait origin above the dock, clipped to hardware-safe app coordinates. */
  static boolean containsLowerPlayerOrigin(float x, float y, int left, int width, int top,
      int height, int leftInset, int rightInset, int originalInset, int safeBottom) {
    if (originalInset <= 0 || height <= 0 || width <= 0) return false;
    int bandStart = top + Math.max(0, height - originalInset);
    int bandBottom = Math.min(top + height, safeBottom);
    return x > left + leftInset && x < (float) left + width - rightInset
        && y >= bandStart && y < bandBottom;
  }

  static int playerSwipeTravel(boolean landscape, boolean dismiss) {
    return landscape ? (dismiss ? 20 : 32) : (dismiss ? 26 : 48);
  }

  static int playerOriginInset(int height, int compactMinimum, int normalMinimum, boolean landscape) {
    return Math.max(landscape ? compactMinimum : normalMinimum,
        Math.round(height * (landscape ? .06f : .10f)));
  }

  static boolean containsSafePlayerOrigin(float x, float y, int left, int top, int width,
      int height, int safeLeft, int safeTop, int safeRight, int safeBottom) {
    return containsTabOrigin(x, y, left + safeLeft, top + safeTop,
        width - safeLeft - safeRight, height - safeTop - safeBottom);
  }

  /** Only unused space above the display: never the adjacent wheel or menu rows. */
  static boolean containsPlayerDisplayGap(float x, float y, int displayLeft, int displayWidth,
      int safeTop, int displayTop) {
    return containsTabOrigin(x, y, displayLeft, safeTop, displayWidth, displayTop - safeTop);
  }

  static boolean qualifiesHomeVertical(float dx, float dy, float threshold, boolean downward) {
    float travel = downward ? dy : -dy;
    return travel >= threshold && travel > 1.5f * Math.abs(dx);
  }

  static boolean isUpwardSearchSwipe(float dx, float dy, float threshold) {
    return -dy >= threshold && -dy >= 1.4f * Math.abs(dx);
  }

  static String target(String page, float dx) {
    int from = orderOf(page);
    if (from < 0 || dx == 0) return null;
    // A leftward gesture reveals the page on the right.
    int to = from + (dx < 0 ? 1 : -1);
    return to >= 0 && to < TABS.length ? TABS[to] : null;
  }
}
