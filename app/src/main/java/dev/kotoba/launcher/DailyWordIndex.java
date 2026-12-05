package dev.kotoba.launcher;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;

/** Sparse ordinal checkpoints: at most 31 row skips after an INTEGER PRIMARY KEY seek. */
final class DailyWordIndex {
  private static final int MAGIC = 0x48445731; // HDW1
  private static final int STRIDE = 32;
  private final int[] checkpoints;
  final int count;

  private DailyWordIndex(int count, int[] checkpoints) {
    this.count = count;
    this.checkpoints = checkpoints;
  }

  static DailyWordIndex read(InputStream input) throws IOException {
    try (DataInputStream in = new DataInputStream(new BufferedInputStream(input))) {
      if (in.readInt() != MAGIC || in.readInt() != STRIDE)
        throw new IOException("Invalid daily-word index");
      int count = in.readInt();
      if (count < 1 || count > 1_000_000) throw new IOException("Invalid daily-word count");
      int[] checkpoints = new int[(count + STRIDE - 1) / STRIDE];
      int previous = 0;
      for (int i = 0; i < checkpoints.length; i++) {
        int next = in.readInt();
        if (next <= previous || next == Integer.MAX_VALUE)
          throw new IOException("Invalid daily-word checkpoint");
        checkpoints[i] = previous = next;
      }
      if (in.read() != -1) throw new IOException("Unexpected daily-word index data");
      return new DailyWordIndex(count, checkpoints);
    }
  }

  int start(int ordinal) { return checkpoints[ordinal / STRIDE]; }
  int end(int ordinal) {
    int next = ordinal / STRIDE + 1;
    return next < checkpoints.length ? checkpoints[next] : Integer.MAX_VALUE;
  }
  int skip(int ordinal) { return ordinal % STRIDE; }

  static int ordinal(long day, int advance, int size) {
    if (size < 1) throw new IllegalArgumentException("Empty daily dictionary");
    long first = Math.floorMod(mix(day ^ 0x5d41a420e66c342bL), (long) size);
    if (size == 1) return 0;
    int step = 1 + (int) Math.floorMod(mix(day ^ 0x41cfb1357ab9d31aL), (long) size - 1);
    // A coprime stride traverses each ordinal exactly once, with no array shuffle.
    while (gcd(step, size) != 1) if (++step == size) step = 1;
    return (int) ((first + (long) Math.floorMod(advance, size) * step) % size);
  }

  static int next(int advance) { return advance == Integer.MAX_VALUE ? 0 : advance + 1; }

  static String cursorKey(long day) { return "dailyWordCursor." + Math.floorMod(day, 3L); }

  static int cursorOffset(long day, String saved) {
    if (saved == null) return 0;
    String prefix = day + ":";
    if (saved.length() > 32 || !saved.startsWith(prefix)) return 0;
    try { return Math.max(0, Integer.parseInt(saved.substring(prefix.length()))); }
    catch (NumberFormatException invalid) { return 0; }
  }

  private static int gcd(int a, int b) {
    while (b != 0) {
      int r = a % b;
      a = b;
      b = r;
    }
    return a;
  }

  private static long mix(long x) {
    x = (x ^ (x >>> 30)) * 0xbf58476d1ce4e5b9L;
    x = (x ^ (x >>> 27)) * 0x94d049bb133111ebL;
    return x ^ (x >>> 31);
  }
}
