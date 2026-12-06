package dev.kotoba.launcher;

import java.util.List;
import java.util.Set;

final class FavoriteGridSlotsTest {
  public static void main(String[] args) {
    List<String> pins = List.of("as/book", "bs/camera", "cs/missing");
    Set<String> available = Set.of("as/book", "bs/camera");
    List<String> old = FavoriteGridSlots.positions("as/book\nbs/camera\ncs/missing", pins);
    eq(pins, old); // Legacy placements remain packed and ordered, including unavailable pins.
    List<String> moved = FavoriteGridSlots.snap(old, "as/book", 5, 6, available);
    eq(List.of("", "bs/camera", "cs/missing", "", "", "as/book"), moved);
    String durable = FavoriteGridSlots.encode(moved);
    eq(moved, FavoriteGridSlots.positions(durable,
        List.of("bs/camera", "cs/missing", "as/book"))); // Restart, no orientation baked in.
    eq(List.of("bs/camera", "", "cs/missing", "", "", "as/book"),
        FavoriteGridSlots.snap(moved, "bs/camera", 0, 6, available));
    eq(List.of("", "as/book", "cs/missing", "", "", "bs/camera"),
        FavoriteGridSlots.snap(moved, "as/book", 1, 6, available));
    if (FavoriteGridSlots.snap(moved, "as/book", 2, 6, available) != null
        || FavoriteGridSlots.snap(moved, "as/book", 6, 6, available) != null)
      throw new AssertionError("Reserved or out-of-bounds drop");
    eq(List.of("", "", "cs/missing", "", "", "as/book"),
        FavoriteGridSlots.positions(durable, List.of("cs/missing", "as/book")));
    eq(List.of("ds/new", "bs/camera", "cs/missing", "", "", "as/book"),
        FavoriteGridSlots.positions(durable, List.of("bs/camera", "cs/missing", "as/book", "ds/new")));
    eq(List.of("", "as/book", "cs/missing", "", "", "bs/camera"),
        FavoriteGridSlots.reorderVisible(moved, List.of("as/book", "bs/camera")));
    eq(List.of("as/book", "", "bs/camera"),
        FavoriteGridSlots.positions("@grid-v1\nas/book\nas/book\nbs/camera", List.of("as/book", "bs/camera")));
    if (FavoriteGridSlots.adjacent(5, 0, 6, 3, 1, 0) != -1
        || FavoriteGridSlots.adjacent(5, 0, 6, 3, 0, -1) != 2
        || FavoriteGridSlots.adjacent(6, 6, 12, 3, -1, 0) != -1
        || FavoriteGridSlots.adjacent(6, 6, 12, 3, 1, 0) != 7
        || FavoriteGridSlots.adjacent(6, 6, 8, 3, -1, 0) != -1
        || FavoriteGridSlots.adjacent(6, 6, 8, 3, 1, 0) != 7
        || FavoriteGridSlots.adjacent(7, 6, 8, 3, 1, 0) != -1)
      throw new AssertionError("Accessible cell movements may not wrap rows or change pages");
    List<String> ten = List.of("a", "b", "c", "d", "e", "f", "g", "h", "i", "j");
    eq(ten, FavoriteGridSlots.gridPositions(String.join("\n", ten), ten));
    List<String> recovered = FavoriteGridSlots.gridPositions(
        "@grid-v1\na\nb\n\nd\ne\nf\ng\nh\ni\nj", List.of("a", "b", "d", "e", "f", "g", "h", "i", "j"));
    eq(List.of("a", "b", "i", "d", "e", "f", "g", "h", "", "j"), recovered);
    if (FavoriteGridSlots.overflowCount(recovered) != 1
        || FavoriteGridSlots.stepOccupied(recovered, "h", 1, Set.copyOf(ten)) != -1
        || FavoriteGridSlots.stepOccupied(recovered, "f", -1, Set.of("d", "f")) != 3
        || FavoriteGridSlots.snap(recovered, "a", 8, 10, Set.copyOf(ten)) != null
        || FavoriteGridSlots.snap(recovered, "j", 0, 10, Set.copyOf(ten)) != null)
      throw new AssertionError("Grid cap preserves but does not drag into overflow");
    System.out.println("FavoriteGridSlotsTest: migration, fixed cells, swap, add/remove, reserved positions");
  }

  private static void eq(List<String> expected, List<String> result) {
    if (!expected.equals(result)) throw new AssertionError("Expected " + expected + " but got " + result);
  }
}
