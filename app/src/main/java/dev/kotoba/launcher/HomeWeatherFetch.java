package dev.kotoba.launcher;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Fetch only the selected Home city and Tokyo; no device location, identifiers, or API key. */
final class HomeWeatherFetch {
  static EnumMap<HomeWeather.City, HomeWeather.Reading> fetch(long now) throws IOException, JSONException {
    return fetch(HomeWeather.City.ATLANTA, now);
  }

  static EnumMap<HomeWeather.City, HomeWeather.Reading> fetch(HomeWeather.City home, long now) throws IOException, JSONException {
    HttpURLConnection request = (HttpURLConnection) new URL(HomeWeather.endpoint(home)).openConnection();
    request.setConnectTimeout(5000);
    request.setReadTimeout(5000);
    request.setInstanceFollowRedirects(false);
    request.setRequestProperty("Accept", "application/json");
    try {
      if (request.getResponseCode() != HttpURLConnection.HTTP_OK) throw new IOException("Weather unavailable");
      try (InputStream in = request.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
        byte[] buffer = new byte[4096];
        for (int n; (n = in.read(buffer)) != -1; ) {
          if (out.size() + n > 48 * 1024) throw new IOException("Oversized weather response");
          out.write(buffer, 0, n);
        }
        return parse(new String(out.toByteArray(), StandardCharsets.UTF_8), home, now);
      }
    } finally {
      request.disconnect();
    }
  }

  static EnumMap<HomeWeather.City, HomeWeather.Reading> parse(String json, long now) throws JSONException {
    return parse(json, HomeWeather.City.ATLANTA, now);
  }

  static EnumMap<HomeWeather.City, HomeWeather.Reading> parse(String json, HomeWeather.City home, long now) throws JSONException {
    EnumMap<HomeWeather.City, HomeWeather.Reading> readings = new EnumMap<>(HomeWeather.City.class);
    JSONArray list = new JSONArray(json);
    for (int i = 0; i < list.length(); i++) {
      JSONObject location = list.optJSONObject(i);
      if (location == null) continue;
      HomeWeather.City city = HomeWeather.City.matching(location.optDouble("latitude"),
          location.optDouble("longitude"), home);
      JSONObject current = location.optJSONObject("current");
      if (city == null || current == null) continue;
      double temp = current.optDouble("temperature_2m");
      long seconds = current.optLong("time");
      if (!Double.isFinite(temp) || temp < -100 || temp > 70 || seconds <= 0
          || seconds > (now + 20 * 60_000L) / 1000L) continue;
      HomeWeather.Reading reading = new HomeWeather.Reading(current.optInt("weather_code", -1),
          (int) Math.round(temp), seconds * 1000L);
      if (reading.usable(now)) readings.put(city, reading);
    }
    return readings;
  }
}
