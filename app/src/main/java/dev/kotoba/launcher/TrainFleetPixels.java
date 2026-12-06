package dev.kotoba.launcher;

import java.util.Arrays;

/** Pixel geometry for the station's twenty extra train designs. */
final class TrainFleetPixels {
  private TrainFleetPixels() {}

  static int[] pixels(TrainRoster.Model model) {
    switch (model) {
      case FALCON_EXPRESS: case AURORA_EXPRESS: case MAPLE_LIMITED: case MOONSTREAM: case COASTAL_NOSE:
        return TrainFleetHighSpeed.pixels(model);
      case METRO_LOOP: case HARBOR_TRAM: case SKY_MONORAIL: case NIGHT_SUBWAY: case HILLSIDE_FUNI:
        return TrainFleetUrban.pixels(model);
      case STEAM_MOGUL: case SNOW_PLOW: case WOODEN_INTERURBAN: case DESERT_RAILCAR: case NIGHT_SLEEPER:
        return TrainFleetClassic.pixels(model);
      case FREIGHT_CONTAINER: case CIRCUS_CABOOSE: case RAIL_CRANE: case MOUNTAIN_RACK: case GLASS_OBSERVATORY:
        return TrainFleetSpecial.pixels(model);
      default: throw new IllegalArgumentException("Not an extended-roster sprite: " + model);
    }
  }

  static final class Sprite {
    private final int[] raw = new int[TrainPixelSprites.WIDTH * TrainPixelSprites.HEIGHT];

    void rect(int left, int top, int right, int bottom, int color) {
      int l = Math.max(0, left), r = Math.min(TrainPixelSprites.WIDTH, right);
      int t = Math.max(0, top), b = Math.min(TrainPixelSprites.HEIGHT, bottom);
      if (l >= r || t >= b) return;
      for (int y = t; y < b; y++)
        Arrays.fill(raw, y * TrainPixelSprites.WIDTH + l, y * TrainPixelSprites.WIDTH + r, color);
    }

    void shadow() {
      rect(3, 15, 62, 16, 0x650b151c);
      rect(8, 16, 57, 17, 0x380b151c);
    }

    void wheels(int... leftXs) {
      for (int x : leftXs) {
        rect(x, 13, x + 5, 16, 0xff222d37);
        rect(x + 1, 14, x + 4, 15, 0xff71828b);
      }
    }

    int[] finish() { return raw; }
  }
}
