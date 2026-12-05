package dev.kotoba.launcher;

/** A short, second-aligned opacity dip; digits and colon geometry are constant. */
final class ClockColonPulse {
  static final int PULSE_MS = 230;

  private ClockColonPulse() {}

  static int phase(long timeMs) {
    return (int) Math.floorMod(timeMs, 1_000L);
  }

  static int alpha(int base, int phase) {
    if (phase <= 0 || phase >= PULSE_MS) return base;
    float wave = 2f * Math.min(phase, PULSE_MS - phase) / PULSE_MS;
    float smooth = wave * wave * (3f - 2f * wave);
    return Math.round(base * (1f - .33f * smooth));
  }
}
