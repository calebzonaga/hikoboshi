package dev.kotoba.launcher;

public final class ShortcutLandscapeLayoutTest {
  public static void main(String[] args) {
    for (String route : new String[] {"homeEditor", "dictionary", "library", "book", "story", "reader", "notes"}) {
      check(ShortcutLandscapeLayout.useSplit(route, true, 780, 96), route + " on a notched phone");
      check(!ShortcutLandscapeLayout.useSplit(route, false, 780, 0), route + " portrait");
      check(!ShortcutLandscapeLayout.useSplit(route, true, 570, 96), route + " cramped safe width");
      int controls = Math.round((500 - 24) * ShortcutLandscapeLayout.controlWeight(route));
      check(controls >= 155 && 500 - 24 - controls - 46 >= 240, route + " has two usable lanes");
    }
    for (String route : new String[] {"home", "search", "apps", "vocab", "settings"})
      check(!ShortcutLandscapeLayout.useSplit(route, true, 780, 0), route + " stays on its own layout");
    check(ShortcutLandscapeLayout.studyPairs(true, 680, 1f), "study dialogue fits two columns");
    check(!ShortcutLandscapeLayout.studyPairs(false, 680, 1f), "no portrait dialogue change");
    check(!ShortcutLandscapeLayout.studyPairs(true, 680, 1.3f), "large-text study choices retain full width");
    System.out.println("Shortcut landscape routing and minimum safe widths passed.");
  }

  private static void check(boolean value, String description) {
    if (!value) throw new AssertionError(description);
  }
}
