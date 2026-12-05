package dev.kotoba.launcher;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;

final class AppearanceModeTest {
  private static void check(boolean value, String message) {
    if (!value) throw new AssertionError(message);
  }

  public static void main(String[] args) {
    check(AppearanceMode.DEFAULT.equals(AppearanceMode.DAY_NIGHT), "New installs use the time-based mode");
    check(AppearanceMode.isLight(AppearanceMode.DEFAULT, false, 10)
        && !AppearanceMode.isLight(AppearanceMode.DEFAULT, true, 22), "Default follows city time, not Android");
    int blueGray = 0xff242e37;
    int inkBlack = 0xff292a2d;
    for (boolean androidIsLight : new boolean[] {false, true}) {
      for (int hour = 0; hour < 24; hour++) {
        check(!AppearanceMode.isLight(AppearanceMode.LEGACY_OLED_MODE, androidIsLight, hour), "OLED ignores system light");
        check(!AppearanceMode.isLight(AppearanceMode.DARK, androidIsLight, hour), "Dark remains dark");
        check(AppearanceMode.isLight(AppearanceMode.LIGHT, androidIsLight, hour), "Light remains light");
        check(AppearanceMode.isLight(AppearanceMode.SYSTEM, androidIsLight, hour) == androidIsLight,
            "System still follows Android");
        check(AppearanceMode.isLight(AppearanceMode.DAY_NIGHT, androidIsLight, hour)
            == (hour >= 5 && hour < 18), "City mode daylight boundary at hour " + hour);
      }
    }
    ZoneId device = ZoneId.of("America/Los_Angeles");
    ZoneId atlanta = AppearanceMode.clockZone(AppearanceMode.DAY_NIGHT, false, device);
    ZoneId tokyo = AppearanceMode.clockZone(AppearanceMode.DAY_NIGHT, true, device);
    check(atlanta.equals(ZoneId.of("America/New_York")), "City mode Atlanta is not device time");
    check(tokyo.equals(ZoneId.of("Asia/Tokyo")), "City mode Tokyo stays on Japan time");
    check(AppearanceMode.clockZone(AppearanceMode.SYSTEM, false, device).equals(device),
        "Existing local time is kept in other modes");
    check(AppearanceMode.clockZone(AppearanceMode.DARK, true, device).equals(tokyo),
        "Existing Tokyo selection is kept in other modes");
    HomeWeather.City london = HomeWeather.City.LONDON, delhi = HomeWeather.City.DELHI;
    check(AppearanceMode.clockZone(AppearanceMode.SYSTEM, false, device, london).equals(london.zone),
        "An explicitly selected home city controls the clock even in manual appearance modes");
    check(AppearanceMode.clockZone(AppearanceMode.DAY_NIGHT, true, device, london).equals(tokyo),
        "An explicit home city never changes Tokyo's zone");
    check(AppearanceMode.clockZone(AppearanceMode.DAY_NIGHT, false, device, delhi).equals(delhi.zone)
        && Instant.EPOCH.atZone(delhi.zone).getOffset().getTotalSeconds() == 19_800,
        "Half-hour home zones retain the real offset");
    checkAtBoundary("2026-01-05T05:00:00Z", london.zone, true);
    checkAtBoundary("2026-07-05T04:00:00Z", london.zone, true);
    Instant split = Instant.parse("2026-12-05T19:00:00Z");
    check(daylight(split.atZone(atlanta)), "Atlanta is light while Tokyo is dark");
    check(!daylight(split.atZone(tokyo)), "Tokyo is dark at the same instant");
    checkAtBoundary("2026-12-05T10:00:00Z", atlanta, true);
    checkAtBoundary("2026-12-05T23:00:00Z", atlanta, false);
    checkAtBoundary("2026-07-05T09:00:00Z", atlanta, true);
    checkAtBoundary("2026-07-05T22:00:00Z", atlanta, false);
    checkAtBoundary("2026-12-04T20:00:00Z", tokyo, true);
    checkAtBoundary("2026-12-05T09:00:00Z", tokyo, false);
    check(AppearanceMode.isLegacyOled("oled") && !AppearanceMode.isLegacyOled("dark")
        && !AppearanceMode.isLegacyOled(AppearanceMode.DAY_NIGHT), "Only the old OLED mode needs migration");
    for (String mode : new String[] {AppearanceMode.LIGHT, AppearanceMode.DARK,
        AppearanceMode.SYSTEM, AppearanceMode.DAY_NIGHT}) {
      for (boolean systemLight : new boolean[] {false, true}) {
        for (int hour = 0; hour < 24; hour++) {
          boolean light = AppearanceMode.isLight(mode, systemLight, hour);
          int normal = light ? 0xffedf4fa : blueGray;
          check(AppearanceMode.surface(AppearanceMode.usesOled(light, false), normal) == normal,
              "OLED off preserves the chosen base palette");
          check(AppearanceMode.surface(AppearanceMode.usesOled(light, true), normal)
              == (light ? normal : 0xff000000), "OLED applies only in the dark phase");
        }
      }
    }
    check(AppearanceMode.usesOled(daylight(split.atZone(tokyo)), true)
        && !AppearanceMode.usesOled(daylight(split.atZone(atlanta)), true),
        "At the same instant OLED follows the selected city’s dark phase");
    check(AppearanceMode.surface(false, inkBlack) == inkBlack, "Ink black stays distinct");
    check(AppearanceMode.isPureBlackSurface(0xff000000, 0xff000000), "No sheen on a pure black fill");
    check(!AppearanceMode.isPureBlackSurface(0xff000000, 0x00000000), "Transparency is not black");
    check(!AppearanceMode.isPureBlackSurface(0xff000000, inkBlack), "Gradient still uses sheen");
    check(AppearanceMode.dialogScrim(false, 0xff000000, 0xff000000) == 0x99000000,
        "The first dialog cannot lift OLED black");
    check(AppearanceMode.dialogScrim(true, 0xff000000, 0xff000000) == 0x72000000,
        "Nested dialogs cannot lift OLED black");
    check(AppearanceMode.dialogScrim(false, blueGray, inkBlack) == 0x99091118,
        "Normal dialog tint is unchanged");
    check(AppearanceMode.dialogScrim(true, blueGray, inkBlack) == 0x72091118,
        "Normal nested dialog tint is unchanged");
    for (int theme = 0; theme < 4; theme++) {
      int[] p = NightPalette.dark(theme);
      check(AppIconPalette.contrast(p[1], p[0]) > 1.55, "Raised surfaces stand out from canvas");
      check(AppIconPalette.contrast(p[6], p[1]) > 4.5, "Secondary text holds on a raised surface");
      check(AppIconPalette.contrast(NightPalette.oledInsetRim(p[3]), 0xff000000)
          > AppIconPalette.contrast(NightPalette.oledDivider(p[3]), 0xff000000),
          "OLED rim outranks subtle divider");
      check(AppIconPalette.contrast(NightPalette.accent(theme), 0xff000000)
          > AppIconPalette.contrast(NightPalette.oledInsetRim(p[3]), 0xff000000),
          "OLED selected state outranks resting rim");
    }
    checkThemePreviews();
    System.out.println("Appearance checks passed, including city boundaries, DST, and the independent OLED toggle.");
  }

