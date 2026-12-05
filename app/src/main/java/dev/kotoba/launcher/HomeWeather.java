package dev.kotoba.launcher;

/** Stable display model for the two fixed Home weather locations. */
final class HomeWeather {
  static final long FRESH_MS = 30 * 60_000L;
  static final long DISPLAY_MS = 90 * 60_000L;
  static final String ENDPOINT = "https://api.open-meteo.com/v1/forecast"
      + "?latitude=33.749,35.6762&longitude=-84.388,139.6503"
      + "&current=temperature_2m,weather_code&temperature_unit=celsius&timezone=UTC&timeformat=unixtime";

  enum City {
    ATLANTA("ATL", "アトランタ", "Atlanta", 33.749, -84.388),
    TOKYO("東京", "東京", "Tokyo", 35.6762, 139.6503);
    final String shortName, japanese, english;
    final double lat, lon;
    City(String shortName, String japanese, String english, double lat, double lon) {
      this.shortName = shortName; this.japanese = japanese; this.english = english;
      this.lat = lat; this.lon = lon;
    }
    static City selected(boolean tokyo) { return tokyo ? TOKYO : ATLANTA; }
    static City matching(double lat, double lon) {
      for (City c : values())
        if (Math.abs(lat - c.lat) < 1.5 && Math.abs(lon - c.lon) < 1.5) return c;
      return null;
    }
  }

  enum Condition {
    CLEAR("晴", "晴れ", "はれ", "Clear"),
    CLOUDY("曇", "曇り", "くもり", "Cloudy"),
    FOG("霧", "霧", "きり", "Fog"),
    RAIN("雨", "雨", "あめ", "Rain"),
    SNOW("雪", "雪", "ゆき", "Snow"),
    THUNDER("雷", "雷", "かみなり", "Thunderstorms"),
    UNAVAILABLE("—", "天気", "てんき", "Weather unavailable");
    final String glyph, japanese, reading, english;
    Condition(String glyph, String japanese, String reading, String english) {
      this.glyph = glyph; this.japanese = japanese; this.reading = reading; this.english = english;
    }
  }

  static Condition condition(int code) {
    switch (code) {
      case 0: case 1: return Condition.CLEAR;
      case 2: case 3: return Condition.CLOUDY;
      case 45: case 48: return Condition.FOG;
      case 51: case 53: case 55: case 56: case 57:
      case 61: case 63: case 65: case 66: case 67:
      case 80: case 81: case 82: return Condition.RAIN;
      case 71: case 73: case 75: case 77: case 85: case 86: return Condition.SNOW;
      case 95: case 96: case 99: return Condition.THUNDER;
      default: return Condition.UNAVAILABLE;
    }
  }

  static final class Reading {
    final int code, celsius;
    final long reportedAt;
    Reading(int code, int celsius, long reportedAt) {
      this.code = code; this.celsius = celsius; this.reportedAt = reportedAt;
    }
    boolean usable(long now) {
      return reportedAt > 0 && reportedAt <= now + 20 * 60_000L
          && now - reportedAt <= DISPLAY_MS && celsius >= -100 && celsius <= 70;
    }
    boolean fresh(long now) { return usable(now) && now - reportedAt <= FRESH_MS; }
  }

  static Condition visibleCondition(Reading reading, long now) {
    return reading != null && reading.usable(now) ? condition(reading.code) : Condition.UNAVAILABLE;
  }

  enum Availability { LOADING, UNAVAILABLE, CACHED, FRESH }

  static Availability availability(Reading reading, long now, boolean fetching) {
    if (reading != null && reading.usable(now))
      return reading.fresh(now) ? Availability.FRESH : Availability.CACHED;
    return fetching ? Availability.LOADING : Availability.UNAVAILABLE;
  }

  static String label(City city, Reading reading, long now, boolean fetching) {
    switch (availability(reading, now, fetching)) {
      case LOADING: return city.shortName + " …";
      case UNAVAILABLE: return city.shortName + " —";
      default: return city.shortName + " " + reading.celsius + "°C";
    }
  }

  static String temperatureDescription(Reading reading, long now, boolean fetching) {
    switch (availability(reading, now, fetching)) {
      case LOADING: return "Loading weather";
      case UNAVAILABLE: return "Temperature unavailable";
      case CACHED:
        long minutes = Math.max(0, (now - reading.reportedAt) / 60_000L);
        return reading.celsius + " degrees Celsius (cached, " + minutes + " minutes ago)";
      default: return reading.celsius + " degrees Celsius";
    }
  }

  private HomeWeather() {}
}
