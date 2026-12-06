package dev.kotoba.launcher;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Sparse absolute positions in the existing backup-covered favoriteOrder preference. */
final class FavoriteGridSlots {
  private static final String HEADER = "@grid-v1";
  private FavoriteGridSlots() {}

  static boolean sparse(String stored) {
    return stored.equals(HEADER) || stored.startsWith(HEADER + "\n");
  }

  static String encode(List<String> slots) {
    return slots.isEmpty() ? HEADER : HEADER + "\n" + String.join("\n", slots);
  }

  static List<String> positions(String stored, List<String> orderedPins) {
    Set<String> unplaced = new LinkedHashSet<>(orderedPins);
    unplaced.remove("");
    if (!sparse(stored)) return new ArrayList<>(unplaced);
    List<String> cells = stored.equals(HEADER) ? new ArrayList<>()
        : new ArrayList<>(Arrays.asList(stored.substring(HEADER.length() + 1).split("\n", -1)));
    for (int i = 0; i < cells.size(); i++) {
      if (!unplaced.remove(cells.get(i))) cells.set(i, "");
    }
    java.util.Iterator<String> add = unplaced.iterator();
    for (int i = 0; i < cells.size() && add.hasNext(); i++)
      if (cells.get(i).isEmpty()) cells.set(i, add.next());
    while (add.hasNext()) cells.add(add.next());
    return trim(cells);
  }

  /** Project previous placements without discarding the remaining saved shortcuts. */
  static List<String> gridPositions(String stored, List<String> orderedPins) {
    List<String> cells = positions(stored, orderedPins);
    int limit = FavoriteGridLayout.MAX_CELLS;
    for (int within = 0, beyond = limit; within < limit && beyond < cells.size(); within++) {
      if (!cells.get(within).isEmpty()) continue;
      while (beyond < cells.size() && cells.get(beyond).isEmpty()) beyond++;
      if (beyond < cells.size()) Collections.swap(cells, within, beyond++);
    }
    return trim(cells);
  }

  static int overflowCount(List<String> cells) {
    int count = 0;
    for (int i = FavoriteGridLayout.MAX_CELLS; i < cells.size(); i++)
      if (!cells.get(i).isEmpty()) count++;
    return count;
  }

  static int stepOccupied(List<String> cells, String key, int step, Set<String> available) {
    int size = Math.min(cells.size(), FavoriteGridLayout.MAX_CELLS);
    int source = cells.indexOf(key), delta = Integer.signum(step);
    if (source < 0 || source >= size || delta == 0) return -1;
    for (int i = source + delta; i >= 0 && i < size; i += delta)
      if (available.contains(cells.get(i))) return i;
    return -1;
  }

  static List<String> snap(List<String> cells, String item, int target, int renderedEnd,
      Set<String> available) {
    int start = cells.indexOf(item);
    if (start < 0 || start >= FavoriteGridLayout.MAX_CELLS || target < 0
        || target >= Math.min(renderedEnd, FavoriteGridLayout.MAX_CELLS) || start == target
        || !available.contains(item)) return null;
    List<String> moved = new ArrayList<>(cells);
    while (moved.size() <= target) moved.add("");
    String displaced = moved.get(target);
    if (!displaced.isEmpty() && !available.contains(displaced)) return null;
    Collections.swap(moved, start, target);
    return trim(moved);
  }

  static int adjacent(int source, int start, int end, int columns, int dx, int dy) {
    int column = (source - start) % columns + dx;
    int target = source + dx + dy * columns;
    return column >= 0 && column < columns && target >= start && target < end ? target : -1;
  }

  /** Keep the occupied geometry while changing the legacy/list keyboard order. */
  static List<String> reorderVisible(List<String> cells, List<String> orderedVisible) {
    List<String> result = new ArrayList<>(cells);
    Set<String> visible = new LinkedHashSet<>(orderedVisible);
    java.util.Iterator<String> next = visible.iterator();
    for (int i = 0; i < result.size() && next.hasNext(); i++)
      if (visible.contains(result.get(i))) result.set(i, next.next());
    return result;
  }

  private static List<String> trim(List<String> cells) {
    while (!cells.isEmpty() && cells.get(cells.size() - 1).isEmpty()) cells.remove(cells.size() - 1);
    return cells;
  }
}