  private static void checkThemePreviews() {
    for (boolean light : new boolean[] {false, true}) {
      for (boolean oled : new boolean[] {false, true}) {
        java.util.Set<Integer> hues = new java.util.HashSet<>();
        java.util.Set<Integer> faces = new java.util.HashSet<>();
        for (int i = 0; i < 4; i++) {
          int[] colors = ThemePalette.colors(i, light);
          ThemePalette.Preview p = ThemePalette.preview(i, light, oled);
          check(p.top == AppearanceMode.surface(oled && !light, colors[1])
              && p.bottom == AppearanceMode.surface(oled && !light, colors[2]), "Uses target palette");
          hues.add(p.accent);
          faces.add(p.bottom);
          for (int ink : new int[] {p.ink, p.reading, p.marker})
            check(AppIconPalette.contrast(ink, p.top) >= 4.5
                && AppIconPalette.contrast(ink, p.bottom) >= 4.5, "Readable preview labels and markers");
        }
        check(hues.size() == 4, "Each theme has a distinct preview accent");
        check(faces.size() == (oled && !light ? 1 : 4), "Only OLED uses a shared black face");
      }
    }
  }

  private static boolean daylight(ZonedDateTime selectedTime) {
    return AppearanceMode.isLight(AppearanceMode.DAY_NIGHT, false, selectedTime.getHour());
  }

  private static void checkAtBoundary(String utc, ZoneId zone, boolean becomesLight) {
    Instant transition = Instant.parse(utc);
    check(daylight(transition.minusSeconds(1).atZone(zone)) != becomesLight,
        "Keeps the previous theme just before " + utc);
    check(daylight(transition.atZone(zone)) == becomesLight, "Changes theme at " + utc);
  }
}
