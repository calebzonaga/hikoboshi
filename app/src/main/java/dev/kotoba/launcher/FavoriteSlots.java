package dev.kotoba.launcher;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** A saved order can remember slots for components not present in the visible catalog. */
final class FavoriteSlots {
  private FavoriteSlots() {}

  enum EmptyTray { EMPTY, UNAVAILABLE, LOADING, UNVERIFIED }

  static EmptyTray emptyTray(boolean hasSavedPins, boolean verified, boolean failed) {
    if (!verified) return failed ? EmptyTray.UNVERIFIED : EmptyTray.LOADING;
    return hasSavedPins ? EmptyTray.UNAVAILABLE : EmptyTray.EMPTY;
  }

  static List<String> replaceVisible(List<String> saved, List<String> visible) {
    Set<String> live = new LinkedHashSet<>(visible);
    Iterator<String> replacements = live.iterator();
    Set<String> seen = new HashSet<>();
    List<String> result = new ArrayList<>();
    for (String id : saved) {
      if (id.isEmpty() || !seen.add(id)) continue;
      if (!live.contains(id)) result.add(id);
      else if (replacements.hasNext()) result.add(replacements.next());
    }
    while (replacements.hasNext()) result.add(replacements.next());
    return result;
  }

  static List<String> unavailable(List<String> knownPins, Set<String> catalog, boolean verified) {
    List<String> missing = new ArrayList<>();
    if (!verified) return missing; // Incomplete/failed scans cannot prove unavailability.
    for (String pin : knownPins) if (!catalog.contains(pin)) missing.add(pin);
    return missing;
  }
}
