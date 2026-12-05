package dev.kotoba.launcher;

final class EqualizerMotionTest {
  public static void main(String[] args) {
    for (int bar = 0; bar < 3; bar++) {
      float before = EqualizerMotion.height(bar, 0, true, true);
      boolean changed = false, pausedChanged = false;
      float pausedBefore = EqualizerMotion.height(bar, 0, false, true);
      for (int frame = 0; frame < 120; frame++) {
        double t = frame / 30d;
        float moving = EqualizerMotion.height(bar, t, true, true);
        if (moving < .16f || moving > .98f) throw new AssertionError("Bar outside meter");
        changed |= before != moving;
        float paused = EqualizerMotion.height(bar, t, false, true);
        if (paused < .17f || paused > .31f) throw new AssertionError("Paused motion should be subtle");
        pausedChanged |= paused != pausedBefore;
        if (EqualizerMotion.height(bar, t, false, false) != .22f)
          throw new AssertionError("Paused bar moved with reduced motion");
        if (EqualizerMotion.height(bar, t, true, false) != EqualizerMotion.height(bar, 0, true, false))
          throw new AssertionError("Reduced-motion bar is moving");
      }
      if (!changed || !pausedChanged) throw new AssertionError("Both visible states must move");
    }
    int unchangedPaused = repeatedFrames(false);
    int unchangedPlaying = repeatedFrames(true);
    if (unchangedPaused == 0 || unchangedPaused >= 119 || unchangedPlaying == 0 || unchangedPlaying >= 119)
      throw new AssertionError("Pixel bars must move, but repeated raster positions should be detectable");
    System.out.println("Equalizer checks passed: motion, bounds, paused, reduced motion, pixel quantization ("
        + unchangedPaused + " identical paused deadlines; " + unchangedPlaying + " playing)");
  }

  private static int repeatedFrames(boolean playing) {
    int unchanged = 0;
    int[] previous = {-1, -1, -1};
    for (int frame = 0; frame < 120; frame++) {
      boolean same = true;
      for (int i = 0; i < previous.length; i++) {
        int top = EqualizerMotion.pixelTop(i, frame * .033, playing, true, 36 * .90f, 3);
        if (top < 0 || top > 32) throw new AssertionError("Pixel bar outside meter");
        same &= top == previous[i];
        previous[i] = top;
      }
      if (same) unchanged++;
    }
    return unchanged;
  }
}
