package dev.kotoba.launcher;

/** Theme roles for dark material and contrasted OLED edges. Light does not use these. */
final class NightPalette {
  private static final int[][] DARK = {
      // canvas, raised top, raised bottom, rim, inset, primary text, secondary text
      {0xff141e2b, 0xff394d63, 0xff25364a, 0xff6489a8, 0xff202e40, 0xffedf5fd, 0xffbacddd},
      {0xff191b23, 0xff414653, 0xff2c313d, 0xff7a84a3, 0xff232734, 0xfff0f1fa, 0xffc5cbdc},
      {0xff141f20, 0xff334d4b, 0xff243834, 0xff628f87, 0xff1d302d, 0xffeff8f6, 0xffb9d0cb},
      {0xff231c20, 0xff51433e, 0xff38302f, 0xffa08573, 0xff2f2526, 0xfff9f0e9, 0xffd8c4b7}
  };
  private static final int[] ACCENT = {0xffa7ddfb, 0xffc1c9ff, 0xffa6e1cb, 0xffffd3a9};

  private NightPalette() {}

  static int[] dark(int theme) { return DARK[theme].clone(); }

  static int accent(int theme) { return ACCENT[theme]; }

  static int oledInsetRim(int edge) { return scale(edge, .76f); }

  static int oledDivider(int edge) { return scale(edge, .57f); }

  private static int scale(int color, float strength) {
    return 0xff000000 | (Math.round((color >> 16 & 255) * strength) << 16)
        | (Math.round((color >> 8 & 255) * strength) << 8)
        | Math.round((color & 255) * strength);
  }
}
