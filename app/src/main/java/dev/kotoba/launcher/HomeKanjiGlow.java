package dev.kotoba.launcher;

import java.time.DayOfWeek;

/** Semantic pigments for the three Home date markers, independent of the active theme accent. */
final class HomeKanjiGlow {
  static final int NONE = 0;

  private HomeKanjiGlow() {}

  static int season(String kanji) {
    switch (kanji) {
      case "春": return 0xfff67fb5; // Sakura pink.
      case "夏": return 0xff55e392; // Summer green.
      case "秋": return 0xffff9858; // Maple orange.
      case "冬": return 0xffa4d9ff; // Winter ice.
      default: return NONE;
    }
  }

  static int weekday(DayOfWeek day) {
    switch (day) {
      case MONDAY: return 0xffacd4ff;
      case TUESDAY: return 0xffff8170;
      case WEDNESDAY: return 0xff62def2;
      case THURSDAY: return 0xff71e397;
      case FRIDAY: return 0xffffd47a;
      case SATURDAY: return 0xffd3a8ff;
      case SUNDAY: return 0xffff8eae;
      default: return NONE;
    }
  }

  static int dayPart(DayPart part) {
    switch (part) {
      case MORNING: return 0xffff987e; // Sunrise coral.
      case AFTERNOON: return 0xffffd264; // Golden daylight.
      case NIGHT: return 0xffa99aff; // Indigo dusk.
      default: return NONE;
    }
  }

  static int weather(HomeWeather.Condition condition) {
    switch (condition) {
      case CLEAR: return 0xffffbc40;
      case CLOUDY: return 0xff8d9db9;
      case FOG: return 0xff8fdbc7;
      case RAIN: return 0xff61a8ff;
      case SNOW: return 0xffc4efff;
      case THUNDER: return 0xffd984ff;
      default: return NONE;
    }
  }

  static int shadow(int tint, boolean light) {
    return tint == NONE ? 0 : (tint & 0xffffff) | ((light ? 90 : 155) << 24);
  }

  static int ink(int tint, boolean light, int foreground, int top, int bottom) {
    if (tint == NONE) return foreground;
    // Keep a sharp, readable character inside the blur, even on the palest backgrounds.
    for (int strength = light ? 32 : 77; strength > 0; strength -= 4) {
      int result = 0xff000000;
      for (int shift = 0; shift <= 16; shift += 8) {
        int value = ((foreground >>> shift & 255) * (100 - strength)
            + (tint >>> shift & 255) * strength + 50) / 100;
        result |= value << shift;
      }
      if (AppIconPalette.contrast(result, top) >= 4.5
          && AppIconPalette.contrast(result, bottom) >= 4.5) return result;
    }
    return foreground;
  }
}
