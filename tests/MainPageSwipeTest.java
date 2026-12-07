package dev.kotoba.launcher;

public class MainPageSwipeTest {
  public static void main(String[] args) {
    verifyPlayerGestures();
    check(MainPageSwipe.isMainPage("home") && MainPageSwipe.isMainPage("vocab")
        && MainPageSwipe.isMainPage("apps"), "Only the three primary tabs participate");
    check(!MainPageSwipe.isMainPage("settings") && !MainPageSwipe.isMainPage("dictionary")
        && !MainPageSwipe.isMainPage("search"), "Secondary pages stay untouched");
    check(java.util.Arrays.equals(MainPageSwipe.orderedPages(), new String[] {"vocab", "home", "apps"}),
        "Order is Words, Home, Apps");
    check("apps".equals(MainPageSwipe.target("home", -100)), "Swipe left from center to Apps");
    check("vocab".equals(MainPageSwipe.target("home", 100)), "Swipe right from center to Words");
    check("home".equals(MainPageSwipe.target("apps", 100)), "Swipe right from Apps to center");
    check("home".equals(MainPageSwipe.target("vocab", -100)), "Swipe left from Words to center");
    check(MainPageSwipe.target("vocab", 100) == null && MainPageSwipe.target("apps", -100) == null,
        "No wraparound");
    check(MainPageSwipe.containsTabOrigin(481, 312, 420, 294, 280, 48),
        "Landscape swipe begins over the visible navigation tabs");
    check(!MainPageSwipe.containsTabOrigin(310, 312, 420, 294, 280, 48),
        "Adjacent playback and scrubber do not start a section swipe");
    check(!MainPageSwipe.containsTabOrigin(481, 293, 420, 294, 280, 48),
        "Workspace above the dock does not start a landscape section swipe");
    check(!MainPageSwipe.containsTabOrigin(700, 312, 420, 294, 280, 48)
        && !MainPageSwipe.containsTabOrigin(481, 342, 420, 294, 280, 48)
        && !MainPageSwipe.containsTabOrigin(420, 294, 420, 294, 0, 48),
        "Use half-open measured bounds, not the system edge or an unlaid-out dock");
    check(MainPageSwipe.axis(13, 4, 18) == MainPageSwipe.Axis.UNDECIDED, "Small movement");
    check(MainPageSwipe.axis(-42, 5, 18) == MainPageSwipe.Axis.HORIZONTAL, "Clear horizontal");
    check(MainPageSwipe.axis(19, -42, 18) == MainPageSwipe.Axis.VERTICAL, "Clear vertical");
    check(MainPageSwipe.axis(40, 37, 18) == MainPageSwipe.Axis.VERTICAL, "Protect a diagonal scroll");
    check(!MainPageSwipe.qualifies(64, 5, 72), "Swipe distance threshold");
    check(!MainPageSwipe.qualifies(83, 72, 72), "Do not switch on a diagonal");
    check(MainPageSwipe.qualifies(-90, 24, 72), "A clear left swipe qualifies");
    check(MainPageSwipe.qualifies(90, -24, 72), "A clear right swipe qualifies");
    check(MainPageSwipe.containsHomeVerticalOrigin(180, 350, 0, 360, 30, 650, 28, 28, 65),
        "Player and Search both start in the center workspace");
    check(!MainPageSwipe.containsHomeVerticalOrigin(180, 705, 0, 360, 30, 650, 28, 28, 65),
        "Media dock sits outside the center gesture");
    check(!MainPageSwipe.containsHomeVerticalOrigin(25, 350, 0, 360, 30, 650, 28, 28, 65),
        "Respect the Android back edge");
    check(MainPageSwipe.containsHomeVerticalOrigin(390, 152, 8, 740, 16, 268, 32, 30, 27),
        "Center swipe works in the wide workspace");
    check(MainPageSwipe.qualifiesHomeVertical(17, -70, 48, false), "Up opens Player");
    check(MainPageSwipe.qualifiesHomeVertical(17, 91, 86, true), "Down opens Search");
    check(!MainPageSwipe.qualifiesHomeVertical(3, -110, 86, true)
        && !MainPageSwipe.qualifiesHomeVertical(3, 110, 48, false), "Opposite directions never open");
    check(!MainPageSwipe.qualifiesHomeVertical(51, -73, 48, false), "Diagonal favors no open");
    check(MainPageSwipe.isUpwardSearchSwipe(8, -32, 28), "Short upward search header drag");
    check(!MainPageSwipe.isUpwardSearchSwipe(8, -32, 72), "Longer search workspace threshold");
    check(MainPageSwipe.isUpwardSearchSwipe(-18, -85, 72), "Clear upward workspace drag");
    check(!MainPageSwipe.isUpwardSearchSwipe(3, 80, 28), "Downward drag never dismisses search");
    check(!MainPageSwipe.isUpwardSearchSwipe(48, -50, 28), "Diagonal does not dismiss search");
    check(MainPageSwipe.previewOffset(-45, 40, true) < 0, "Drag follows finger left");
    check(MainPageSwipe.previewOffset(45, 40, true) > 0, "Drag follows finger right");
    check(MainPageSwipe.previewOffset(-900, 40, true) == -40, "Incoming drag clamps");
    check(Math.abs(MainPageSwipe.previewOffset(90, 40, false))
        < MainPageSwipe.previewOffset(90, 40, true), "Resist rubber-band at the page edge");
    check(MainPageSwipe.grabbedPreviewOffset(23, 23, -8, 22, 40, true) == -8,
        "Rapid reversal starts at the current animated offset without snapping");
    check(MainPageSwipe.grabbedPreviewOffset(45, 23, -8, 22, 40, true)
        == MainPageSwipe.previewOffset(45, 40, true), "Drag takes over smoothly");
    check(MainPageSwipe.grabbedPreviewOffset(-60, -23, 7, 22, 40, false)
        == MainPageSwipe.previewOffset(-60, 40, false), "Takeover preserves edge resistance");
    check("apps".equals(MainPageSwipe.releaseTarget("home", -55, 65, 48, true)),
        "Late vertical drift does not undo a claimed horizontal gesture");
    check(MainPageSwipe.releaseTarget("home", -55, 65, 48, false) == null,
        "A diagonal not previously claimed is not a section swipe");
    check("vocab".equals(MainPageSwipe.releaseTarget("home", 55, -65, 48, true)),
        "A claimed gesture can reverse across its starting point");
    check(MainPageSwipe.releaseTarget("home", 22, 0, 48, true) == null,
        "A reversal settling near the start cancels instead of switching");
    check(MainPageSwipe.releaseTarget("apps", -55, 0, 48, true) == null,
        "A claimed drag beyond the outer page does not wrap");
    check(MainPageSwipe.entryDurationMs(true) == 46L, "Swipe settles faster");
    check(MainPageSwipe.entryDurationMs(false) == 64L, "Tap settles in nearly half the previous time");
    check(MainPageSwipe.RETURN_MS == 36L, "Short drag returns promptly");
    check(MainPageSwipe.qualifies(-18, 10, MainPageSwipe.CLAIM_DP)
        && !MainPageSwipe.qualifies(-18, 14, MainPageSwipe.CLAIM_DP),
        "Prompt feedback still requires a clean horizontal drag");
    check("apps".equals(MainPageSwipe.releaseTarget("home", -38, 0, MainPageSwipe.COMMIT_DP, true))
        && MainPageSwipe.releaseTarget("home", -37, 0, MainPageSwipe.COMMIT_DP, true) == null,
        "A compact swipe commits, but a shorter drag still snaps back");
    check(MainPageSwipe.searchTransitionMs(false, true) == 78L
        && MainPageSwipe.searchTransitionMs(true, true) == 64L
        && MainPageSwipe.searchTransitionMs(false, false) == 68L
        && MainPageSwipe.searchTransitionMs(true, false) == 56L, "Search transitions stay quick");
    if (!MainPageSwipe.containsLowerPlayerOrigin(180, 548, 0, 360, 21, 580, 28, 28, 58, 593)
        || MainPageSwipe.containsLowerPlayerOrigin(180, 541, 0, 360, 21, 580, 28, 28, 58, 593)
        || MainPageSwipe.containsLowerPlayerOrigin(180, 593, 0, 360, 21, 580, 28, 28, 58, 593)
        || MainPageSwipe.containsLowerPlayerOrigin(27, 548, 0, 360, 21, 580, 28, 28, 58, 593)
        || MainPageSwipe.containsLowerPlayerOrigin(180, 601, 0, 360, 21, 580, 28, 28, 58, 700))
      throw new AssertionError("Portrait MP3 lower origin must leave the OS area, dock, and left edge alone");
    System.out.println("MainPageSwipeTest: passed");
  }

