package dev.kotoba.launcher;

/** A quiet reference-paper palette, separate from launcher Search. */
final class JishoDesk {
  static final JishoDesk PAPER = new JishoDesk(0xfffff5e6, 0xfff6e9d5, 0xff30241b,
      0xff615247, 0xff7f3821, 0xffd6b998, 0xfffff4e1);
  static final JishoDesk INK = new JishoDesk(0xff19202a, 0xff242c36, 0xfff5ece1,
      0xffc3b7a8, 0xfff4bd84, 0xff57493d, 0xff2a1a12);
  static final JishoDesk OLED = new JishoDesk(0xff000000, 0xff120f12, 0xfff7eee3,
      0xffc7bbad, 0xfff4bd84, 0xff504036, 0xff2a1a12);

  final int page, field, ink, muted, accent, rule, tabInk;

  private JishoDesk(int page, int field, int ink, int muted, int accent, int rule, int tabInk) {
    this.page = page;
    this.field = field;
    this.ink = ink;
    this.muted = muted;
    this.accent = accent;
    this.rule = rule;
    this.tabInk = tabInk;
  }

  static JishoDesk palette(boolean light, boolean oledBlack) {
    return light ? PAPER : oledBlack ? OLED : INK;
  }
}
