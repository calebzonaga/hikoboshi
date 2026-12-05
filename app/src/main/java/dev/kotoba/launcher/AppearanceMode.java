package dev.kotoba.launcher;

import java.time.ZoneId;

/** Stable saved appearance values; OLED is opt-in and independent of Android's mode. */
final class AppearanceMode {
  static final String DARK = "dark";
  static final String LIGHT = "light";
  static final String SYSTEM = "system";
  static final String LEGACY_OLED_MODE = "oled";
  static final String OLED_PREF = "oledBlack";
  static final String DAY_NIGHT = "dayNight";
  static final String DEFAULT = DAY_NIGHT;
  static final int BLACK = 0xff000000;

  private AppearanceMode() {}

  static boolean isLight(String mode, boolean androidIsLight, int selectedHour) {
    if (DAY_NIGHT.equals(mode)) return DayPart.at(selectedHour) != DayPart.NIGHT;
    return LIGHT.equals(mode) || (SYSTEM.equals(mode) && androidIsLight);
  }

  static ZoneId clockZone(String mode, boolean tokyo, ZoneId deviceZone) {
    return clockZone(mode, tokyo, deviceZone, null);
  }

  static ZoneId clockZone(String mode, boolean tokyo, ZoneId deviceZone, HomeWeather.City home) {
    if (tokyo || home != null || DAY_NIGHT.equals(mode)) return HomeWeather.City.selected(tokyo, home).zone;
    return deviceZone;
  }

  static boolean isLegacyOled(String mode) {
    return LEGACY_OLED_MODE.equals(mode);
  }

  static boolean usesOled(boolean light, boolean enabled) {
    return !light && enabled;
  }

  static int surface(boolean oled, int regularColor) {
    return oled ? BLACK : regularColor;
  }

  static int dialogScrim(boolean nested, int top, int bottom) {
    int alpha = nested ? 0x72000000 : 0x99000000;
    return isPureBlackSurface(top, bottom) ? alpha : alpha | 0x00091118;
  }

  static boolean isPureBlackSurface(int top, int bottom) {
    return top == BLACK && bottom == BLACK;
  }
}
