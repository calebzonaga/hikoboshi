package dev.kotoba.launcher;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.BitSet;
import java.util.HashSet;

public final class DailyWordIndexTest {
  public static void main(String[] args) throws IOException {
    for (int count : new int[] {1, 2, 3, 32, 100, 219_329}) {
      for (long day : new long[] {Long.MIN_VALUE, -70L, 0L, 20_791L, Long.MAX_VALUE}) {
        BitSet picked = new BitSet(count);
        for (int offset = 0; offset < count; offset++) {
          int ordinal = DailyWordIndex.ordinal(day, offset, count);
          check(ordinal >= 0 && ordinal < count && !picked.get(ordinal),
              "permutation must not repeat before covering every dictionary entry");
          picked.set(ordinal);
          if (offset < 10)
            check(ordinal == DailyWordIndex.ordinal(day, offset + count, count), "wrap");
        }
        check(picked.cardinality() == count, "the entire dictionary must be reachable");
      }
    }
    HashSet<Integer> starts = new HashSet<>();
    for (long day = 20_000; day < 20_365; day++)
      starts.add(DailyWordIndex.ordinal(day, 0, 219_329));
    check(starts.size() >= 360, "day seed must vary the opening word");
    check(DailyWordIndex.next(Integer.MAX_VALUE) == 0, "cursor wraps without overflow");
    check(DailyWordIndex.cursorOffset(20_790, "20790:17") == 17, "read exact day + tap offset");
    check(DailyWordIndex.cursorOffset(20_791, "20790:17") == 0, "no cursor spill across dates");
    check(DailyWordIndex.cursorOffset(20_790, "20790:-1") == 0, "old or corrupt cursor falls back");
    check(!DailyWordIndex.cursorKey(20_790).equals(DailyWordIndex.cursorKey(20_791)),
        "local and Tokyo dates can each retain their current selection");
    DailyWordIndex index = read(0x48445731, 32, 65, 1_200, 1_370, 1_902);
    check(index.count == 65 && index.start(31) == 1_200 && index.skip(31) == 31
        && index.end(31) == 1_370 && index.start(32) == 1_370 && index.skip(32) == 0
        && index.start(64) == 1_902 && index.end(64) == Integer.MAX_VALUE, "bounded segment");
    invalid(0x48445730, 32, 1, 1_200); // wrong magic
    invalid(0x48445731, 99, 1, 1_200); // wrong stride
    invalid(0x48445731, 32, 1_000_001); // oversized
    invalid(0x48445731, 32, 33, 1_200); // truncated
    invalid(0x48445731, 32, 33, 1_200, 1_199); // reversed checkpoint
    invalid(0x48445731, 32, 1, 1_200, 1_400); // trailing bytes
    System.out.println("Daily-word index: full deterministic permutations, cursor, bounds, and corruption checks passed");
  }

  private static DailyWordIndex read(int... ints) throws IOException {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    try (DataOutputStream data = new DataOutputStream(bytes)) {
      for (int value : ints) data.writeInt(value);
    }
    return DailyWordIndex.read(new ByteArrayInputStream(bytes.toByteArray()));
  }

  private static void invalid(int... ints) throws IOException {
    try {
      read(ints);
      throw new AssertionError("Accepted an invalid daily-word index");
    } catch (IOException expected) {
      // A bad/missing companion index must leave the curated fallback operational.
    }
  }

  private static void check(boolean value, String reason) {
    if (!value) throw new AssertionError(reason);
  }
}
