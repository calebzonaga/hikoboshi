package dev.kotoba.launcher;

final class PlaybackWaveSamplesTest {
  public static void main(String[] args) {
    PlaybackWaveSamples samples = new PlaybackWaveSamples();
    check(!samples.replace(null) && !samples.replace(new float[0]), "empty frame is already empty");
    float[] producer = {-1.4f, Float.NaN, .25f, Float.POSITIVE_INFINITY, -0.7f};
    check(samples.replace(producer) && samples.size() == 5, "first frame replaces empty");
    check(samples.spread(0, 5) == -1f && samples.spread(1, 5) == 0f
        && samples.spread(3, 5) == 1f, "clip extremes and silence invalid PCM");
    check(samples.spread(0, 1) == .25f, "single display column gets center sample");
    check(!samples.replace(producer), "same samples do not need a redraw");
    producer[2] = -.25f;
    check(samples.spread(0, 1) == .25f, "buffer does not hold producer memory");
    check(samples.replace(producer) && samples.spread(0, 1) == -.25f, "changed sample copied");
    float[] longFrame = new float[512];
    longFrame[0] = -.8f;
    longFrame[511] = .8f;
    check(samples.replace(longFrame) && samples.size() == 32, "frame capped at 32 samples");
    check(samples.spread(0, 2) == -.8f && samples.spread(1, 2) == .8f, "resampling covers frame");
    check(samples.wideColumns(12, 2) == 0, "too short for a full turn");
    check(samples.wideColumns(60, 2) == 4, "compact progress spreads only four wide turns");
    check(samples.wideColumns(192, 2) == 15, "a larger display gets more widely spaced turns");
    check(samples.wideColumns(1000, 2) == 32, "path work stays capped by stored PCM count");
    check(samples.displayLevel(0, 2) < -.8f && samples.displayLevel(1, 2) > .8f,
        "visual gain boosts both signs without changing them");
    samples.replace(new float[] {-1f, -.01f, 0f, .14f, 1f});
    check(samples.displayLevel(0, 5) == -1f && samples.displayLevel(4, 5) == 1f,
        "full-scale remains bounded");
    check(samples.displayLevel(1, 5) == 0f && samples.displayLevel(2, 5) == 0f,
        "silence and near-zero noise stay flat");
    check(samples.displayLevel(3, 5) > .3f, "quiet actual sample moves the trace");
    check(samples.replace(null) && samples.size() == 0 && !samples.replace(null), "clear permits straight fallback");
    System.out.println("PlaybackWaveSamplesTest passed");
  }

  private static void check(boolean ok, String description) {
    if (!ok) throw new AssertionError(description);
  }
}
