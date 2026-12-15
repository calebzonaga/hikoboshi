package dev.kotoba.launcher;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Offline map geometry and preview-only selections. The map does not define time-zone borders. */
final class WorldClockMap {
  static final int WIDTH = 90, HEIGHT = 40;
  private static final double NORTH = 85, SOUTH = -75;
  static final HomeWeather.City[] PINS = HomeWeather.City.values();

  /** Original hand-drawn coarse coastlines, in longitude/latitude pairs. */
  private static final int[][] CONTINENTS = {
      {-168,67,-153,72,-135,69,-123,73,-100,78,-78,74,-61,64,-58,52,-66,46,-78,29,
          -84,24,-87,20,-92,18,-88,12,-80,8,-78,9,-82,16,-95,22,-104,25,-111,30,
          -118,33,-124,44,-131,54,-146,60,-157,58,-168,63},
      {-82,12,-69,12,-59,7,-48,1,-35,-7,-39,-16,-48,-24,-55,-36,-67,-55,
          -76,-51,-75,-37,-71,-24,-77,-13,-81,-5},
      {-73,77,-61,82,-38,83,-20,78,-23,68,-43,58,-57,64},
      {-10,57,-3,59,2,52,-2,49,-7,49},
      {-10,45,-8,37,5,36,13,44,14,37,22,36,28,42,36,40,36,34,45,31,52,25,
          57,22,57,28,66,24,72,20,76,9,82,8,88,22,92,19,98,12,102,1,105,3,104,12,
          108,14,110,21,122,27,123,34,130,41,135,47,146,52,161,57,175,63,179,67,
          169,72,151,72,144,76,119,73,100,78,72,74,58,69,37,69,28,71,19,66,12,59,
          5,56,3,53,-4,49},
      {-18,29,-8,36,6,37,14,32,28,33,34,28,40,12,52,12,47,1,42,-12,37,-20,
          32,-29,18,-35,12,-27,11,-17,7,-5,1,5,-11,5,-18,15},
      {48,-12,51,-17,47,-26,43,-25,44,-17},
      {132,32,136,35,141,41,145,44,146,40,142,35,137,32},
      {94,6,102,1,110,-5,119,-9,112,-11,101,-6},
      {107,6,116,8,119,0,113,-5,107,-2},
      {120,17,124,18,126,9,123,5,119,12},
      {128,-2,140,0,150,-5,146,-10,138,-8},
      {113,-22,119,-17,125,-15,131,-12,138,-17,142,-10,149,-18,154,-26,
          152,-34,145,-39,136,-36,129,-33,118,-35,113,-29},
      {168,-34,174,-35,178,-38,174,-42,168,-47,165,-45,170,-40},
      {-180,-69,-153,-72,-120,-73,-95,-70,-75,-66,-58,-63,-42,-73,-11,-71,
          22,-66,45,-69,66,-67,103,-66,130,-71,157,-72,180,-69,180,-75,-180,-75}
  };

  /** [startX, endX exclusive, row] triples, built only when the map is shown. */
  static int[] landRuns() { return Land.RUNS; }

  private static final class Land {
    static final int[] RUNS = buildLandRuns();
  }

  private static int[] buildLandRuns() {
    int longest = 0;
    for (int[] polygon : CONTINENTS) longest = Math.max(longest, polygon.length / 2);
    double[] crossings = new double[longest];
    boolean[] solid = new boolean[WIDTH];
    int[] runs = new int[HEIGHT * 4 * 3];
    int count = 0;
    for (int row = 0; row < HEIGHT; row++) {
      double lat = NORTH - (row + .5) * (NORTH - SOUTH) / HEIGHT;
      Arrays.fill(solid, false);
      for (int[] polygon : CONTINENTS) {
        int edges = 0;
        for (int a = 0, b = polygon.length - 2; a < polygon.length; b = a, a += 2) {
          int ay = polygon[a + 1], by = polygon[b + 1];
          if ((ay > lat) != (by > lat))
            crossings[edges++] = (polygon[b] - polygon[a]) * (lat - ay) / (by - ay) + polygon[a];
        }
        Arrays.sort(crossings, 0, edges);
        for (int i = 0; i + 1 < edges; i += 2) {
          int left = firstPixelAtOrAfter(crossings[i]);
          int right = firstPixelAtOrAfter(crossings[i + 1]);
          Arrays.fill(solid, left, right, true);
        }
      }
      int column = 0;
      while (column < WIDTH) {
        if (!solid[column]) { column++; continue; }
        int start = column++;
        while (column < WIDTH && solid[column]) column++;
        if (count + 3 > runs.length) runs = Arrays.copyOf(runs, runs.length * 2);
        runs[count++] = start;
        runs[count++] = column;
        runs[count++] = row;
      }
    }
    return Arrays.copyOf(runs, count);
  }

