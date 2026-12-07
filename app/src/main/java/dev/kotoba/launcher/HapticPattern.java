package dev.kotoba.launcher;

import java.util.Arrays;

/** Short on/off rhythms recognizable even on a motor without amplitude control. */
enum HapticPattern {
  TAP(1, 65, new int[] {160}, 0, 19),
  NAVIGATE(2, 90, new int[] {174}, 0, 24),
  OPEN(3, 115, new int[] {135, 195}, 0, 19, 18, 24),
  BACK(2, 90, new int[] {160}, 0, 29),
  CONFIRM(4, 150, new int[] {145, 224}, 0, 19, 27, 33),
  UNAVAILABLE(4, 150, new int[] {195, 145}, 0, 35, 28, 17),
  DRAG(1, 110, new int[] {135}, 0, 16),
  SEEK(1, 145, new int[] {150}, 0, 20),
  PREVIEW(5, 240, new int[] {140, 205}, 0, 19, 31, 28);

  static final long GLOBAL_GAP_MS = 38;
  private static final long MAX_FALLBACK_PULSE_MS = 42;
  private static final double STRONG_FALLBACK_MULTIPLIER = 1.40;
  private static final double STRONG_PEAK_MULTIPLIER = 1.40;
  final int rank;
  final long minGap;
  private final long[] timings;
  private final int[] peaks;

  HapticPattern(int rank, long minGap, int[] peaks, long... timings) {
    this.rank = rank;
    this.minGap = minGap;
    this.peaks = peaks;
    this.timings = timings;
  }

  long[] timings() { return timings.clone(); }

  static int strength(int value) { return value >= 0 && value <= 2 ? value : 1; }

  long[] timings(int intensity) {
    long[] adjusted = timings();
    int strength = strength(intensity);
    if (strength == 1) return adjusted;
    // Duration is the only available strength control on motors without amplitude support.
    for (int i = 1; i < adjusted.length; i += 2) {
      long pulse = adjusted[i];
      adjusted[i] = Math.max(16, Math.min(MAX_FALLBACK_PULSE_MS,
          Math.round(pulse * (strength == 0 ? .80 : STRONG_FALLBACK_MULTIPLIER))));
    }
    return adjusted;
  }

  static final class Envelope {
    final long[] timings;
    final int[] amplitudes;
    Envelope(int size) {
      timings = new long[size];
      amplitudes = new int[size];
    }
  }

  Envelope envelope(int intensity) {
    // One silent segment followed by attack, full-strength accent and release for each pulse.
    // Grouping changes intensity, never the durations of the original pulses or gaps.
    Envelope shape = new Envelope(peaks.length * 4);
    for (int i = 0; i < peaks.length; i++) {
      int output = i * 4;
      long length = timings[i * 2 + 1];
      long attack = Math.min(5, length / 3), release = Math.min(4, length / 3);
      int strength = strength(intensity);
      int peak = Math.min(255,
          (int) Math.round(peaks[i] * (strength == 0 ? .72 : strength == 2 ? STRONG_PEAK_MULTIPLIER : 1.0)));
      shape.timings[output] = timings[i * 2];
      shape.timings[output + 1] = attack;
      shape.timings[output + 2] = length - attack - release;
      shape.timings[output + 3] = release;
      shape.amplitudes[output + 1] = peak * 2 / 3;
      shape.amplitudes[output + 2] = peak;
      shape.amplitudes[output + 3] = peak / 2;
    }
    return shape;
  }

  static HapticPattern cue(String cue) {
    if (cue == null) return null;
    switch (cue) {
      case "tap": case "select": return TAP;
      case "navigate": return NAVIGATE;
      case "open": return OPEN;
      case "back": return BACK;
      case "complete": case "confirm": return CONFIRM;
      case "unavailable": return UNAVAILABLE;
      case "drag": return DRAG;
      case "seek": return SEEK;
      case "preview": return PREVIEW;
      default: return null;
    }
  }

  static int priority(String cue) {
    HapticPattern pattern = cue(cue);
    return pattern == null ? 0 : pattern.rank;
  }

  /** Main-thread monotonic gate. Strong results can supersede a preceding light tap. */
  static final class Throttle {
    private final long[] lastByCue = new long[values().length];
    private long last;
    private int lastRank;

    Throttle() { reset(); }

    boolean allows(HapticPattern pattern, long now) {
      if (last >= 0 && now < last) reset();
      long same = lastByCue[pattern.ordinal()];
      if (same >= 0 && now - same < pattern.minGap) return false;
      return last < 0 || now - last >= GLOBAL_GAP_MS || pattern.rank > lastRank;
    }

    void record(HapticPattern pattern, long now) {
      lastByCue[pattern.ordinal()] = last = now;
      lastRank = pattern.rank;
    }

    void reset() {
      Arrays.fill(lastByCue, -1L);
      last = -1L;
      lastRank = 0;
    }
  }
}
