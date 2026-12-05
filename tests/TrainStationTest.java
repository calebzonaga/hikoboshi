package dev.kotoba.launcher;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.CRC32;

public final class TrainStationTest {
  public static void main(String[] args) {
    check(TrainRoster.read(null) == TrainRoster.Choice.AUTO, "absent preference");
    check(TrainRoster.read("") == TrainRoster.Choice.AUTO, "empty preference");
    check(TrainRoster.read("obsolete-model") == TrainRoster.Choice.AUTO, "unknown preference");
    check(TrainRoster.Choice.AUTO.model == TrainRoster.Model.BLUE_BULLET, "old default train preserved");
    Set<String> storageIds = new HashSet<>();
    Set<TrainRoster.Model> explicit = new HashSet<>();
    for (TrainRoster.Choice choice : TrainRoster.Choice.values()) {
      check(storageIds.add(choice.stored), "unique stable stored identifier");
      check(TrainRoster.read(choice.stored) == choice, "persistence round trip");
      if (choice != TrainRoster.Choice.AUTO) explicit.add(choice.model);
      check(!choice.title.isEmpty() && !choice.reading.isEmpty() && !choice.english.isEmpty(), "station labels available");
    }
    check(explicit.size() == 3, "three separately illustrated trains");
    check(TrainRoster.Model.BLUE_BULLET.bodyColor == 0xffeeeade
        && TrainRoster.Model.BLUE_BULLET.stripeColor == 0xff3074a5, "original livery preserved");

    int width = 192, height = 40, count = 8;
    int[] dark = TrainStaticArt.pixels(width, height, count, false);
    int[] light = TrainStaticArt.pixels(width, height, count, true);
    check(dark.length == light.length && dark.length == width * height * count, "equal atlas sizes");
    CRC32 originalDark = new CRC32();
    for (int pixel : dark) {
      originalDark.update(pixel >>> 24);
      originalDark.update(pixel >>> 16);
      originalDark.update(pixel >>> 8);
      originalDark.update(pixel);
    }
    check(originalDark.getValue() == 0xfa497795L, "all original Dark/OLED pixels preserved");
    check(Arrays.equals(light, TrainStaticArt.pixels(width, height, count, true)), "seeded light atlas");
    int min = 255, max = 0;
    double minFrame = 255, maxFrame = 0;
    for (int frame = 0; frame < count; frame++) {
      int sum = 0;
      for (int px = frame * width * height; px < (frame + 1) * width * height; px++) {
        int pixel = light[px];
        int green = (pixel >>> 8) & 255;
        check((pixel >>> 24) == 255, "opaque theme background");
        min = Math.min(min, green);
        max = Math.max(max, green);
        sum += green;
      }
      double mean = sum / (double) (width * height);
      minFrame = Math.min(minFrame, mean);
      maxFrame = Math.max(maxFrame, mean);
    }
    check(min >= 220 && max <= 252 && max > min, "near-white low-contrast noise");
    check(maxFrame - minFrame < 1.0, "no full-frame brightness flicker");
    System.out.println("Train station: three sprites, persisted selection, original dark noise, near-white stable light static passed.");
  }

  private static void check(boolean ok, String what) {
    if (!ok) throw new AssertionError(what);
  }
}