  // Same half-open spans and half-cell centers as the original point-in-polygon painter.
  private static int firstPixelAtOrAfter(double longitude) {
    return Math.max(0, Math.min(WIDTH, (int) Math.ceil((longitude + 180) * WIDTH / 360 - .5)));
  }

  static double pinX(HomeWeather.City city) { return (city.lon + 180) * WIDTH / 360; }
  static double pinY(HomeWeather.City city) { return (NORTH - city.lat) * HEIGHT / (NORTH - SOUTH); }

  static HomeWeather.City nearestPin(double x, double y, double radius) {
    if (!(x >= 0 && x <= WIDTH && y >= 0 && y <= HEIGHT && radius >= 0)) return null;
    double nearestDistance = radius * radius;
    HomeWeather.City nearest = null;
    for (HomeWeather.City pin : PINS) {
      double dx = x - pinX(pin), dy = y - pinY(pin);
      double distance = dx * dx + dy * dy;
      if (distance < nearestDistance || (nearest == null && distance == nearestDistance)) {
        nearest = pin;
        nearestDistance = distance;
      }
    }
    return nearest;
  }

  /** Disambiguate physically crowded pins, not all of the map points inside the broad hit area. */
  static List<HomeWeather.City> nearbyPins(double x, double y, double hitRadius, double crowdRadius) {
    HomeWeather.City nearest = nearestPin(x, y, hitRadius);
    if (nearest == null) return Collections.emptyList();
    if (!(crowdRadius > 0.0)) return Collections.singletonList(nearest);
    double primaryX = pinX(nearest), primaryY = pinY(nearest);
    // Tokyo is the map's designated comparison pin; preserve a centered tap on it.
    if (nearest == HomeWeather.City.TOKYO && distanceSquared(x, y, nearest) <= .5 * .5)
      return Collections.singletonList(nearest);
    List<HomeWeather.City> choices = new ArrayList<>(4);
    choices.add(nearest);
    for (HomeWeather.City city : PINS) {
      if (city != nearest
          && distanceSquared(primaryX, primaryY, city) <= crowdRadius * crowdRadius
          && distanceSquared(x, y, city) <= hitRadius * hitRadius) choices.add(city);
    }
    if (choices.size() == 1) return choices;
    choices.sort(Comparator.comparingDouble((HomeWeather.City city) -> distanceSquared(x, y, city))
        .thenComparing(city -> city.english));
    return choices.size() <= 4 ? choices : choices.subList(0, 4);
  }

  private static double distanceSquared(double x, double y, HomeWeather.City city) {
    double dx = x - pinX(city), dy = y - pinY(city);
    return dx * dx + dy * dy;
  }

  static final class Selection {
    final HomeWeather.City originalHome, previewHome;
    final boolean tokyo;

    Selection(HomeWeather.City home, boolean tokyo) { this(home, home, tokyo); }

    private Selection(HomeWeather.City originalHome, HomeWeather.City previewHome, boolean tokyo) {
      this.originalHome = originalHome;
      this.previewHome = previewHome;
      this.tokyo = tokyo;
    }

    Selection source(boolean useTokyo) { return new Selection(originalHome, previewHome, useTokyo); }

    boolean sourceButtonsChanged(Selection previous) {
      return previous == null || previous.tokyo != tokyo;
    }

    Selection pin(HomeWeather.City pin) {
      if (pin == null) return this;
      return pin == HomeWeather.City.TOKYO ? source(true) : new Selection(originalHome, pin, false);
    }

    HomeWeather.City homeToApply() { return tokyo ? originalHome : previewHome; }

    ZoneId zone(String mode, ZoneId deviceZone) {
      return AppearanceMode.clockZone(mode, tokyo, deviceZone, homeToApply());
    }

    HomeWeather.City shownPin(String mode) {
      if (tokyo) return HomeWeather.City.TOKYO;
      if (previewHome != null) return previewHome;
      return AppearanceMode.DAY_NIGHT.equals(mode) ? HomeWeather.City.ATLANTA : null;
    }
  }

  // All values use the actual layout's rounded pixel sizes, including the list divider.
  static boolean compactPortraitCaption(int content, int basicChrome, int extraCaption,
      int city, int readableMap) {
    return content < basicChrome + extraCaption + city + readableMap;
  }

  static int portraitMapHeight(int content, int chrome, int city, int maxMap) {
    return Math.max(0, Math.min(maxMap, content - chrome - city));
  }

  private WorldClockMap() {}
}
