package dev.kotoba.launcher;

/** Decorative motion only: these heights do not represent audio samples. */
final class EqualizerMotion {
  private EqualizerMotion() {}

  static int pixelTop(int bar, double seconds, boolean playing, boolean animate,
      float baseline, int pixelUnit) {
    float barHeight = baseline * height(bar, seconds, playing, animate);
    return Math.max(0, Math.round(baseline)
        - Math.max(pixelUnit, Math.round(barHeight / pixelUnit) * pixelUnit));
  }

  static float height(int bar, double seconds, boolean playing, boolean animate) {
    if (!playing) {
      // A smaller, slow pulse shows the dock is live without looking like active audio.
      if (!animate) return .22f;
      return (float) (.24 + .065 * Math.sin(seconds * 3.2 + bar * 1.1));
    }
    if (!animate) return bar == 1 ? .85f : .50f;
    double pulse = Math.sin(seconds * (6.1 + bar * .95) + bar * 1.8) * .28
        + Math.sin(seconds * (11.2 + bar * .6) + bar * 2.4) * .12;
    return (float) (.57 + pulse);
  }
}
