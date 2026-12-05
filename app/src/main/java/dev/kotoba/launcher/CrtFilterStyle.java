package dev.kotoba.launcher;

/** Display bounds and a dark-only palette; opaque OLED black stays black. */
final class CrtFilterStyle {
  static final boolean DEFAULT_ENABLED = true;
  static final int SCANLINE = 0x14000000;
  static final int CORNER = 0x29000000;
  private CrtFilterStyle() {}

  static int periodPixels(float density) {
    return Math.max(3, Math.min(8, Math.round(density * 2.35f)));
  }
}
