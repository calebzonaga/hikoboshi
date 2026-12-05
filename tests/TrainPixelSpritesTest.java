package dev.kotoba.launcher;

import java.util.Arrays;

public final class TrainPixelSpritesTest {
  public static void main(String[] args) {
    int[] diesel = TrainPixelSprites.copperDiesel(0xff903627, 0xfff1b56a);
    int[] inspection = TrainPixelSprites.yellowInspection(0xfff8ce32, 0xff315e82);
    check(diesel.length == 65 * 18 && inspection.length == diesel.length, "same cached frame size");
    int distinct = 0;
    for (int i = 0; i < diesel.length; i++)
      if ((diesel[i] == 0) != (inspection[i] == 0)) distinct++;
    check(distinct >= 85, "silhouettes remain distinct without any color");
    check(at(diesel, 51, 3) != 0 && at(inspection, 51, 3) == 0, "diesel cab above long hood");
    check(at(inspection, 42, 2) != 0 && at(diesel, 42, 2) == 0, "inspection roof pickup");
    check(at(diesel, 63, 14) != 0 && at(inspection, 63, 14) == 0, "diesel projecting pilot");
    check(at(diesel, 28, 10) == 0 && at(inspection, 28, 10) != 0, "coupler separation");
    check(Arrays.equals(diesel, TrainPixelSprites.copperDiesel(0xff903627, 0xfff1b56a)),
        "no random or changing geometry");
    System.out.println("Train sprites: distinct monochrome silhouettes, cold frame dimensions, roof/cab and coupler detail passed (" + distinct + " silhouette pixels differ).");
  }

  private static int at(int[] pixels, int x, int y) {
    return pixels[y * TrainPixelSprites.WIDTH + x];
  }

  private static void check(boolean condition, String name) {
    if (!condition) throw new AssertionError(name);
  }
}
