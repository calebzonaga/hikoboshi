package dev.kotoba.launcher;

import java.util.HashSet;
import java.util.Set;

final class DailyWordRotationTest {
  public static void main(String[] args) {
    int size = Lexicon.WORDS.length;
    DailyWordRotation rotation = new DailyWordRotation(size);
    DailyWordRotation recreated = new DailyWordRotation(size);
    Set<Integer> seen = new HashSet<>();
    int sequentialNeighbors = 0;
    for (int i = 0; i < size; i++) {
      int index = rotation.index(20300, i);
      if (!seen.add(index) || index < 0 || index >= size)
        throw new AssertionError("Word repeated before seeing the whole pool");
      if (index != recreated.index(20300, i)) throw new AssertionError("Inconsistent rerender");
      if (index == rotation.index(20300, i + 1) - 1) sequentialNeighbors++;
    }
    if (rotation.index(20301, 0) == rotation.index(20300, 0))
      throw new AssertionError("New dates need new daily words");
    if (rotation.index(20300, size) != rotation.index(20300, 0)
        || rotation.index(-1, -1) != rotation.index(size - 1L, size - 1))
      throw new AssertionError("Rotation wraps correctly in both directions");
    if (sequentialNeighbors >= size / 2)
      throw new AssertionError("Order should be genuinely shuffled");
    System.out.println("Daily word checks passed: deterministic shuffle, no repeats within a cycle");
  }
}
