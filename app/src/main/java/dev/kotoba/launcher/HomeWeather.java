package dev.kotoba.launcher;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Stable city choices for the Home clock and its independent Tokyo counterpart. */
final class HomeWeather {
  static final long FRESH_MS = 30 * 60_000L;
  static final long DISPLAY_MS = 90 * 60_000L;
  static final String ENDPOINT = endpoint(City.ATLANTA);

  enum City {
    ATLANTA("atlanta", "ATL", "アトランタ", "あとらんた", "Atlanta", 33.749, -84.388, "America/New_York"),
    NEW_YORK("new-york", "NYC", "ニューヨーク", "にゅーよーく", "New York", 40.7128, -74.006, "America/New_York"),
    CHICAGO("chicago", "CHI", "シカゴ", "しかご", "Chicago", 41.8781, -87.6298, "America/Chicago"),
    DENVER("denver", "DEN", "デンバー", "でんばー", "Denver", 39.7392, -104.9903, "America/Denver"),
    PHOENIX("phoenix", "PHX", "フェニックス", "ふぇにっくす", "Phoenix", 33.4484, -112.074, "America/Phoenix"),
    LOS_ANGELES("los-angeles", "LA", "ロサンゼルス", "ろさんぜるす", "Los Angeles", 34.0522, -118.2437, "America/Los_Angeles"),
    ANCHORAGE("anchorage", "ANC", "アンカレッジ", "あんかれっじ", "Anchorage", 61.2181, -149.9003, "America/Anchorage"),
    HONOLULU("honolulu", "HNL", "ホノルル", "ほのるる", "Honolulu", 21.3069, -157.8583, "Pacific/Honolulu"),
    VANCOUVER("vancouver", "VAN", "バンクーバー", "ばんくーばー", "Vancouver", 49.2827, -123.1207, "America/Vancouver"),
    TORONTO("toronto", "TOR", "トロント", "とろんと", "Toronto", 43.6532, -79.3832, "America/Toronto"),
    MEXICO_CITY("mexico-city", "MEX", "メキシコシティ", "めきしこしてぃ", "Mexico City", 19.4326, -99.1332, "America/Mexico_City"),
    BOGOTA("bogota", "BOG", "ボゴタ", "ぼごた", "Bogotá", 4.711, -74.0721, "America/Bogota"),
    SAO_PAULO("sao-paulo", "SAO", "サンパウロ", "さんぱうろ", "São Paulo", -23.5505, -46.6333, "America/Sao_Paulo"),
    BUENOS_AIRES("buenos-aires", "BUE", "ブエノスアイレス", "ぶえのすあいれす", "Buenos Aires", -34.6037, -58.3816, "America/Argentina/Buenos_Aires"),
    LONDON("london", "LON", "ロンドン", "ろんどん", "London", 51.5074, -0.1278, "Europe/London"),
    PARIS("paris", "PAR", "パリ", "ぱり", "Paris", 48.8566, 2.3522, "Europe/Paris"),
    BERLIN("berlin", "BER", "ベルリン", "べるりん", "Berlin", 52.52, 13.405, "Europe/Berlin"),
    HELSINKI("helsinki", "HEL", "ヘルシンキ", "へるしんき", "Helsinki", 60.1699, 24.9384, "Europe/Helsinki"),
    ISTANBUL("istanbul", "IST", "イスタンブール", "いすたんぶーる", "Istanbul", 41.0082, 28.9784, "Europe/Istanbul"),
    CAIRO("cairo", "CAI", "カイロ", "かいろ", "Cairo", 30.0444, 31.2357, "Africa/Cairo"),
    JOHANNESBURG("johannesburg", "JNB", "ヨハネスブルク", "よはねすぶるく", "Johannesburg", -26.2041, 28.0473, "Africa/Johannesburg"),
    NAIROBI("nairobi", "NBO", "ナイロビ", "ないろび", "Nairobi", -1.2921, 36.8219, "Africa/Nairobi"),
    DUBAI("dubai", "DXB", "ドバイ", "どばい", "Dubai", 25.2048, 55.2708, "Asia/Dubai"),
    DELHI("delhi", "DEL", "デリー", "でりー", "Delhi", 28.6139, 77.209, "Asia/Kolkata"),
    DHAKA("dhaka", "DAC", "ダッカ", "だっか", "Dhaka", 23.8103, 90.4125, "Asia/Dhaka"),
    BANGKOK("bangkok", "BKK", "バンコク", "ばんこく", "Bangkok", 13.7563, 100.5018, "Asia/Bangkok"),
    SINGAPORE("singapore", "SIN", "シンガポール", "しんがぽーる", "Singapore", 1.3521, 103.8198, "Asia/Singapore"),
    BEIJING("beijing", "BJS", "北京", "ぺきん", "Beijing", 39.9042, 116.4074, "Asia/Shanghai"),
    SEOUL("seoul", "SEL", "ソウル", "そうる", "Seoul", 37.5665, 126.978, "Asia/Seoul"),
    PERTH("perth", "PER", "パース", "ぱーす", "Perth", -31.9505, 115.8605, "Australia/Perth"),
    ADELAIDE("adelaide", "ADL", "アデレード", "あでれーど", "Adelaide", -34.9285, 138.6007, "Australia/Adelaide"),
    SYDNEY("sydney", "SYD", "シドニー", "しどにー", "Sydney", -33.8688, 151.2093, "Australia/Sydney"),
    AUCKLAND("auckland", "AKL", "オークランド", "おーくらんど", "Auckland", -36.8485, 174.7633, "Pacific/Auckland"),
    TOKYO("tokyo", "東京", "東京", "とうきょう", "Tokyo", 35.6762, 139.6503, "Asia/Tokyo");

