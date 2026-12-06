package dev.kotoba.launcher;

/** Five special-service silhouettes drawn at the native 65-by-18 pixel scale. */
final class TrainFleetSpecial {
  private TrainFleetSpecial() {}

  static int[] pixels(TrainRoster.Model model) {
    TrainFleetPixels.Sprite s = new TrainFleetPixels.Sprite();
    s.shadow();
    switch (model) {
      case FREIGHT_CONTAINER:
        s.rect(1,12,64,14,0xff3c5060);
        box(s,4,8,25,0xffbd603b); box(s,8,3,21,0xffe8a848);
        box(s,27,8,49,0xff377786); box(s,31,3,45,0xff5ea6a7);
        s.rect(52,8,62,13,0xff314450); s.rect(54,6,61,8,0xff344d5b);
        s.rect(55,8,59,10,0xffa9d5d8); s.rect(61,10,64,11,0xffffdc91);
        s.wheels(4,20,36,56); break;
      case CIRCUS_CABOOSE:
        s.rect(3,11,62,14,0xff582746); s.rect(8,6,56,13,0xffbc4564);
        s.rect(8,6,56,7,0xfff4bf6a); s.rect(6,5,58,6,0xff793453);
        s.rect(23,2,42,7,0xff8e345a); s.rect(21,1,44,2,0xfff5c16a);
        s.rect(25,3,31,5,0xfff6dfaf); s.rect(34,3,40,5,0xfff6dfaf);
        s.rect(9,11,55,12,0xffffdc85);
        for (int x=12; x<=50; x+=9) {
          s.rect(x,8,x+4,11,0xff482e52); s.rect(x,8,x+4,9,0xfffbc984);
        }
        s.rect(4,8,5,12,0xffe3bd72); s.rect(59,8,60,12,0xffe3bd72);
        s.wheels(10,49); break;
      case RAIL_CRANE:
        s.rect(1,12,64,14,0xff394955); s.rect(6,7,19,12,0xffa66e2d);
        s.rect(8,6,17,7,0xffe5ae54); s.rect(20,9,34,13,0xffd99331);
        s.rect(25,7,32,11,0xfff5be60); s.rect(26,8,30,10,0xff405567);
        for (int i=0; i<7; i++) {
          int x=31+i*4, y=8-i;
          s.rect(x,y,x+5,y+2,0xffde9f45); s.rect(x,y+1,x+2,y+2,0xff835438);
        }
        s.rect(58,3,59,9,0xff566674); s.rect(57,9,60,10,0xff566674);
        s.rect(57,10,58,11,0xff566674); s.rect(45,12,58,13,0xfff2c575);
        s.wheels(5,20,43,56); break;
      case MOUNTAIN_RACK:
        s.rect(4,12,62,14,0xff364b43); s.rect(8,8,45,13,0xff366b5e);
        s.rect(10,5,26,12,0xff468674); s.rect(8,4,28,5,0xff334d48);
        s.rect(13,6,20,9,0xffc5dcbe); s.rect(32,7,49,12,0xff527c63);
        s.rect(43,6,45,8,0xff364b43); s.rect(49,9,55,13,0xff45816a);
        s.rect(55,10,60,13,0xff45816a); s.rect(59,11,62,12,0xffffd984);
        s.rect(9,11,56,12,0xffddbd64); s.rect(28,13,37,16,0xffb99557);
        s.rect(30,16,32,17,0xffb99557); s.rect(34,16,36,17,0xffb99557);
        s.rect(31,14,34,15,0xff4c584c); s.wheels(11,21,41,52); break;
      case GLASS_OBSERVATORY:
        s.rect(2,12,63,14,0xff5d627e); s.rect(5,8,59,13,0xffaecacb);
        s.rect(14,5,53,10,0xff537d94); s.rect(18,3,50,9,0xff608ea2);
        s.rect(24,2,44,4,0xffc8e7e2); s.rect(19,4,50,5,0xff96bccc);
        for (int x=20; x<=50; x+=6) s.rect(x,4,x+1,10,0xffb8dcdc);
        s.rect(7,10,56,11,0xff546f91); s.rect(11,12,56,13,0xffc49b8b);
        s.rect(56,8,60,9,0xff618095); s.rect(60,10,63,11,0xfff2db91);
        s.wheels(9,19,44,54); break;
      default: throw new IllegalArgumentException("Not a special-service train: " + model);
    }
    return s.finish();
  }

  private static void box(TrainFleetPixels.Sprite s, int left, int top, int right, int color) {
    s.rect(left,top,right,top+5,color);
    s.rect(left+1,top,right-1,top+1,0xffd2b481);
    for (int x=left+2;x<right-1;x+=4) s.rect(x,top+1,x+1,top+4,0xff4d5557);
  }
}
