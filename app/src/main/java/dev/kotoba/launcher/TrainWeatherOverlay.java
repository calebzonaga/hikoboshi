package dev.kotoba.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.LruCache;

/** The exact pixel-grid weather artwork, stamped once on each moving panorama frame. */
final class TrainWeatherOverlay {
  private static final int RASTER_HEIGHT = 32, MAX_RASTER_WIDTH = 320;
  private static final LruCache<Integer, Bitmap> RASTERS = new LruCache<>(3);
  private final Paint ink = new Paint();
  private final Paint stamp = new Paint();
  private final Path clouds = new Path(), cloudsShade = new Path();
  private final Path marks = new Path(), highlights = new Path();
  private HomeWeather.Condition condition = HomeWeather.Condition.UNAVAILABLE;
  private int cachedWidth = -1;
  private int rasterKey = -1;
  private Bitmap raster;

  TrainWeatherOverlay() { stamp.setFilterBitmap(false); }

  static void releaseRasterCache() { RASTERS.evictAll(); }

  void releaseRaster() {
    rasterKey = -1;
    raster = null;
  }

  void setCondition(HomeWeather.Condition next) {
    if (next == null) next = HomeWeather.Condition.UNAVAILABLE;
    if (next == condition) return;
    condition = next;
    cachedWidth = -1;
    releaseRaster();
  }

  void draw(Canvas canvas, int width, boolean night, boolean oled) {
    if (width <= 0 || condition == HomeWeather.Condition.CLEAR
        || condition == HomeWeather.Condition.UNAVAILABLE) return;
    if (width > MAX_RASTER_WIDTH) {
      drawArt(canvas, width, night, oled);
      return;
    }
    int variant = condition.ordinal() * 4 + (night ? 2 : 0) + (oled ? 1 : 0);
    int key = variant * (MAX_RASTER_WIDTH + 1) + width;
    if (key != rasterKey) {
      raster = RASTERS.get(key);
      if (raster == null) {
        raster = Bitmap.createBitmap(width, RASTER_HEIGHT, Bitmap.Config.ARGB_8888);
        raster.setDensity(Bitmap.DENSITY_NONE);
        drawArt(new Canvas(raster), width, night, oled);
        RASTERS.put(key, raster);
      }
      rasterKey = key;
    }
    canvas.drawBitmap(raster, 0, 0, stamp);
  }

  private void drawArt(Canvas canvas, int width, boolean night, boolean oled) {
    if (width != cachedWidth) layout(width);
    boolean fog = condition == HomeWeather.Condition.FOG;
    boolean storm = condition == HomeWeather.Condition.THUNDER;
    // Dull the clear-sky art underneath without changing the landscape, clock or OLED bezel.
    if (!oled) {
      ink.setColor(night ? (storm ? 0xba101d2a : 0x70131c28)
          : (storm ? 0xcc394b60 : fog ? 0xa0bec7c4 : 0xa66a7d8e));
      canvas.drawRect(0, 0, width, fog ? 23 : 15, ink);
    }
    ink.setColor(night || oled ? 0xb2475a6a : 0xc3697b88);
    canvas.drawPath(cloudsShade, ink);
    ink.setColor(night || oled ? 0x9e718595 : 0xc6c2cdd2);
    canvas.drawPath(clouds, ink);
    switch (condition) {
      case FOG:
        ink.setColor(night || oled ? 0x726d8590 : 0x8ddfe9e4);
        break;
      case SNOW:
        ink.setColor(night || oled ? 0xceb5c9d8 : 0xf0eff4f0);
        break;
      default:
        ink.setColor(night || oled ? 0x9a86b3c9 : 0x91658da8);
        break;
    }
    canvas.drawPath(marks, ink);
    ink.setColor(storm ? 0xc6d6d7ae : 0x96e3edee);
    canvas.drawPath(highlights, ink);
  }

  private void layout(int width) {
    cachedWidth = width;
    clouds.rewind();
    cloudsShade.rewind();
    marks.rewind();
    highlights.rewind();
    if (condition != HomeWeather.Condition.FOG) {
      for (int x = -12, count = 0; x < width; x += 27, count++) {
        int y = 4 + count * 5 % 7;
        rect(cloudsShade, x, y + 3, x + 22, y + 7);
        rect(clouds, x + 2, y + 2, x + 19, y + 5);
        rect(clouds, x + 6, y, x + 15, y + 3);
      }
    }
    switch (condition) {
      case FOG:
        rect(marks, 0, 19, width, 21);
        rect(marks, 5, 24, width * .77f, 26);
        rect(marks, width * .20f, 29, width, 31);
        rect(highlights, width * .26f, 23, width, 24);
        break;
      case SNOW:
        for (int x = 4, index = 0; x < width; x += 5, index++) {
          int y = 5 + index * 11 % 23;
          rect(marks, x, y, x + 1, y + 1);
          if (index % 3 == 0) rect(marks, x + 2, y + 4, x + 4, y + 5);
        }
        break;
      case RAIN:
      case THUNDER:
        for (int x = 2, index = 0; x < width; x += 5, index++) {
          int y = 11 + index * 7 % 16;
          rect(marks, x + 1, y, x + 2, y + 2);
          rect(marks, x, y + 2, x + 1, y + 4);
        }
        if (condition == HomeWeather.Condition.THUNDER) {
          int x = width * 3 / 4;
          rect(highlights, x, 8, x + 2, 11);
          rect(highlights, x - 2, 11, x + 2, 13);
          rect(highlights, x - 2, 13, x, 16);
        }
        break;
      default:
        break;
    }
  }

  private static void rect(Path path, float left, float top, float right, float bottom) {
    if (left < right && top < bottom) path.addRect(left, top, right, bottom, Path.Direction.CW);
  }
}