    static final String HOME_PREF = "homeCity";
    private static final List<City> HOME_CHOICES;
    static {
      List<City> choices = new ArrayList<>();
      for (City city : values()) if (city != TOKYO) choices.add(city);
      HOME_CHOICES = Collections.unmodifiableList(choices);
    }
    final String id, shortName, japanese, reading, english;
    final double lat, lon;
    final ZoneId zone;
    City(String id, String shortName, String japanese, String reading, String english,
        double lat, double lon, String zone) {
      this.id = id; this.shortName = shortName; this.japanese = japanese;
      this.reading = reading; this.english = english;
      this.lat = lat; this.lon = lon;
      this.zone = ZoneId.of(zone);
    }
    static List<City> homeChoices() { return HOME_CHOICES; }
    static City homeForId(String id) {
      for (City city : HOME_CHOICES) if (city.id.equals(id)) return city;
      return ATLANTA;
    }
    static City selected(boolean tokyo) { return selected(tokyo, ATLANTA); }
    static City selected(boolean tokyo, City home) {
      return tokyo ? TOKYO : home == null || home == TOKYO ? ATLANTA : home;
    }
    static City matching(double lat, double lon) {
      return matching(lat, lon, ATLANTA);
    }
    static City matching(double lat, double lon, City home) {
      if (TOKYO.includes(lat, lon)) return TOKYO;
      City primary = selected(false, home);
      if (primary.includes(lat, lon)) return primary;
      return null;
    }

    private boolean includes(double lat, double lon) {
      return Math.abs(lat - this.lat) < 1.5 && Math.abs(lon - this.lon) < 1.5;
    }
  }

  static String endpoint(City home) {
    City primary = City.selected(false, home), tokyo = City.TOKYO;
    return "https://api.open-meteo.com/v1/forecast?latitude=" + primary.lat + "," + tokyo.lat
        + "&longitude=" + primary.lon + "," + tokyo.lon
        + "&current=temperature_2m,weather_code&temperature_unit=celsius&timezone=UTC&timeformat=unixtime";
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
