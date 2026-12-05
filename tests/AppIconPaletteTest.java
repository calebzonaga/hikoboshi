package dev.kotoba.launcher;

import java.util.HashSet;
import java.util.Set;

public final class AppIconPaletteTest {
  public static void main(String[] args) {
    Set<Integer> accents = new HashSet<>();
    for (int i = 0; i < 100; i++) {
      String pkg = "example.launcher.test" + i;
      int accent = AppIconPalette.accent(pkg);
      if (accent != AppIconPalette.accent(pkg)) throw new AssertionError("Package hue must be stable");
      accents.add(accent);
    }
    if (accents.size() != 9) throw new AssertionError("All nine console hues should be used");
    for (String pkg : new String[] {"com.spotify.music", "com.google.android.youtube", "com.ichi2.anki",
        "com.renshuu.renshuu_org", "com.android.chrome", "com.android.settings"})
      accents.add(AppIconPalette.accent(pkg));

    for (int accent : accents) {
      AppIconPalette.Face light = AppIconPalette.face(accent, 0xff71808f, false);
      if (AppIconPalette.contrast(light.ink, light.top) < 4.5
          || AppIconPalette.contrast(light.ink, light.base) < 4.5)
        throw new AssertionError("Keep strong glyph contrast across the vivid icon");
      AppIconPalette.Face channel = AppIconPalette.favoriteFace(accent, 0xff71808f, false);
      if (AppIconPalette.contrast(channel.top, 0xff000000) < 18
          || AppIconPalette.contrast(channel.top, channel.base) < 1.20
          || AppIconPalette.contrast(channel.ink, channel.base) < 4.5)
        throw new AssertionError("Home Favorites should have a bright center, shaded base and legible ink");
      checkGlow(light, accent, true);
      checkGlow(channel, accent, true);
      AppIconPalette.Face channelOled = AppIconPalette.favoriteFace(accent, 0xff71808f, true);
      if (channelOled.top != 0xff000000 || channelOled.base != 0xff000000
          || AppIconPalette.contrast(channelOled.ink, channelOled.base) < 4.5)
        throw new AssertionError("Home Favorites must also preserve pure black under OLED");
      checkGlow(channelOled, accent, false);
      for (int theme = 0; theme < 4; theme++) {
        int[] dark = NightPalette.dark(theme);
        for (boolean favorite : new boolean[] {false, true}) {
          AppIconPalette.Face shaded = AppIconPalette.darkFace(accent, dark[1], dark[2], dark[3], favorite);
          if (AppIconPalette.contrast(shaded.ink, shaded.top) < 4.5
              || AppIconPalette.contrast(shaded.ink, shaded.base) < 4.5)
            throw new AssertionError("Dark icon glyph must stay legible");
          checkGlow(shaded, accent, false);
        }
      }
      AppIconPalette.Face oled = AppIconPalette.face(accent, 0xff71808f, true);
      if (oled.top != 0xff000000 || oled.base != 0xff000000
          || AppIconPalette.contrast(oled.ink, oled.base) < 4.5)
        throw new AssertionError("OLED face stays black with a legible accent glyph");
      checkGlow(oled, accent, false);
    }
    System.out.println("Icon palette: stable hues, shaded Favorites channels, neon pigment, foreground contrast and OLED checks passed");
  }

  private static void checkGlow(AppIconPalette.Face face, int accent, boolean light) {
    int halo = AppIconPalette.neonHalo(face, accent, light);
    int strength = halo >>> 24;
    if ((halo & 0xffffff) != (accent & 0xffffff) || strength < 16 || strength > (light ? 33 : 65))
      throw new AssertionError("Glow should have the app hue and obey the theme intensity limit");
    for (int stop : new int[] {face.top, face.base}) {
      int composited = 0xff000000;
      for (int shift = 0; shift <= 16; shift += 8) {
        int value = ((stop >>> shift & 255) * (255 - strength) + (accent >>> shift & 255) * strength + 127) / 255;
        composited |= value << shift;
      }
      if (AppIconPalette.contrast(face.ink, composited) < 4.5)
        throw new AssertionError("The brightest part of the halo must not reduce glyph contrast below 4.5");
    }
  }
}
