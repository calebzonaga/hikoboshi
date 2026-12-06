package dev.kotoba.launcher;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class FavoriteReorderTest {
  public static void main(String[] args) {
    List<String> pins = Arrays.asList("default-camera", "custom-notes", "default-settings",
        "custom-study", "default-phone");
    check(pins, 1, 3, false, "default-camera,default-settings,custom-notes,custom-study,default-phone");
    check(pins, 1, 3, true, "default-camera,default-settings,custom-study,custom-notes,default-phone");
    check(pins, 4, 0, false, "default-phone,default-camera,custom-notes,default-settings,custom-study");
    check(pins, 0, 4, true, "custom-notes,default-settings,custom-study,default-phone,default-camera");
    check(pins, 3, 1, false, "default-camera,custom-study,custom-notes,default-settings,default-phone");
    check(pins, 3, 1, true, "default-camera,custom-notes,custom-study,default-settings,default-phone");
    reject(5, 1, 2, false);
    reject(5, 2, 1, true);
    reject(5, 2, 2, true);
    reject(5, -1, 2, true);
    reject(5, 1, 5, false);
    for (int source = 0; source < pins.size(); source++)
      for (int target = 0; target < pins.size(); target++)
        if (FavoriteReorder.dropIndex(pins.size(), source, target) != (source == target ? -1 : target))
          throw new AssertionError("Inline drop must take the occupied tile's old position");
    if (FavoriteReorder.dropIndex(3, -1, 2) != -1 || FavoriteReorder.dropIndex(3, 1, 3) != -1)
      throw new AssertionError("No source or no occupied drop target");
    List<String> reordered = new ArrayList<>(Arrays.asList("camera", "contacts", "calendar"));
    int move = FavoriteReorder.dropIndex(reordered.size(), 2, 0);
    reordered.add(move, reordered.remove(2));
    if (!FavoriteSlots.replaceVisible(Arrays.asList("camera", "disabled", "contacts", "calendar"), reordered)
        .equals(Arrays.asList("calendar", "disabled", "camera", "contacts")))
      throw new AssertionError("Reorder must retain unavailable favorite slots");
    if (FavoriteReorder.crossedGripSlop(4, 4, 12)
        || !FavoriteReorder.crossedGripSlop(12, 0, 12)
        || !FavoriteReorder.crossedGripSlop(0, -12, 12)
        || !FavoriteReorder.crossedGripSlop(9, 9, 12))
      throw new AssertionError("Grip movement should be deliberate and work on any grid axis");
    System.out.println("Favorite reorder: occupied drops, both axes, and unavailable slot retention passed");
  }

  private static void check(List<String> pins, int from, int target, boolean after, String expected) {
    ArrayList<String> actual = new ArrayList<>(pins);
    int index = FavoriteReorder.insertionIndex(actual.size(), from, target, after);
    actual.add(index, actual.remove(from));
    if (!String.join(",", actual).equals(expected)) throw new AssertionError(actual);
  }

  private static void reject(int size, int from, int target, boolean after) {
    if (FavoriteReorder.insertionIndex(size, from, target, after) != -1)
      throw new AssertionError("Invalid or unchanged move should be ignored");
  }
}
