package dev.kotoba.launcher;

import java.util.LinkedHashSet;
import java.util.Set;

final class AppRailSelectionTest {
  public static void main(String[] args) {
    Object[] letters = new Object[12];
    for (int i = 0; i < letters.length; i++) letters[i] = new Object();
    int[] paints = {0};
    Set<Object> active = new LinkedHashSet<>();
    AppRailSelection<Object> rail = new AppRailSelection<>((letter, selected) -> {
      if (selected) active.add(letter);
      else active.remove(letter);
      paints[0]++;
      if (active.size() > 1) throw new AssertionError("Never highlight two keys");
    });
    rail.select(letters[0]);
    for (int i = 1; i <= 120; i++) {
      Object chosen = letters[i % letters.length];
      rail.select(chosen);
      rail.select(chosen); // scroll callbacks and taps can repeat the same target.
      if (!active.contains(chosen)) throw new AssertionError("Incorrect selected letter");
    }
    if (paints[0] != 241) throw new AssertionError("Expected 1 initial paint + 240 changes");
    rail.select(null);
    if (!active.isEmpty()) throw new AssertionError("Missing/disabled key should clear selection");
    rail.select(letters[0]);
    rail.clearDetached();
    active.clear();
    rail.select(letters[2]);
    if (paints[0] != 244 || !active.contains(letters[2]))
      throw new AssertionError("Replacement rail begins with exactly one active letter");
    System.out.println("Apps rail: 120 changes repaint 240 rather than 1440 cells; redundant selections repaint none.");
  }
}
