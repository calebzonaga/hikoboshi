package dev.kotoba.launcher;

import java.util.List;

/** Physical screen geometry for two small status gauges, independent of page and theme. */
final class StatusIndicatorPlacement {
  static final class Opening {
    final int left, right;
    Opening(int left, int right) { this.left = left; this.right = right; }
  }

  static final class Placement {
    final int wifiX, wifiWidth, batteryX, batteryWidth, y, height, reserveTop;
    Placement(int wifiX, int wifiWidth, int batteryX, int batteryWidth,
        int y, int height, int reserveTop) {
      this.wifiX = wifiX;
      this.wifiWidth = wifiWidth;
      this.batteryX = batteryX;
      this.batteryWidth = batteryWidth;
      this.y = y;
      this.height = height;
      this.reserveTop = reserveTop;
    }
  }

  static Placement place(int width, int leftInset, int topInset, int rightInset,
      boolean landscape, int cameraLeft, int cameraRight, List<Opening> openings,
      int wifiWidth, int batteryWidth, int height, int margin, int gap, int flankRoom, int flankHeight) {
    int left = Math.min(width, Math.max(0, leftInset));
    int right = Math.max(left, Math.min(width, width - Math.max(0, rightInset)));
    if (!landscape && topInset >= flankHeight && openings.size() == 1) {
      Opening camera = openings.get(0);
      if (camera.left - left >= Math.max(flankRoom, wifiWidth + margin)
          && right - camera.right >= Math.max(flankRoom, batteryWidth + margin))
        return new Placement(camera.left - margin - wifiWidth, wifiWidth,
            camera.right + margin, batteryWidth, 0, topInset, topInset);
    }

    int available = right - left;
    int edge = Math.min(margin, available / 4);
    gap = Math.min(gap, available / 8);
    int gaugeRoom = Math.max(0, available - edge - gap);
    if (wifiWidth + batteryWidth > gaugeRoom) {
      wifiWidth = Math.min(wifiWidth, gaugeRoom / 2);
      batteryWidth = Math.min(batteryWidth, gaugeRoom - wifiWidth);
    }
    int pairWidth = wifiWidth + gap + batteryWidth;
    if (wifiWidth == 0 && batteryWidth == 0) return new Placement(left, 0, left, 0, 0, 0, topInset);
    boolean leading = landscape && cameraRight > cameraLeft;
    if (landscape && cameraLeft == cameraRight && !openings.isEmpty()) {
      Opening camera = openings.get(0);
      leading = camera.left + camera.right > width;
    }
    int x = leading ? left + edge : right - edge - pairWidth;
    boolean blocked = topInset > 0 && (openings.isEmpty() || intersects(openings, x, x + pairWidth));
    // If the preferred corner is obstructed by a top camera, try the opposite end
    // before adding any height to the workspace's existing safe inset.
    if (blocked && !openings.isEmpty()) {
      int alternate = leading ? right - edge - pairWidth : left + edge;
      if (!intersects(openings, alternate, alternate + pairWidth)) {
        x = alternate;
        blocked = false;
      }
    }
    int y = blocked ? topInset : 0;
    return new Placement(x, wifiWidth, x + wifiWidth + gap, batteryWidth,
        y, height, Math.max(topInset, y + height));
  }

  /** Keep both gauges anchored when swiping landscape tabs or rebuilding the flame view. */
  static boolean reserveCompanion(boolean landscape, boolean enabled, boolean companionPresent) {
    return landscape ? enabled : companionPresent;
  }

  /** Leaves at least half the shared space for the battery when the window is narrow. */
  static int companionWidth(int reserved, int requested, int gap) {
    return Math.min(Math.max(0, requested), Math.max(0, reserved - Math.max(0, gap)) / 2);
  }

  private static boolean intersects(List<Opening> openings, int left, int right) {
    for (Opening camera : openings) if (left < camera.right && right > camera.left) return true;
    return false;
  }

  private StatusIndicatorPlacement() {}
}
