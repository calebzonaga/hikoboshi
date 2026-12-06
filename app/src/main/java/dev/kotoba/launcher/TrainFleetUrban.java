package dev.kotoba.launcher;

/** City stock and hillside transit. All coordinates are in 65×18 source pixels. */
final class TrainFleetUrban {
  private TrainFleetUrban() {}

  static int[] pixels(TrainRoster.Model model) {
    TrainFleetPixels.Sprite s = new TrainFleetPixels.Sprite();
    s.shadow();
    switch (model) {
      case METRO_LOOP: metro(s); break;
      case HARBOR_TRAM: tram(s); break;
      case SKY_MONORAIL: monorail(s); break;
      case NIGHT_SUBWAY: subway(s); break;
      case HILLSIDE_FUNI: funicular(s); break;
      default: throw new IllegalArgumentException("Not urban stock: " + model);
    }
    return s.finish();
  }

  private static void metro(TrainFleetPixels.Sprite s) {
    s.wheels(7, 22, 35, 53);
    s.rect(3, 5, 62, 14, 0xff263744);
    s.rect(5, 3, 59, 5, 0xffb9cbcb);
    s.rect(4, 5, 61, 12, 0xffe1ebd7);
    s.rect(4, 10, 61, 12, 0xff52984a);
    s.rect(5, 5, 60, 6, 0xfff5f4e2);
    for (int x : new int[] {7, 15, 22, 34, 42, 49})
      s.rect(x, 6, x + 5, 9, 0xff335560);
    for (int x : new int[] {13, 20, 40, 47})
      s.rect(x, 9, x + 1, 12, 0xff8fa691);
    s.rect(29, 4, 31, 14, 0xff263744);
    s.rect(55, 6, 61, 9, 0xff213f4f);
    s.rect(59, 11, 61, 12, 0xfff8e29b);
  }

  private static void tram(TrainFleetPixels.Sprite s) {
    s.wheels(12, 25, 40, 53);
    s.rect(6, 8, 61, 14, 0xff503540);
    s.rect(8, 6, 30, 8, 0xff7e3547);
    s.rect(34, 6, 58, 8, 0xff7e3547);
    s.rect(8, 9, 29, 13, 0xffd57751);
    s.rect(35, 9, 60, 13, 0xffd57751);
    s.rect(9, 11, 29, 12, 0xfff6be77);
    s.rect(35, 11, 59, 12, 0xfff6be77);
    s.rect(30, 9, 34, 13, 0xff33434c);
    s.rect(31, 9, 32, 13, 0xff77868a);
    for (int x : new int[] {10, 16, 23, 37, 43, 50, 55})
      s.rect(x, 8, x + 4, 10, 0xffe1d9ab);
    s.rect(24, 5, 30, 6, 0xff503540);
    s.rect(26, 4, 28, 5, 0xff503540);
    s.rect(28, 3, 30, 4, 0xff503540);
    s.rect(30, 2, 32, 3, 0xff503540);
    s.rect(25, 1, 33, 2, 0xff73534e);
    s.rect(59, 12, 61, 13, 0xfff5e7a6);
  }

  private static void monorail(TrainFleetPixels.Sprite s) {
    s.rect(6, 14, 62, 16, 0xff405d75);
    s.rect(5, 14, 61, 15, 0xff8ab2ba);
    s.rect(18, 11, 24, 14, 0xff34576c);
    s.rect(45, 11, 51, 14, 0xff34576c);
    s.rect(7, 5, 57, 11, 0xffcadde6);
    s.rect(10, 3, 53, 5, 0xffa4d7e0);
    s.rect(54, 4, 56, 5, 0xffa4d7e0);
    s.rect(56, 5, 59, 11, 0xffcadde6);
    s.rect(59, 6, 61, 10, 0xffcadde6);
    s.rect(61, 7, 63, 9, 0xffcadde6);
    s.rect(8, 9, 61, 10, 0xff397ca2);
    for (int x = 12; x <= 48; x += 6)
      s.rect(x, 5, x + 4, 8, 0xff29455e);
    s.rect(55, 5, 57, 6, 0xff29455e);
    s.rect(56, 6, 60, 8, 0xff29455e);
    s.rect(61, 8, 63, 9, 0xfff8ece0);
  }

  private static void subway(TrainFleetPixels.Sprite s) {
    s.wheels(9, 22, 39, 53);
    s.rect(7, 6, 59, 14, 0xff23283c);
    s.rect(10, 4, 55, 6, 0xff555367);
    s.rect(9, 5, 56, 6, 0xff605d71);
    s.rect(56, 5, 58, 7, 0xff48475b);
    s.rect(59, 7, 61, 13, 0xff393d55);
    s.rect(61, 8, 63, 12, 0xff3a3d56);
    s.rect(10, 11, 57, 12, 0xff7d5669);
    for (int x : new int[] {12, 16, 24, 28, 37, 41, 49})
      s.rect(x, 7, x + 2, 10, 0xffc0a888);
    s.rect(54, 7, 59, 10, 0xffaa9186);
    s.rect(19, 6, 20, 13, 0xff69627b);
    s.rect(32, 6, 33, 14, 0xff171f2e);
    s.rect(45, 6, 46, 13, 0xff69627b);
    s.rect(61, 9, 63, 10, 0xffffe5a5);
    s.rect(57, 12, 59, 13, 0xffd78869);
  }

  private static void funicular(TrainFleetPixels.Sprite s) {
    s.rect(7, 15, 28, 16, 0xff5a5152);
    s.rect(28, 14, 40, 15, 0xff5a5152);
    s.rect(40, 13, 54, 14, 0xff5a5152);
    s.rect(54, 12, 63, 13, 0xff5a5152);
    for (int i = 0; i < 5; i++) {
      int x = 8 + i * 10, y = 7 - i;
      s.rect(x, y, x + 10, y + 8, 0xff653f37);
      s.rect(x + 1, y + 1, x + 9, y + 6, 0xffbc7354);
      s.rect(x + 2, y + 2, x + 8, y + 4, 0xffa8c0ad);
      s.rect(x + 2, y + 4, x + 8, y + 5, 0xfff3d39c);
    }
    s.rect(58, 5, 61, 10, 0xffbc7354);
    s.rect(59, 6, 61, 8, 0xff566e6c);
    s.rect(59, 9, 61, 10, 0xfffae7ad);
    s.rect(13, 15, 16, 17, 0xff33394a);
    s.rect(51, 12, 54, 14, 0xff33394a);
  }
}
