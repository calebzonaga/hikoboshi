package dev.kotoba.launcher;

import java.util.Random;

/** A predictable daily starting point through a genuinely shuffled, no-repeat word cycle. */
final class DailyWordRotation {
  private final int[] order;

  DailyWordRotation(int words) {
    if (words < 1) throw new IllegalArgumentException("Word pool must not be empty");
    order = new int[words];
    for (int i = 0; i < words; i++) order[i] = i;
    Random random = new Random(0x4b4f544f4241L);
    for (int i = words - 1; i > 0; i--) {
      int j = random.nextInt(i + 1);
      int old = order[i];
      order[i] = order[j];
      order[j] = old;
    }
  }

  int index(long epochDay, int advance) {
    int start = Math.floorMod(epochDay, order.length);
    int offset = Math.floorMod(advance, order.length);
    return order[(start + offset) % order.length];
  }
}
