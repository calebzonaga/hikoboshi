package dev.kotoba.launcher;

import java.util.HashSet;
import java.util.Set;

final class HomeKanjiGlowTest {
  public static void main(String[] args) {
    Set<Integer> all = new HashSet<>();
    for (String season : new String[] {"春", "夏", "秋", "冬"}) unique(all, HomeKanjiGlow.season(season));
    for (DayPart part : DayPart.values()) unique(all, HomeKanjiGlow.dayPart(part));
    for (HomeWeather.Condition weather : HomeWeather.Condition.values()) {
      int tint = HomeKanjiGlow.weather(weather);
      if (weather != HomeWeather.Condition.UNAVAILABLE) unique(all, tint);
      else if (tint != HomeKanjiGlow.NONE || HomeKanjiGlow.shadow(tint, false) != 0)
        throw new AssertionError("Unavailable weather must stay neutral");
    }
    for (java.time.DayOfWeek day : java.time.DayOfWeek.values())
      unique(all, HomeKanjiGlow.weekday(day));
    for (int theme = 0; theme < 4; theme++) {
      for (boolean light : new boolean[] {false, true}) {
        int[] colors = ThemePalette.colors(theme, light);
        for (int tint : all) {
          verify(tint, light, colors[5], colors[4], colors[0]);
          if (!light) verify(tint, false, colors[5], 0xff000000, 0xff000000);
        }
      }
    }
    System.out.println("20 unique Home glow hues, neutral missing weather, and Light/Dark/OLED contrast passed.");
  }

  private static void unique(Set<Integer> all, int tint) {
    if (tint == HomeKanjiGlow.NONE || !all.add(tint))
      throw new AssertionError("Each known state needs its own tint");
  }

  private static void verify(int tint, boolean light, int fg, int top, int bottom) {
    int ink = HomeKanjiGlow.ink(tint, light, fg, top, bottom);
    if (AppIconPalette.contrast(ink, top) < 4.5 || AppIconPalette.contrast(ink, bottom) < 4.5)
      throw new AssertionError("Marker contrast");
    int shadow = HomeKanjiGlow.shadow(tint, light);
    if ((shadow & 0xffffff) != (tint & 0xffffff)
        || (HomeKanjiGlow.shadow(tint, true) >>> 24) >= (HomeKanjiGlow.shadow(tint, false) >>> 24))
      throw new AssertionError("Light should use the same hue at lower intensity");
    if ((shadow >>> 24) > (light ? 100 : 160))
      throw new AssertionError("The glow must stay subordinate to the main clock");
  }
}
