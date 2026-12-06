package dev.kotoba.launcher;

/** Five hand-built silhouettes for late-steam and early self-propelled stock. */
final class TrainFleetClassic {
  private static final int INK = 0xff242938, STEEL = 0xff526073, GLASS = 0xffb8e0e6,
      LIGHT = 0xffffe2a2, WHITE = 0xffeaf3ee, BRASS = 0xffb78649;

  private TrainFleetClassic() {}

  static int[] pixels(TrainRoster.Model model) {
    TrainFleetPixels.Sprite s = new TrainFleetPixels.Sprite();
    s.shadow();
    switch (model) {
      case STEAM_MOGUL: steam(s); break;
      case SNOW_PLOW: plow(s); break;
      case WOODEN_INTERURBAN: trolley(s); break;
      case DESERT_RAILCAR: railcar(s); break;
      case NIGHT_SLEEPER: sleeper(s); break;
      default: throw new IllegalArgumentException("Not a classic fleet model: " + model);
    }
    return s.finish();
  }

  private static void steam(TrainFleetPixels.Sprite s) {
    int iron = 0xff292c31, steel = 0xff45494a, red = 0xff993c31;
    s.rect(4, 7, 21, 13, iron);                     // coal tender
    s.rect(5, 6, 19, 8, steel);
    s.rect(7, 5, 16, 7, INK);
    s.rect(20, 11, 27, 13, steel);                  // drawbar
    s.rect(25, 4, 37, 13, iron);                   // box cab
    s.rect(23, 3, 38, 5, red);
    s.rect(28, 6, 33, 9, LIGHT);
    s.rect(36, 7, 57, 12, steel);                  // boiler and stepped nose
    s.rect(39, 6, 54, 8, iron);
    s.rect(45, 4, 48, 7, BRASS);
    s.rect(52, 3, 55, 7, INK);                    // tall stack
    s.rect(51, 2, 56, 4, iron);
    s.rect(56, 8, 59, 12, iron);
    s.rect(59, 8, 61, 10, LIGHT);
    s.rect(4, 12, 21, 13, BRASS);
    s.rect(24, 12, 61, 14, red);
    s.rect(58, 13, 63, 15, iron);                  // two-step pilot
    s.rect(61, 14, 65, 15, BRASS);
    s.wheels(8, 15, 57);
    for (int x = 30; x <= 47; x += 8) {
      s.rect(x + 1, 12, x + 6, 17, INK);
      s.rect(x, 13, x + 7, 16, INK);
      s.rect(x + 2, 13, x + 5, 16, red);
      s.rect(x + 3, 14, x + 4, 15, LIGHT);
    }
    s.rect(33, 14, 50, 15, BRASS);                // side rod
  }

  private static void plow(TrainFleetPixels.Sprite s) {
    int orange = 0xffd46522, trim = 0xfff89941, blade = 0xff4d718a;
    s.rect(3, 7, 39, 13, orange);
    s.rect(5, 6, 36, 8, trim);
    s.rect(39, 3, 51, 13, orange);
    s.rect(40, 2, 50, 4, WHITE);
    s.rect(42, 5, 46, 8, GLASS);
    s.rect(48, 5, 51, 8, GLASS);
    s.rect(51, 7, 54, 12, trim);
    s.rect(52, 8, 54, 10, LIGHT);
    s.rect(3, 11, 54, 13, INK);
    for (int x = 8; x <= 31; x += 6) s.rect(x, 8, x + 3, 10, 0xff873c29);
    s.wheels(8, 17, 34, 43);
    // Plow: silver upper edge, dark stepped wedge, warm safety stripes.
    for (int step = 0; step < 6; step++) {
      int y = 8 + step;
      s.rect(53, y, 55 + step * 2, y + 1, blade);
      s.rect(54 + step * 2, y, 55 + step * 2, y + 1, WHITE);
    }
    s.rect(53, 12, 57, 14, trim);
    s.rect(55, 13, 65, 15, INK);
    s.rect(58, 14, 64, 15, trim);
  }

  private static void trolley(TrainFleetPixels.Sprite s) {
    int varnish = 0xff82462b, frame = 0xffb36b38, roof = 0xff58706a;
    s.rect(4, 7, 62, 13, varnish);
    s.rect(5, 5, 61, 8, roof);
    s.rect(8, 4, 57, 6, 0xff758c79);
    s.rect(7, 8, 59, 11, LIGHT);
    for (int x = 11; x < 59; x += 6) s.rect(x, 8, x + 2, 12, varnish);
    s.rect(4, 11, 62, 12, frame);
    s.rect(4, 12, 62, 14, INK);
    s.rect(1, 13, 5, 14, STEEL);
    s.rect(61, 10, 64, 12, LIGHT);
    // Slanted pole on the roof; stepped pixels, not a modern pantograph.
    s.rect(39, 3, 43, 5, INK);
    s.rect(35, 2, 40, 4, INK);
    s.rect(31, 1, 36, 3, STEEL);
    s.rect(27, 0, 32, 2, INK);
    s.wheels(9, 17, 46, 54);
  }

  private static void railcar(TrainFleetPixels.Sprite s) {
    int ivory = 0xffefd6a4, coral = 0xffba4f3d, pale = 0xffffe4be, visor = 0xff47687a;
    s.rect(3, 7, 61, 12, ivory);
    s.rect(5, 5, 58, 8, pale);
    s.rect(11, 4, 54, 6, ivory);
    s.rect(60, 8, 64, 12, coral);
    s.rect(62, 9, 65, 11, coral);
    s.rect(4, 10, 64, 13, coral);
    s.rect(7, 12, 61, 14, INK);                  // round-bottom, short chassis
    s.rect(6, 7, 17, 10, visor);
    s.rect(19, 7, 24, 10, visor);
    s.rect(28, 7, 35, 10, visor);
    s.rect(39, 7, 46, 10, visor);
    s.rect(51, 6, 58, 9, visor);
    s.rect(57, 7, 61, 9, GLASS);
    s.rect(59, 10, 63, 11, LIGHT);
    s.rect(7, 11, 59, 12, BRASS);
    s.wheels(10, 48);
  }

  private static void sleeper(TrainFleetPixels.Sprite s) {
    int navy = 0xff293b64, roof = 0xff51658c, skirt = 0xff1c2a48, warm = 0xfffac679;
    s.rect(2, 7, 63, 13, navy);
    s.rect(4, 6, 60, 8, roof);
    s.rect(16, 4, 47, 7, roof);                  // distinctly raised observation dome
    s.rect(21, 3, 42, 4, 0xff8a9cc7);
    s.rect(19, 4, 45, 6, GLASS);
    for (int x = 23; x < 44; x += 5) s.rect(x, 4, x + 1, 7, navy);
    s.rect(4, 12, 61, 14, skirt);
    s.rect(4, 11, 61, 12, BRASS);
    for (int x = 7, i = 0; x < 55; x += 5, i++)
      s.rect(x, 8, x + 3, 10, i == 1 || i == 6 || i == 8 ? 0xff536682 : warm);
    s.rect(57, 8, 62, 10, warm);
    s.rect(62, 9, 64, 10, 0xffed6f60);
    s.wheels(7, 15, 46, 54);
  }
}
