package dev.kotoba.launcher;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.CRC32;

public final class TrainStationTest {
  public static void main(String[] args) {
    check(TrainRoster.read(null) == TrainRoster.Choice.BLUE_BULLET, "absent preference");
    check(TrainRoster.read("") == TrainRoster.Choice.BLUE_BULLET, "empty preference");
    check(TrainRoster.read("obsolete-model") == TrainRoster.Choice.BLUE_BULLET, "unknown preference");
    check(TrainRoster.read("auto") == TrainRoster.Choice.BLUE_BULLET, "old Omakase keeps its exact former model");
    Set<String> storageIds = new HashSet<>();
    Set<TrainRoster.Model> explicit = new HashSet<>();
    for (TrainRoster.Choice choice : TrainRoster.Choice.values()) {
      check(storageIds.add(choice.stored) && !choice.stored.equals("auto"), "unique visible stored identifier");
      check(TrainRoster.read(choice.stored) == choice, "persistence round trip");
      explicit.add(choice.model);
      check(!choice.title.isEmpty() && !choice.reading.isEmpty() && !choice.english.isEmpty(), "station labels available");
    }
    check(explicit.size() == 23 && storageIds.size() == 23, "three originals plus twenty trains");
    Set<java.util.BitSet> silhouettes = new HashSet<>();
    int added = 0;
    for (TrainRoster.Model model : TrainRoster.Model.values()) {
      if (model == TrainRoster.Model.BLUE_BULLET || model == TrainRoster.Model.COPPER_DIESEL
          || model == TrainRoster.Model.YELLOW_INSPECTION) continue;
      int[] pixels = TrainFleetPixels.pixels(model);
      check(pixels.length == 65 * 18, "shared station and scenery sprite size");
      java.util.BitSet shape = new java.util.BitSet(pixels.length);
      Set<Integer> colors = new HashSet<>();
      for (int i = 0; i < pixels.length; i++) {
        if ((pixels[i] >>> 24) == 255) { shape.set(i); colors.add(pixels[i]); }
      }
      check(shape.cardinality() >= 140 && colors.size() >= 4, "hand-drawn body and details for " + model);
      check(silhouettes.add(shape), "train is not just a palette swap: " + model);
      check(Arrays.equals(pixels, TrainFleetPixels.pixels(model)), "deterministic art for " + model);
      added++;
    }
    check(added == 20, "all new models independently tested");
    check(TrainRoster.Model.BLUE_BULLET.bodyColor == 0xffeeeade
        && TrainRoster.Model.BLUE_BULLET.stripeColor == 0xff3074a5, "original livery preserved");

    int platform = 180, trainWidth = 65;
    int depart = TrainStationMotion.DEPART_MS, arrival = depart + TrainStationMotion.GAP_MS;
    check(TrainStationMotion.phase(0) == TrainStationMotion.DEPARTING, "departure first");
    check(TrainStationMotion.phase(depart) == TrainStationMotion.EMPTY, "track clears in between");
    check(TrainStationMotion.phase(arrival) == TrainStationMotion.ARRIVING, "arrival next");
    check(TrainStationMotion.x(platform, trainWidth, 0) == 58, "old train starts at its berth");
    check(TrainStationMotion.x(platform, trainWidth, depart - 1) >= platform, "old train has fully left");
    check(TrainStationMotion.x(platform, trainWidth, arrival) <= -trainWidth, "new train enters from outside");
    check(TrainStationMotion.x(platform, trainWidth, TrainStationMotion.TOTAL_MS) == 58, "new train settles at the same berth");
    check(!TrainStationMotion.needsChange(TrainRoster.read("auto").model, TrainRoster.Choice.BLUE_BULLET.model),
        "default and explicit Blue Bullet do not animate a fake swap");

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
    System.out.println("Train station: 23 designs, unique silhouettes, legacy default and arrival timing passed.");
  }

  private static void check(boolean ok, String what) {
    if (!ok) throw new AssertionError(what);
  }
}
