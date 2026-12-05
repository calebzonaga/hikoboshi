package dev.kotoba.launcher;

/** One palette source for the live theme and its Appearance selector preview. */
final class ThemePalette {
  private static final int[][] DAY = {
      {0xffe4ebef, 0xfff5f9fb, 0xffbacbd6, 0xff91a6b4, 0xffd1dce3, 0xff253d4c, 0xff4c6371},
      {0xffe9e9e7, 0xfffafafa, 0xffcacbcd, 0xff9b9da2, 0xffd9d9d8, 0xff292c30, 0xff5d6067},
      {0xffe4ebe5, 0xfff5faf5, 0xffbccfc1, 0xff91aa9b, 0xffd0ddd3, 0xff29443b, 0xff536c60},
      {0xffeee8df, 0xfffff9ef, 0xffd4c5b3, 0xffb6a38d, 0xffe3d8c9, 0xff4a3b2d, 0xff77634f}
    };
  private static final int[] DAY_ACCENT = {0xff356581, 0xff525771, 0xff315f50, 0xff77552d};

  private ThemePalette() {}

  static int[] colors(int index, boolean light) {
    return light ? DAY[index].clone() : NightPalette.dark(index);
  }

  static int accent(int index, boolean light) {
    return light ? DAY_ACCENT[index] : NightPalette.accent(index);
  }

  static Preview preview(int index, boolean light, boolean oled) {
    return new Preview(colors(index, light), accent(index, light), oled && !light);
  }

  static final class Preview {
    final int top, bottom, edge, accent, ink, reading, marker;

    Preview(int[] colors, int accent, boolean oled) {
      top = AppearanceMode.surface(oled, colors[1]);
      bottom = AppearanceMode.surface(oled, colors[2]);
      edge = colors[3];
      ink = colors[5];
      this.accent = accent;
      reading = contrastOr(colors[6], ink);
      marker = contrastOr(accent, ink);
    }

    private int contrastOr(int preferred, int fallback) {
      return AppIconPalette.contrast(preferred, top) >= 4.5
          && AppIconPalette.contrast(preferred, bottom) >= 4.5 ? preferred : fallback;
    }
  }
}
