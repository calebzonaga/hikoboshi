package dev.kotoba.launcher;

/** Five original right-facing express trains. */
final class TrainFleetHighSpeed {
  private TrainFleetHighSpeed() {}

  static int[] pixels(TrainRoster.Model model) {
    TrainFleetPixels.Sprite s = new TrainFleetPixels.Sprite();
    s.shadow();
    switch (model) {
      case FALCON_EXPRESS: {
        int cream = 0xfff0e9d5, ink = 0xff282432, red = 0xffc94742, glass = 0xff366779;
        s.rect(3,6,40,13,cream); s.rect(40,7,47,13,cream); s.rect(47,8,52,13,cream);
        s.rect(52,9,56,13,cream); s.rect(56,10,60,13,cream); s.rect(60,11,64,13,cream);
        s.rect(8,5,35,6,0xffbfb9a8); s.rect(4,11,57,12,red); s.rect(55,12,63,13,red);
        s.rect(37,7,44,9,ink); s.rect(44,8,47,9,glass); s.rect(36,9,40,10,glass);
        for (int x=8;x<=29;x+=7) s.rect(x,7,x+4,9,glass);
        s.rect(14,12,19,13,ink); s.rect(35,12,39,13,ink);
        s.rect(3,13,59,14,ink); s.rect(61,11,63,12,0xffffe2a0);
        s.wheels(8,31,48); break;
      }
      case AURORA_EXPRESS: {
        int violet = 0xff5c4c88, lilac = 0xffad99d1, ink = 0xff242b4f, glass = 0xff82d1cc;
        s.rect(5,7,57,14,violet); s.rect(57,8,61,14,violet); s.rect(61,10,63,14,lilac);
        s.rect(16,5,45,9,lilac); s.rect(20,3,40,6,lilac); s.rect(23,2,37,4,lilac);
        s.rect(22,4,39,6,ink);
        for (int x=24;x<=36;x+=4) s.rect(x,4,x+2,5,glass);
        for (int x=9;x<=48;x+=7) s.rect(x,9,x+4,11,glass);
        s.rect(52,8,57,11,ink); s.rect(57,9,60,11,ink);
        s.rect(6,12,59,13,0xff7ec8b4); s.rect(6,14,60,15,ink);
        s.rect(61,12,63,13,0xfff8e5ad); s.wheels(10,26,47,54); break;
      }
      case MAPLE_LIMITED: {
        int ivory = 0xfff2dfbb, rust = 0xffad412b, deep = 0xff512b24, glass = 0xff496d79;
        s.rect(2,7,26,14,ivory); s.rect(3,5,25,7,rust); s.rect(0,10,2,13,rust);
        s.rect(26,12,30,13,deep); s.rect(30,6,56,14,rust); s.rect(34,4,54,6,rust);
        s.rect(56,7,59,14,rust); s.rect(59,10,63,14,rust);
        s.rect(30,10,57,12,ivory); s.rect(59,11,62,12,ivory);
        for (int x=5;x<=20;x+=5) s.rect(x,8,x+3,10,glass);
        for (int x=33;x<=46;x+=6) s.rect(x,7,x+4,9,glass);
        s.rect(52,6,56,9,deep); s.rect(56,7,58,9,glass);
        s.rect(3,13,25,14,deep); s.rect(31,13,62,14,deep);
        s.rect(60,12,62,13,0xfff9cb78); s.wheels(4,19,32,52); break;
      }
      case MOONSTREAM: {
        int black = 0xff282c43, metal = 0xff969eb4, cyan = 0xffb2d9e4, silver = 0xffd8d9de;
        s.rect(8,6,50,14,black); s.rect(5,7,8,13,metal); s.rect(2,9,5,12,metal);
        s.rect(9,5,20,6,metal); s.rect(25,5,49,6,metal); s.rect(50,7,56,14,metal);
        s.rect(56,8,60,13,metal); s.rect(60,9,64,12,silver);
        s.rect(29,2,31,5,metal); s.rect(34,3,36,5,metal); s.rect(30,2,36,3,silver);
        s.rect(8,8,50,9,metal);
        for (int x=12;x<=45;x+=8) { s.rect(x,9,x+4,11,cyan); s.rect(x+4,9,x+5,11,metal); }
        s.rect(49,7,53,9,cyan); s.rect(53,8,56,10,black);
        s.rect(11,14,50,15,metal); s.rect(18,15,22,16,black); s.rect(39,15,43,16,black);
        s.rect(62,10,64,11,cyan); s.wheels(9,23,47); break;
      }
      case COASTAL_NOSE: {
        int teal = 0xff187779, light = 0xffa9dfd3, ink = 0xff20454b, sand = 0xfff6d38b;
        s.rect(3,8,60,13,teal); s.rect(4,6,21,8,light); s.rect(6,5,18,6,light);
        s.rect(21,7,29,8,light); s.rect(29,6,37,8,light); s.rect(37,4,48,8,light);
        s.rect(40,3,46,4,light); s.rect(48,5,52,8,light); s.rect(52,6,56,9,light);
        s.rect(56,7,58,9,light); s.rect(58,8,62,13,teal); s.rect(62,10,64,14,teal);
        s.rect(9,7,17,9,ink); s.rect(25,8,33,10,ink); s.rect(38,5,47,8,ink);
        s.rect(47,6,52,9,ink); s.rect(52,7,55,9,ink);
        s.rect(4,11,51,12,sand); s.rect(52,10,58,11,sand); s.rect(60,10,63,11,0xffffefaf);
        s.rect(4,13,58,14,ink); s.rect(59,13,64,14,ink); s.wheels(7,22,40,51); break;
      }
      default: throw new IllegalArgumentException("Not a high-speed fleet model: " + model);
    }
    return s.finish();
  }
}
