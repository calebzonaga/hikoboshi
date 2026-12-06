package dev.kotoba.launcher;

/** Bounded, signed visualization points sampled only from the supplied PCM window. */
final class LivePcmScope {
  static final int POINTS = 48;
  static final int SAMPLE_PERIOD_MS = 67;
  static final int RELEASE_SILENCE_MS = 3_400;
  static final int HIDE_AFTER_MS = 320;
  private static final int SILENCE = 8;

  static float[] frame(short[] pcm, int count, int channels) {
    if (pcm == null || channels < 1 || channels > 2 || count < 0 || count > pcm.length)
      throw new IllegalArgumentException("Invalid visualization buffer");
    int frames = count / channels;
    if (frames < POINTS) return null;
    int max = 0;
    for (int i = 0; i < frames * channels; i++) max = Math.max(max, magnitude(pcm[i]));
    if (max < SILENCE) return null;
    float[] result = new float[POINTS];
    for (int i = 0; i < POINTS; i++) {
      int from = i * frames / POINTS * channels;
      int to = (i + 1) * frames / POINTS * channels;
      int signedPeak = 0;
      for (int j = from; j < to; j++)
        if (magnitude(pcm[j]) > magnitude(signedPeak)) signedPeak = pcm[j];
      result[i] = signedPeak / 32768f;
    }
    return result;
  }

  static int silentFor(long now, long lastSignal) {
    return (int) Math.max(0L, Math.min(Integer.MAX_VALUE, now - lastSignal));
  }

  private static int magnitude(int value) { return Math.abs(value); }
}