  private static void check(boolean condition, String label) {
    if (!condition) throw new AssertionError(label);
  }
  private static void verifyPlayerGestures() {
    int open = MainPageSwipe.playerSwipeTravel(true, false);
    int dismiss = MainPageSwipe.playerSwipeTravel(true, true);
    if (open != 32 || dismiss != 20 || MainPageSwipe.playerSwipeTravel(false, false) != 48
        || MainPageSwipe.playerSwipeTravel(false, true) != 26)
      throw new AssertionError("Incorrect player travel thresholds");
    if (!MainPageSwipe.qualifiesHomeVertical(5, -32, open, false)
        || MainPageSwipe.qualifiesHomeVertical(25, -32, open, false)
        || MainPageSwipe.qualifiesHomeVertical(5, 32, open, false)
        || !MainPageSwipe.qualifiesHomeVertical(0, 20, dismiss, true)
        || MainPageSwipe.qualifiesHomeVertical(0, 19, dismiss, true)
        || MainPageSwipe.qualifiesHomeVertical(15, 20, dismiss, true))
      throw new AssertionError("Player gestures lost strict direction/axis qualification");
    if (MainPageSwipe.playerOriginInset(300, 9, 15, true) != 18
        || MainPageSwipe.playerOriginInset(300, 9, 15, false) != 30
        || MainPageSwipe.playerOriginInset(80, 9, 15, true) != 9)
      throw new AssertionError("Incorrect Home origin margins");
    if (!MainPageSwipe.containsSafePlayerOrigin(28, 110, 0, 0, 720, 360, 24, 22, 28, 20)
        || !MainPageSwipe.containsSafePlayerOrigin(680, 250, 0, 0, 720, 360, 24, 22, 28, 20)
        || !MainPageSwipe.containsSafePlayerOrigin(370, 300, 0, 0, 720, 360, 24, 22, 28, 20)
        || MainPageSwipe.containsSafePlayerOrigin(22, 110, 0, 0, 720, 360, 24, 22, 28, 20)
        || MainPageSwipe.containsSafePlayerOrigin(699, 110, 0, 0, 720, 360, 24, 22, 28, 20)
        || MainPageSwipe.containsSafePlayerOrigin(370, 341, 0, 0, 720, 360, 24, 22, 28, 20))
      throw new AssertionError("Landscape dismissal missed a bezel or entered a system inset");
    if (!MainPageSwipe.containsPlayerDisplayGap(140, 28, 100, 320, 16, 48)
        || MainPageSwipe.containsPlayerDisplayGap(421, 28, 100, 320, 16, 48)
        || MainPageSwipe.containsPlayerDisplayGap(140, 48, 100, 320, 16, 48)
        || MainPageSwipe.containsPlayerDisplayGap(140, 15, 100, 320, 16, 48))
      throw new AssertionError("Dismiss gap crossed into wheel, display, or system inset");
  }
}
