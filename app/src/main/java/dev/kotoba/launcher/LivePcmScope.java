package dev.kotoba.launcher;

/** Bounded, signed visualization points sampled only from the supplied PCM window. */
final class LivePcmScope {
  static final int POINTS = 48;
  static final int SAMPLE_PERIOD_MS = 67;
  static final int RELEASE_SILENCE_MS = 3_400;
  static final int STARTUP_SILENCE_MS = 7_000;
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

  /** Android Visualizer produces unsigned 8-bit mono PCM for an owned playback session. */
  static float[] frameFromUnsignedBytes(byte[] wave) {
    if (wave == null || wave.length < POINTS) return null;
    float[] result = null;
    int minimum = 127, maximum = -128;
    for (int i = 0; i < POINTS; i++) {
      int from = i * wave.length / POINTS, to = (i + 1) * wave.length / POINTS;
      int signedPeak = 0;
      for (int j = from; j < to; j++) {
        int value = (wave[j] & 0xff) - 128;
        minimum = Math.min(minimum, value);
        maximum = Math.max(maximum, value);
        if (magnitude(value) > magnitude(signedPeak)) signedPeak = value;
      }
      // Don't turn an empty or near-flat response into a waveform.
      if (magnitude(signedPeak) < 2) continue;
      if (result == null) result = new float[POINTS];
      result[i] = signedPeak / 128f;
    }
    return maximum - minimum < 2 ? null : result;
  }

  static boolean quietDeadlineReached(long now, long lastSignal, boolean started) {
    return silentFor(now, lastSignal) >= (started ? RELEASE_SILENCE_MS : STARTUP_SILENCE_MS);
  }

  static int silentFor(long now, long lastSignal) {
    return (int) Math.max(0L, Math.min(Integer.MAX_VALUE, now - lastSignal));
  }

  private static int magnitude(int value) { return Math.abs(value); }
}
