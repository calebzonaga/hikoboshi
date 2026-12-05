package dev.kotoba.launcher;

public final class AmbientCadenceTest {
  public static void main(String[] args) {
    for (long frame = 0; frame < 4; frame++) {
      long boundary = frame * AmbientCadence.FRAME_MS;
      long next = boundary + AmbientCadence.FRAME_MS;
      for (long now : new long[] {boundary, boundary + 1, next - 1}) {
        long delay = AmbientCadence.delayUntilNextFrame(now);
        if (delay < 1 || delay > AmbientCadence.FRAME_MS || now + delay != next)
          throw new AssertionError("Decorations failed to align at " + now);
      }
    }
    for (long now : new long[] {-1, 0, 1, 32, 33, 64, 65, 66, 67, 131, 132, 999}) {
      long delay = AmbientCadence.delayUntilNextFrame(now, 2);
      if (delay < 1 || delay > 2 * AmbientCadence.FRAME_MS
          || (now + delay) % (2 * AmbientCadence.FRAME_MS) != 0)
        throw new AssertionError("Occasional glint left shared cadence at " + now);
    }
    // Check the no-motion shortcut against every visited wave column at sample phases.
    for (int pixel = 1; pixel <= 5; pixel++) {
      for (float width = .5f; width <= 45f; width += .5f) {
        for (float amp = 0; amp <= 2 * pixel; amp += .25f) {
          if (AmbientCadence.pixelWaveCanMove(width, pixel, amp)) continue;
          float neck = width - 2f * pixel;
          for (int column = pixel; column < neck; column += pixel) {
            float taper = Math.min(1f, Math.min(column, neck - column) / (2f * pixel));
            if (Math.round(amp * taper / pixel) != 0)
              throw new AssertionError("Skipped an animation with visible pixels");
          }
        }
      }
    }
    if (!AmbientCadence.pixelWaveCanMove(30, 2, 2)) throw new AssertionError("Wave must still animate");
    System.out.println("Full visible cadence and flat-wave redraw suppression passed.");
  }
}
