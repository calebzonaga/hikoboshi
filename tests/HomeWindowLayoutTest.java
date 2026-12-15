package dev.kotoba.launcher;

public final class HomeWindowLayoutTest {
  public static void main(String[] args) {
    check(HomeWindowLayout.compact(568) && !HomeWindowLayout.spread(320, 568), "compact phone");
    check(!HomeWindowLayout.compact(780) && !HomeWindowLayout.spread(360, 780), "A16");
    check(!HomeWindowLayout.spread(412, 915), "tall phone");
    check(HomeWindowLayout.spread(640, 360) && HomeWindowLayout.shortWide(640, 360), "landscape");
    check(HomeWindowLayout.spread(800, 1100) && !HomeWindowLayout.shortWide(800, 1100), "large tablet");
    check(!HomeWindowLayout.spread(500, 450) && !HomeWindowLayout.shortWide(500, 450), "narrow split");
    check(HomeWindowLayout.phoneLandscape(true, false, 360, 640, 360), "rotated phone console");
    check(HomeWindowLayout.phoneLandscape(true, false, 412, 915, 412), "tall phone rotated");
    check(!HomeWindowLayout.phoneLandscape(false, false, 360, 640, 360), "short-wide portrait configuration");
    check(!HomeWindowLayout.phoneLandscape(true, false, 600, 1024, 600), "landscape tablet stays on existing spread");
    check(!HomeWindowLayout.phoneLandscape(true, false, 310, 520, 310), "narrow split stays on existing layout");
    check(!HomeWindowLayout.phoneLandscape(true, true, 360, 640, 360), "wide split stays on existing layout");
    check(!HomeWindowLayout.phoneLandscape(true, false, 600, 800, 410), "short tablet window keeps the spread");
    check(HomeWindowLayout.compactLandscapeHome(true, false, 320, 520, 296),
        "observed compact landscape with fitted navigation insets");
    check(HomeWindowLayout.compactLandscapeHome(true, false, 390, 559, 400),
        "last width before ordinary landscape console");
    check(!HomeWindowLayout.compactLandscapeHome(true, false, 320, 560, 296),
        "ordinary landscape console is unchanged");
    check(!HomeWindowLayout.compactLandscapeHome(false, false, 320, 520, 296),
        "portrait uses existing layout");
    check(!HomeWindowLayout.compactLandscapeHome(true, true, 320, 520, 296),
        "multitasking layout is unchanged");
    check(!HomeWindowLayout.compactLandscapeHome(true, false, 600, 520, 296),
        "tablet geometry is unchanged");
    check(!HomeWindowLayout.compactLandscapeHome(true, false, 320, 479, 296),
        "extremely narrow layout is out of this fix's scope");
    check(!HomeWindowLayout.landscapeThumbRail(327), "narrow safe pane retains bottom utilities");
    check(HomeWindowLayout.landscapeThumbRail(328), "wide safe pane reserves usable favorites and rail");
    check(HomeWindowLayout.cutoutOverlap(96, 0, 780) == 96, "full window preserves either notch side");
    check(HomeWindowLayout.cutoutOverlap(96, 40, 740) == 56, "only the part inside a pre-inset window");
    check(HomeWindowLayout.cutoutOverlap(96, 96, 684) == 0, "system-fitted window gets no second inset");
    check(HomeWindowLayout.cutoutOverlap(96, 120, 660) == 0, "window is already clear of notch");
    check(HomeWindowLayout.cutoutOverlap(0, 0, 780) == 0, "no physical cutout adds no padding");
    check(HomeWindowLayout.reclaimSide(96, 96, 20, 8, 142, 160, 201, 6) == 76,
        "left clock safely above lens retains the gesture margin");
    check(HomeWindowLayout.reclaimSide(96, 96, 28, 221, 349, 160, 201, 6) == 68,
        "mirrored right dock below the same lens retains system padding");
    check(HomeWindowLayout.reclaimSide(96, 96, 20, 139, 157, 160, 201, 6) == 0,
        "nearby row remains protected even if it barely clears the lens");
    check(HomeWindowLayout.reclaimSide(96, 96, 20, 171, 229, 160, 201, 6) == 0,
        "row aligned with the cutout cannot reclaim");
    check(HomeWindowLayout.reclaimSide(96, 96, 20, 220, 250, 0, 0, 6) == 0,
        "missing lens geometry stays padded");
    check(HomeWindowLayout.reclaimSide(100, 96, 24, 220, 250, 160, 201, 6) == 0,
        "excess window inset may be system navigation and is never reclaimed");
    check(HomeWindowLayout.reclaimSide(24, 24, 24, 220, 250, 160, 201, 6) == 0,
        "narrow side band fully needed by system gestures");
    check(HomeWindowLayout.bottomReserve(24, 24, false) == 0, "fully pre-inset OS band not counted twice");
    check(HomeWindowLayout.bottomReserve(24, 12, false) == 24, "partial or ambiguous navigation band protected");
    check(HomeWindowLayout.bottomReserve(24, 0, false) == 24, "full-screen dock stays above home gesture bar");
    check(HomeWindowLayout.bottomReserve(160, 180, true) == 160, "keyboard padding is never reclaimed");
    check(HomeWindowLayout.PHONE_LANDSCAPE_HOME_MIN <= 360 - 86 - 24 - 3,
        "standard landscape fits above 86dp dock, navigation and root padding");
    check(HomeWindowLayout.PHONE_LANDSCAPE_HOME_MIN >= 98 + 48 + 53 + 12 + 10,
        "short-window viewport keeps every scene card and its gutters");
    check(HomeWindowLayout.maxHomeWidth(800, 1100) > HomeWindowLayout.maxHomeWidth(600, 960),
        "spread retains more of the measured width");
  }

  private static void check(boolean value, String label) {
    if (!value) throw new AssertionError(label);
  }
}
