package dev.kotoba.launcher;

final class HomeWeatherTest {
  public static void main(String[] args) {
    HomeWeather.City atl = HomeWeather.City.ATLANTA, jp = HomeWeather.City.TOKYO;
    long now = 1_800_000_000_000L;
    check(HomeWeather.City.selected(false) == atl && HomeWeather.City.selected(true) == jp, "Clock routing");
    check(HomeWeather.City.matching(35.7, 139.75) == jp, "Matching Tokyo independently of result order");
    check(HomeWeather.City.matching(33.8, -84.4) == atl, "Matching Atlanta");
    check(HomeWeather.City.matching(0, 0) == null, "Reject unknown cities");
    HomeWeather.Reading cached = new HomeWeather.Reading(0, 16, now - 45 * 60_000L);
    HomeWeather.Reading expired = new HomeWeather.Reading(0, 16, now - 91 * 60_000L);
    check(HomeWeather.label(atl, null, now, false).equals("ATL —"), "Missing temperature");
    check(HomeWeather.label(atl, null, now, true).equals("ATL …"), "In-flight request shown as loading");
    check(HomeWeather.label(jp, new HomeWeather.Reading(71, -3, now - 5000), now, true).equals("東京 -3°C"),
        "Do not conceal fresh negative temperatures during another city's request");
    check(HomeWeather.label(atl, cached, now, true).equals("ATL 16°C"),
        "Keep usable cached temperature while refreshing; the view supplies the clock mark");
    check(HomeWeather.label(atl, expired, now, false).equals("ATL —"), "Hide expired readings");
    check(HomeWeather.label(atl, expired, now, true).equals("ATL …"), "Request can replace an expired report");
    check(HomeWeather.temperatureDescription(cached, now, false).contains("cached, 45 minutes ago"),
        "Cached age available to TalkBack and Examine");
    check(HomeWeather.temperatureDescription(null, now, true).equals("Loading weather"), "Loading spoken distinctly");
    check(HomeWeather.temperatureDescription(null, now, false).equals("Temperature unavailable"), "Unavailable spoken distinctly");
    int[] codes = {0, 1, 3, 48, 66, 86, 95, -1};
    String[] glyphs = {"晴", "晴", "曇", "霧", "雨", "雪", "雷", "—"};
    for (int i = 0; i < codes.length; i++)
      check(HomeWeather.condition(codes[i]).glyph.equals(glyphs[i]), "WMO code " + codes[i]);
    check(HomeWeather.visibleCondition(null, now) == HomeWeather.Condition.UNAVAILABLE, "No weather art without data");
    check(HomeWeather.visibleCondition(new HomeWeather.Reading(61, 18, now - 45 * 60_000L), now)
        == HomeWeather.Condition.RAIN, "Usable cached rain appears the same on badge and train");
    check(HomeWeather.visibleCondition(new HomeWeather.Reading(75, -2, now - 91 * 60_000L), now)
        == HomeWeather.Condition.UNAVAILABLE, "Expired weather clears the train");
    System.out.println("Home weather conditions, locations, loading, unavailable and cache checks passed");
  }
  private static void check(boolean flag, String message) { if (!flag) throw new AssertionError(message); }
}
