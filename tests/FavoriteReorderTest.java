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
    System.out.println("FavoriteReorderTest: 11 passed");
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
