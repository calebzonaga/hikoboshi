package dev.kotoba.launcher;

import java.util.Map;

public class DrawerViewportTest {
  public static void main(String[] args) {
    DrawerViewport<String> anchor = new DrawerViewport<>(205, 140, null);
    anchor.addUnchangedRow("above", 151, 204);
    // A reordered row is not registered. Anchor to a still-visible, unchanged neighbor.
    anchor.addUnchangedRow("partial", 201, 254);
    anchor.addUnchangedRow("next", 255, 308);
    anchor.addUnchangedRow("below", 345, 398);
    check(anchor.restoredScrollY(id -> Map.of("partial", 250, "next", 305).getOrDefault(id, -1))
        == 254, "Preserve clipped portion of first visible row");
    check(anchor.restoredScrollY(id -> id.equals("next") ? 343 : -1) == 293,
        "Use visible unaffected fallback if the first row is gone");
    check(anchor.restoredScrollY(id -> id.equals("above") || id.equals("below") ? 610 : -1)
        == 205, "Invisible or removed neighbors fall back to prior absolute scroll");
    check(anchor.restoredScrollY(id -> id.equals("next") ? 20 : -1) == 0, "Clamp at top");
    DrawerViewport<String> paired = new DrawerViewport<>(205, 100, null);
    paired.addUnchangedRow("left", 201, 254);
    paired.addUnchangedRow("right", 201, 254);
    paired.addUnchangedRow("next", 255, 307);
    check(paired.restoredScrollY(id -> Map.of("left", 250, "right", 310).getOrDefault(id, -1))
        == 254, "First visible tile anchors even when the two members land in separate rows");
    check(paired.restoredScrollY(id -> id.equals("right") ? 300 : -1) == 304,
        "Visible pair companion is the backup if first tile disappears");
    check(paired.restoredScrollY(id -> -1, 171) == 171,
        "No surviving app anchors falls back to remembered section position");
    System.out.println("DrawerViewportTest: passed");
  }

  private static void check(boolean condition, String label) {
    if (!condition) throw new AssertionError(label);
  }
}
