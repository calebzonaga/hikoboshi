package dev.kotoba.launcher;

import java.util.Collections;
import java.util.List;

final class StatusIndicatorPlacementTest {
  private static StatusIndicatorPlacement.Placement place(int width, int left, int top, int right,
      boolean landscape, int cameraLeft, int cameraRight, StatusIndicatorPlacement.Opening... cuts) {
    return StatusIndicatorPlacement.place(width, left, top, right, landscape, cameraLeft, cameraRight,
        cuts.length == 0 ? Collections.emptyList() : List.of(cuts), 56, 66, 18, 10, 12, 78, 17);
  }

  private static void check(boolean condition, String name) {
    if (!condition) throw new AssertionError(name);
  }

  private static void stableLandscape(int left, int right, int cameraLeft, int cameraRight) {
    StatusIndicatorPlacement.Placement home = landscape(780, left, right, cameraLeft, cameraRight, true, true);
    StatusIndicatorPlacement.Placement away = landscape(780, left, right, cameraLeft, cameraRight, true, false);
    check(home.wifiX == away.wifiX && home.batteryX == away.batteryX && home.batteryWidth == away.batteryWidth
        && home.y == away.y && home.reserveTop == away.reserveTop,
        "Switching landscape tabs does not move either real gauge, even before a companion is bound");
    check(home.wifiX >= left && home.batteryX + home.batteryWidth <= 780 - right,
        "The whole stable cluster still fits between camera and system insets");
    StatusIndicatorPlacement.Placement off = landscape(780, left, right, cameraLeft, cameraRight, false, true);
    check(off.batteryWidth == 66, "Turning off the feature removes its slot");
  }

  private static StatusIndicatorPlacement.Placement landscape(int width, int left, int right,
      int cameraLeft, int cameraRight, boolean enabled, boolean present) {
    boolean reserve = StatusIndicatorPlacement.reserveCompanion(true, enabled, present);
    return StatusIndicatorPlacement.place(width, left, 0, right, true, cameraLeft, cameraRight,
        Collections.emptyList(), 56, reserve ? 108 : 66, 18, 10, 12, 78, 17);
  }

  public static void main(String[] args) {
    StatusIndicatorPlacement.Opening centered = new StatusIndicatorPlacement.Opening(172, 220);
    StatusIndicatorPlacement.Placement p = place(392, 0, 26, 0, false, 0, 0, centered);
    check(p.wifiX + p.wifiWidth == centered.left - 10 && p.batteryX == centered.right + 10
        && p.y == 0 && p.height == 26 && p.reserveTop == 26, "Portrait retains camera flanks");
    p = place(392, 0, 17, 0, false, 0, 0, centered);
    check(p.batteryX == centered.right + 10 && p.reserveTop == 17, "Existing minimum portrait height");
    p = place(840, 24, 0, 8, true, 24, 0);
    check(p.batteryX + p.batteryWidth == 822 && p.y == 0 && p.reserveTop == 18,
        "Left camera makes both gauges upper-right");
    p = place(840, 8, 0, 24, true, 0, 24);
    check(p.wifiX == 18 && p.batteryX == 86 && p.reserveTop == 18,
        "Right camera makes both gauges upper-left");
    p = place(840, 0, 0, 0, true, 0, 24);
    check(p.wifiX == 10 && p.batteryX == 78,
        "Physical right camera still selects left when window already avoids it");
    p = place(840, 4, 0, 28, true, 0, 0);
    check(p.batteryX + p.batteryWidth == 802, "Navigation inset is not a camera");
    p = place(392, 0, 0, 0, false, 0, 0);
    check(p.batteryX + p.batteryWidth == 382 && p.reserveTop == 18
        && p.batteryX - p.wifiX - p.wifiWidth == 12,
        "No-cutout fallback adds separation without reserving more height");
    p = place(392, 0, 25, 0, false, 0, 0, new StatusIndicatorPlacement.Opening(260, 350));
    check(p.wifiX == 10 && p.reserveTop == 25, "Unused opposite corner consumes no extra height");
    p = place(392, 0, 25, 0, false, 0, 0,
        new StatusIndicatorPlacement.Opening(0, 140), new StatusIndicatorPlacement.Opening(260, 392));
    check(p.y == 25 && p.reserveTop == 43, "Obstructed band keeps both gauges below cutout");
    p = place(100, 8, 0, 12, true, 0, 0);
    check(p.wifiX >= 8 && p.wifiX + p.wifiWidth <= p.batteryX
        && p.batteryX + p.batteryWidth <= 88, "Narrow window stays within hard safe bounds");
    p = place(20, 15, 0, 15, true, 0, 0);
    check(p.wifiWidth == 0 && p.batteryWidth == 0 && p.reserveTop == 0,
        "Fully inset window hides zero-width gauges without reserving space");
    StatusIndicatorPlacement.Placement withFlame = StatusIndicatorPlacement.place(
        392, 0, 26, 0, false, 0, 0, List.of(centered), 56, 108, 18, 10, 12, 78, 17);
    int flame = StatusIndicatorPlacement.companionWidth(withFlame.batteryWidth, 37, 5);
    check(flame == 37 && withFlame.batteryWidth - flame - 5 == 66,
        "Practice flame keeps the battery full-width in its notch flank");
    check(withFlame.batteryX == centered.right + 10
        && withFlame.batteryX + withFlame.batteryWidth <= 392,
        "Practice flame and battery share the same safe flank");
    check(StatusIndicatorPlacement.companionWidth(38, 40, 2) == 18,
        "Narrow companion retains at least half for the battery");
    check(StatusIndicatorPlacement.companionWidth(2, 40, 2) == 0,
        "No companion squeezed into a zero-width battery");
    check(StatusIndicatorPlacement.companionWidth(66, 0, 0) == 0,
        "Toggle off leaves the former battery and inset unchanged");
    check(!StatusIndicatorPlacement.reserveCompanion(false, true, false)
        && StatusIndicatorPlacement.reserveCompanion(false, true, true),
        "No change to the portrait companion position");
    StatusIndicatorPlacement.Opening compactCamera = new StatusIndicatorPlacement.Opening(158, 202);
    p = StatusIndicatorPlacement.place(360, 0, 18, 0, false, 0, 0, List.of(compactCamera),
        102, 108, 18, 10, 12, 78, 17);
    int weekdayWidth = StatusIndicatorPlacement.companionWidth(p.wifiWidth, 40, 6);
    check(p.reserveTop == 18 && p.wifiX + p.wifiWidth == 148 && p.batteryX == 212
        && weekdayWidth == 40 && p.wifiWidth - weekdayWidth - 6 == 56,
        "Compact portrait fits the weekday without sacrificing Wi-Fi or status height");
    stableLandscape(96, 0, 96, 0);
    stableLandscape(0, 96, 0, 96);
    stableLandscape(0, 16, 0, 0);
    System.out.println("Status indicator placement and practice flame companion tests passed");
  }
}
