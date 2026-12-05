package dev.kotoba.launcher;

/** Original punchy console colors; the same package keeps its hue across every app list. */
final class AppIconPalette {
  private static final int INK = 0xff142036;
  private static final int WHITE = 0xffffffff;
  private static final int[] ACCENTS = {
      0xff29c6ee, 0xffffd338, 0xffff7350, 0xfff66eab,
      0xffa785f3, 0xff49d68a, 0xffa6d94a, 0xff54a0fa, 0xffffa841
  };

  static final class Face {
    final int top, base, rim, ink;

    Face(int top, int base, int rim, int ink) {
      this.top = top;
      this.base = base;
      this.rim = rim;
      this.ink = ink;
    }
  }

  private AppIconPalette() {}

  static int accent(String pkg) {
    switch (pkg) {
      case "com.spotify.music": return 0xff31d175;
      case "com.google.android.youtube": return 0xffff666f;
      case "com.ichi2.anki": return 0xff4faaf8;
      case "com.renshuu.renshuu_org": return 0xffffa24f;
      case "com.android.chrome": return 0xffffcc42;
      case "com.android.settings": return 0xff8b9ff0;
      default: return ACCENTS[Math.floorMod(pkg.hashCode(), ACCENTS.length)];
    }
  }

  static Face face(int accent, int edge, boolean oled) {
    int rim = mix(edge, accent, .83f);
    if (oled) return new Face(0xff000000, 0xff000000, rim, mix(accent, WHITE, .30f));
    // A lighter top catches the console-style bevel. Keep dark ink legible even on the
    // quieter foot of the tile, not just on the highlight.
    int top = mix(accent, WHITE, .32f);
    int base = mix(accent, INK, .09f);
    while (contrast(INK, base) < 4.65) base = mix(base, WHITE, .13f);
    return new Face(top, base, rim, INK);
  }

  static Face favoriteFace(int accent, int edge, boolean oled) {
    // Home reads like a set of softly shaded console channels, not a wall of candy colors.
    // Reserve each app's hue for its ink and the rim, with a near-white central face.
    int neutralRim = mix(0xff7890a3, edge, .26f);
    if (oled) return new Face(0xff000000, 0xff000000, mix(neutralRim, accent, .28f),
        mix(accent, 0xffe2ebf5, .48f));
    return new Face(mix(0xfffbfdff, accent, .04f), mix(0xffcddae5, accent, .065f),
        mix(neutralRim, accent, .22f), mix(INK, accent, .32f));
  }

  static Face darkFace(int accent, int top, int base, int edge, boolean favorite) {
    return new Face(mix(top, accent, favorite ? .10f : .19f),
        mix(base, accent, favorite ? .055f : .10f),
        mix(edge, accent, favorite ? .21f : .41f),
        mix(accent, 0xfff0f7ff, .80f));
  }

  /** Glow pigment at the tile center. Cap it to preserve the original glyph contrast. */
  static int neonHalo(Face face, int accent, boolean light) {
    int strength = light ? 33 : 65;
    while (strength > 0 && (contrast(face.ink, mix(face.top, accent, strength / 255f)) < 4.5
        || contrast(face.ink, mix(face.base, accent, strength / 255f)) < 4.5)) strength--;
    return (strength << 24) | (accent & 0x00ffffff);
  }

  static double contrast(int a, int b) {
    double x = luminance(a), y = luminance(b);
    return (Math.max(x, y) + .05) / (Math.min(x, y) + .05);
  }

  private static double luminance(int rgb) {
    return .2126 * linear(rgb >> 16 & 255) + .7152 * linear(rgb >> 8 & 255) + .0722 * linear(rgb & 255);
  }

  private static double linear(int channel) {
    double v = channel / 255.0;
    return v <= .04045 ? v / 12.92 : Math.pow((v + .055) / 1.055, 2.4);
  }

  private static int mix(int a, int b, float amount) {
    int r = Math.round((a >> 16 & 255) * (1f - amount) + (b >> 16 & 255) * amount);
    int g = Math.round((a >> 8 & 255) * (1f - amount) + (b >> 8 & 255) * amount);
    int blue = Math.round((a & 255) * (1f - amount) + (b & 255) * amount);
    return 0xff000000 | r << 16 | g << 8 | blue;
  }
}
