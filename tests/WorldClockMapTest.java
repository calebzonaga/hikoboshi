package dev.kotoba.launcher;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

public final class WorldClockMapTest {
  public static void main(String[] args) {
    for (int height = 211; height <= 600; height++) {
      boolean compact = WorldClockMap.compactPortraitCaption(height, 162, 34, 49, 42);
      int chrome = 162 + (compact ? 0 : 34);
      int map = WorldClockMap.portraitMapHeight(height, chrome, 49, 142);
      check(height - chrome - map >= 49, "A 48dp city row and its divider stay in budget");
      check(map >= 0 && map <= 142, "Map stays inside its bounds");
      if (height >= 260) check(map >= 42, "An interactive map is retained in compact portrait");
    }
    check(WorldClockMap.compactPortraitCaption(260, 162, 34, 49, 42), "Compact caption at 260");
    check(!WorldClockMap.compactPortraitCaption(320, 162, 34, 49, 42), "Expanded caption at 320");
    check(WorldClockMap.portraitMapHeight(122, 162, 49, 142) == 0, "Avoid negative map height on extreme windows");

    for (HomeWeather.City city : HomeWeather.City.values()) {
      double x = WorldClockMap.pinX(city), y = WorldClockMap.pinY(city);
      check(x > 0 && x < WorldClockMap.WIDTH && y > 0 && y < WorldClockMap.HEIGHT,
          "Pin inside rectangle: " + city);
      check(WorldClockMap.nearestPin(x, y, .01) == city, "Exact pin round trip: " + city);
    }
    check(WorldClockMap.nearestPin(12, 23, 3) == null, "Pacific/ocean taps do not invent a zone");
    check(WorldClockMap.nearestPin(-1, 12, 50) == null, "Reject outside of map");
    check(WorldClockMap.nearestPin(Double.NaN, 12, 50) == null, "Reject invalid map input");
    check(WorldClockMap.nearestPin(WorldClockMap.pinX(HomeWeather.City.TOKYO) + .2,
        WorldClockMap.pinY(HomeWeather.City.TOKYO), .4) == HomeWeather.City.TOKYO,
        "Tap near a valid pin previews that city");

    double scale = 2.6; // 234 dp map interior on a narrow window.
    List<HomeWeather.City> europe = WorldClockMap.nearbyPins(
        WorldClockMap.pinX(HomeWeather.City.LONDON), WorldClockMap.pinY(HomeWeather.City.LONDON),
        17 / scale, 7 / scale);
    check(europe.get(0) == HomeWeather.City.LONDON && europe.contains(HomeWeather.City.PARIS),
        "Crowded Europe pins present real closest city choices");
    check(!europe.contains(HomeWeather.City.CAIRO), "Do not group unrelated pins");
    for (HomeWeather.City direct : List.of(HomeWeather.City.TOKYO, HomeWeather.City.PERTH))
      check(WorldClockMap.nearbyPins(WorldClockMap.pinX(direct), WorldClockMap.pinY(direct),
          17 / scale, 7 / scale).equals(List.of(direct)), "Direct pin stays a one-step preview");
    check(WorldClockMap.nearbyPins(WorldClockMap.pinX(HomeWeather.City.TOKYO),
        WorldClockMap.pinY(HomeWeather.City.TOKYO), 9, 8).equals(List.of(HomeWeather.City.TOKYO)),
        "Even on a very tight map, a centered Tokyo tap previews Tokyo directly");
    check(WorldClockMap.nearbyPins(12, 23, 3, 2).isEmpty(), "Ocean has no arbitrary alternatives");
    check(WorldClockMap.nearbyPins(25, 10, 100, 100).size() == 4,
        "Only show a short chooser even under extreme overlap");

    int[] runs = WorldClockMap.landRuns();
    check(java.util.Arrays.hashCode(runs) == 1950620974, "scanline optimization keeps the exact coastline pixels");
    check(runs.length >= 100 && runs.length % 3 == 0, "Recognizable rasterized land");
    for (int i = 0; i < runs.length; i += 3)
      check(runs[i] >= 0 && runs[i + 1] <= WorldClockMap.WIDTH && runs[i] < runs[i + 1]
          && runs[i + 2] >= 0 && runs[i + 2] < WorldClockMap.HEIGHT, "Land run is on the pixel grid");

    ZoneId device = ZoneId.of("America/Los_Angeles");
    WorldClockMap.Selection original = new WorldClockMap.Selection(HomeWeather.City.ATLANTA, false);
    WorldClockMap.Selection london = original.pin(HomeWeather.City.LONDON);
    check(original.sourceButtonsChanged(null), "First preview builds source styling");
    check(!london.sourceButtonsChanged(original) && !london.sourceButtonsChanged(london),
        "Changing or reselecting a Home city does not restyle either source button");
    check(original.homeToApply() == HomeWeather.City.ATLANTA, "Preview never mutates original state");
    check(london.homeToApply() == HomeWeather.City.LONDON
        && london.zone(AppearanceMode.DARK, device).equals(ZoneId.of("Europe/London")), "Pinned IANA zone");
    WorldClockMap.Selection tokyo = london.pin(HomeWeather.City.TOKYO);
    check(tokyo.sourceButtonsChanged(london)
        && !tokyo.sourceButtonsChanged(tokyo.source(true))
        && tokyo.source(false).sourceButtonsChanged(tokyo),
        "Restyle only when switching between Home and Tokyo");
    check(tokyo.tokyo && tokyo.homeToApply() == HomeWeather.City.ATLANTA,
        "Tokyo Apply preserves the existing Home preference even if another Home pin was previewed");
    check(tokyo.source(false).homeToApply() == HomeWeather.City.LONDON,
        "Return to pending Home preview before applying");
    check(tokyo.zone(AppearanceMode.LIGHT, device).equals(ZoneId.of("Asia/Tokyo")), "Tokyo is independent");
    check(london.pin(null) == london, "Unmapped tap leaves selection intact");

    WorldClockMap.Selection unset = new WorldClockMap.Selection(null, false);
    check(unset.homeToApply() == null && unset.shownPin(AppearanceMode.LIGHT) == null
        && unset.zone(AppearanceMode.LIGHT, device).equals(device), "Keep device-zone legacy setup");
    check(unset.shownPin(AppearanceMode.DAY_NIGHT) == HomeWeather.City.ATLANTA
        && unset.zone(AppearanceMode.DAY_NIGHT, device).equals(HomeWeather.City.ATLANTA.zone),
        "Legacy automatic theme uses Atlanta when no Home city was picked");
    check(Instant.parse("2026-07-04T12:00:00Z").atZone(london.zone(AppearanceMode.DARK, device))
        .getHour() == 13, "DST comes from IANA zone rules");
    check(Instant.parse("2026-12-05T12:00:00Z").atZone(london.zone(AppearanceMode.DARK, device))
        .getHour() == 12, "Winter offset comes from IANA zone rules");
    System.out.println("World clock map: pinned hit tests, pixel geometry, preview isolation and IANA rules passed");
  }

  private static void check(boolean condition, String label) {
    if (!condition) throw new AssertionError(label);
  }
}
