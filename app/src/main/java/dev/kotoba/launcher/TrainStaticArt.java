package dev.kotoba.launcher;

/** Produces a compact immutable static atlas. Both appearances use the same seeded cadence. */
final class TrainStaticArt {
  private TrainStaticArt() {}

  static int[] pixels(int width, int height, int count, boolean light) {
    int[] colors = new int[width * height * count];
    int pixel = 0;
    for (int frame = 0; frame < count; frame++) {
      int seed = 0x4f1bbcdc ^ ((frame + 1) * 0x169de581);
      for (int y = 0; y < height; y++) {
        int background = (y & 1) == 0 ? (light ? 238 : 46) : (light ? 228 : 33);
        // Only three rows brighten on a moving phase; the entire signal never flashes.
        int band = Math.floorMod(y - frame * 5, height);
        if (band < 3) background += 7 - band * 2;
        for (int x = 0; x < width; x++, pixel++) {
          seed ^= seed << 13;
          seed ^= seed >>> 17;
          seed ^= seed << 5;
          int gray = background + (seed >>> 27) / 2 - 8;
          colors[pixel] = light
              ? 0xff000000 | ((gray - 2) << 16) | (gray << 8) | (gray + 3)
              : 0xff000000 | ((gray - 4) << 16) | (gray << 8) | (gray + 6);
        }
      }
    }
    return colors;
  }
}
