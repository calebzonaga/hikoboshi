package dev.kotoba.launcher;

import java.util.Arrays;
import java.util.List;

public final class FavoriteUndoTest {
  public static void main(String[] args) {
    FavoriteUndo removal = new FavoriteUndo(entries("a,b,c,d,e"), "c");
    check(removal, "a,b,d,e", "a,b,c,d,e");
    check(removal, "a,b,new,d,e", "a,b,c,new,d,e");
    check(removal, "new,a,b,d,e", "new,a,b,c,d,e");
    check(removal, "a,new,d,e", "a,new,c,d,e");
    check(removal, "a,e,new", "a,c,e,new");
    check(removal, "a,b,new", "a,b,c,new");
    check(removal, "d,e,new", "c,d,e,new");
    check(removal, "d,e,a,b", "c,d,e,a,b");
    check(removal, "new,other", "new,other,c");
    check(removal, "a,c,b,d,e", "a,c,b,d,e");
    check(new FavoriteUndo(entries("a,b"), "a"), "b", "a,b");
    check(new FavoriteUndo(entries("a,b"), "b"), "a", "a,b");
    check(new FavoriteUndo(entries("a"), "a"), "", "a");
    FavoriteUndo absent = new FavoriteUndo(entries("a"), "b");
    if (absent.captured()) throw new AssertionError("Missing shortcut cannot be restored");
    check(absent, "a", "a");
    System.out.println("FavoriteUndoTest: 14 order cases passed");
  }

  private static List<String> entries(String ids) {
    return ids.isEmpty() ? java.util.Collections.emptyList() : Arrays.asList(ids.split(","));
  }

  private static void check(FavoriteUndo undo, String current, String expected) {
    List<String> result = undo.restore(entries(current));
    if (!result.equals(entries(expected))) throw new AssertionError(current + " became " + result);
  }
}
