package dev.kotoba.launcher;

/** Small, reusable, owned display buffer for a signed playback waveform. */
final class PlaybackWaveSamples {
  private final float[] levels = new float[32];
  private int size;

  int size() { return size; }

  /** Copies only displayable samples; returns false when redraw would be identical. */
  boolean replace(float[] frame) {
    int count = frame == null ? 0 : Math.min(frame.length, levels.length);
    boolean changed = size != count;
    size = count;
    for (int i = 0; i < count; i++) {
      float v = frame[index(i, count, frame.length)];
      float level = Float.isNaN(v) ? 0f : Math.max(-1f, Math.min(1f, v));
      if (level != levels[i]) changed = true;
      levels[i] = level;
    }
    return changed;
  }

  float spread(int column, int columns) {
    return levels[index(column, columns, size)];
  }

  /** Limit visible turns to roughly one per 12dp, even for dense PCM frames. */
  int wideColumns(float span, int pixel) {
    return Math.max(0, Math.min(size, (int) (span / (6f * pixel)) - 1));
  }

  /** Boost quiet PCM for display, preserving sign, silence and the full-scale bound. */
  float displayLevel(int column, int columns) {
    float input = spread(column, columns);
    float magnitude = Math.abs(input);
    if (magnitude <= .012f) return 0f;
    return Math.copySign((float) Math.sqrt((magnitude - .012f) / .988f), input);
  }

  private static int index(int point, int count, int sourceCount) {
    if (count <= 1) return sourceCount / 2;
    return (int) ((long) point * (sourceCount - 1) / (count - 1));
  }
}
