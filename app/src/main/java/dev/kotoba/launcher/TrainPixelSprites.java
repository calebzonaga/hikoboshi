package dev.kotoba.launcher;

import java.util.Arrays;

/** Two hand-laid pixel sprites. Each is rasterized once into the train view's existing cache. */
final class TrainPixelSprites {
  static final int WIDTH = 65, HEIGHT = 18;

  private TrainPixelSprites() {}

  static int[] copperDiesel(int body, int stripe) {
    int[] pixels = new int[WIDTH * HEIGHT];
    shadow(pixels);
    // Short silver coach, three broad passenger windows, then the exposed coupler.
    rect(pixels, 3, 6, 28, 14, 0xff9baeb8);
    rect(pixels, 5, 5, 26, 7, 0xffdce3e1);
    rect(pixels, 5, 7, 27, 8, 0xffc7d3d6);
    rect(pixels, 4, 12, 28, 13, 0xff51718b);
    for (int x = 6; x <= 22; x += 8) {
      rect(pixels, x, 8, x + 4, 11, 0xff223d56);
      rect(pixels, x, 8, x + 4, 9, 0xff688f9b);
    }
    rect(pixels, 28, 12, 33, 14, 0xff304455);

    // The squared US-inspired engine has a high cab, a long hood, vents and a pilot.
    rect(pixels, 32, 9, 63, 14, body);
    rect(pixels, 33, 8, 50, 10, body);
    rect(pixels, 36, 7, 38, 9, 0xff40232a);
    rect(pixels, 48, 4, 57, 11, body);
    rect(pixels, 49, 3, 56, 5, 0xff40232a);
    rect(pixels, 49, 5, 56, 6, 0xffdb8e63);
    rect(pixels, 51, 6, 57, 8, 0xff253747);
    rect(pixels, 56, 6, 57, 8, 0xff7dabb2);
    rect(pixels, 34, 9, 48, 10, 0xffa54d37);
    for (int x = 36; x <= 44; x += 2) rect(pixels, x, 10, x + 1, 12, 0xff482a36);
    rect(pixels, 33, 12, 62, 13, stripe);
    rect(pixels, 61, 10, 63, 11, 0xffffe3ab);
    rect(pixels, 62, 13, 65, 15, 0xff40232a);
    wheels(pixels, 5, 20, 34, 52);
    return pixels;
  }

  static int[] yellowInspection(int body, int stripe) {
    int[] pixels = new int[WIDTH * HEIGHT];
    shadow(pixels);
    // Two close-coupled survey cars with shorter noses and a rounded driver cab.
    rect(pixels, 2, 10, 27, 14, body);
    rect(pixels, 4, 8, 27, 13, body);
    rect(pixels, 7, 6, 26, 9, body);
    rect(pixels, 25, 10, 35, 14, 0xff7a612a);
    rect(pixels, 29, 6, 53, 14, body);
    rect(pixels, 52, 7, 57, 14, body);
    rect(pixels, 56, 8, 60, 14, body);
    rect(pixels, 58, 10, 63, 14, body);
    rect(pixels, 7, 6, 26, 7, 0xffffe683);
    rect(pixels, 30, 6, 52, 7, 0xffffe683);
    // Short dark roof deck has instruments and a pantograph-like diamond pickup.
    rect(pixels, 30, 5, 48, 6, 0xff405a66);
    rect(pixels, 33, 4, 37, 5, 0xff405a66);
    rect(pixels, 34, 3, 36, 4, 0xff647d87);
    rect(pixels, 40, 4, 42, 5, 0xff405a66);
    rect(pixels, 43, 4, 45, 5, 0xff405a66);
    rect(pixels, 41, 3, 44, 4, 0xff647d87);
    rect(pixels, 42, 2, 44, 3, 0xff405a66);

    // Square observation windows, a tall equipment door, and a stepped cab windscreen.
    rect(pixels, 8, 8, 11, 10, 0xff263e4d);
    rect(pixels, 14, 8, 17, 10, 0xff263e4d);
    rect(pixels, 20, 8, 23, 10, 0xff263e4d);
    rect(pixels, 32, 8, 35, 12, 0xff7b692d);
    rect(pixels, 33, 8, 34, 10, 0xff263e4d);
    rect(pixels, 39, 8, 43, 10, 0xff263e4d);
    rect(pixels, 50, 8, 56, 10, 0xff263e4d);
    rect(pixels, 53, 9, 58, 11, 0xff263e4d);
    rect(pixels, 51, 8, 56, 9, 0xff6d9ba7);
    rect(pixels, 3, 12, 26, 13, stripe);
    rect(pixels, 29, 12, 60, 13, stripe);
    rect(pixels, 60, 11, 62, 12, 0xfffff6ba);
    wheels(pixels, 5, 21, 32, 52);
    return pixels;
  }

  private static void shadow(int[] p) {
    rect(p, 3, 15, 63, 16, 0x720b151c);
    rect(p, 8, 16, 57, 17, 0x400b151c);
  }

  private static void wheels(int[] p, int rear, int rear2, int front, int front2) {
    for (int x : new int[] {rear, rear2, front, front2}) {
      rect(p, x, 14, x + 5, 16, 0xff233343);
      rect(p, x + 1, 14, x + 4, 15, 0xff5d7682);
    }
  }

  private static void rect(int[] pixels, int left, int top, int right, int bottom, int color) {
    for (int y = top; y < bottom; y++)
      Arrays.fill(pixels, y * WIDTH + left, y * WIDTH + right, color);
  }
}
