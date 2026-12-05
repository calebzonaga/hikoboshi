package dev.kotoba.launcher;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.util.LruCache;

/**
 * An original, low-contrast console texture. It fills its bounds with the caller's background
 * color, lightly shaded by a repeating raster of horizontal lines and fine, deterministic grain.
 */
final class ConsoleTextureDrawable extends Drawable {
  private static final LruCache<TileKey, Bitmap> TILES = new LruCache<>(8);
  private final Paint paint = new Paint();
  private final boolean opaqueBase;

  /**
   * @param baseColor the fill color, normally opaque
   * @param contrastColor the theme color to tint the texture toward; alpha dials back the tint
   * @param density display density in pixels per dp
   */
  ConsoleTextureDrawable(int baseColor, int contrastColor, float density) {
    float scale = Float.isFinite(density) && density > 0f ? density : 1f;
    int width = Math.max(24, Math.min(96, Math.round(24 * scale)));
    int pitch = Math.max(3, Math.min(10, Math.round(3 * scale)));
    TileKey key = new TileKey(baseColor, contrastColor, width, pitch);
    opaqueBase = Color.alpha(baseColor) == 255;
    paint.setShader(new BitmapShader(tile(key), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
    paint.setFilterBitmap(false);
  }

  private static synchronized Bitmap tile(TileKey key) {
    Bitmap cached = TILES.get(key);
    if (cached != null) return cached;

    // An integer multiple of the line pitch keeps the repeats visually seamless.
    int height = key.pitch * 12;
    int[] pixels = new int[key.width * height];
    int alpha = Color.alpha(key.base);
    int red = Color.red(key.base);
    int green = Color.green(key.base);
    int blue = Color.blue(key.base);
    int inkAlpha = Color.alpha(key.contrast);
    int dr = Color.red(key.contrast) - red;
    int dg = Color.green(key.contrast) - green;
    int db = Color.blue(key.contrast) - blue;
    int rng = 0x61c88647;
    for (int y = 0, i = 0; y < height; y++) {
      int line = y % key.pitch;
      int shade = line == 0 ? 36 : line == 1 ? 10 : 0; // At most 3.5% of the tint.
      for (int x = 0; x < key.width; x++) {
        rng ^= rng << 13;
        rng ^= rng >>> 17;
        rng ^= rng << 5;
        int grain = (rng >>> 28) - 8;
        int amount = (shade + grain) * inkAlpha;
        pixels[i++] = Color.argb(alpha, channel(red, dr, amount), channel(green, dg, amount),
            channel(blue, db, amount));
      }
    }
    Bitmap bitmap = Bitmap.createBitmap(pixels, key.width, height, Bitmap.Config.ARGB_8888);
    bitmap.setDensity(Bitmap.DENSITY_NONE);
    TILES.put(key, bitmap);
    return bitmap;
  }

  private static int channel(int base, int delta, int amount) {
    return Math.max(0, Math.min(255, base + Math.round(delta * amount / (1024f * 255f))));
  }

  @Override
  public void draw(Canvas canvas) {
    canvas.drawRect(getBounds(), paint);
  }

  @Override
  public void setAlpha(int alpha) {
    if (paint.getAlpha() == alpha) return;
    paint.setAlpha(alpha);
    invalidateSelf();
  }

  @Override
  public int getAlpha() {
    return paint.getAlpha();
  }

  @Override
  public void setColorFilter(ColorFilter colorFilter) {
    paint.setColorFilter(colorFilter);
    invalidateSelf();
  }

  @Override
  public int getOpacity() {
    return opaqueBase && paint.getAlpha() == 255 && paint.getColorFilter() == null
        ? PixelFormat.OPAQUE : PixelFormat.TRANSLUCENT;
  }

  private static final class TileKey {
    final int base;
    final int contrast;
    final int width;
    final int pitch;

    TileKey(int base, int contrast, int width, int pitch) {
      this.base = base;
      this.contrast = contrast;
      this.width = width;
      this.pitch = pitch;
    }

    @Override
    public boolean equals(Object other) {
      if (!(other instanceof TileKey)) return false;
      TileKey key = (TileKey) other;
      return base == key.base && contrast == key.contrast && width == key.width && pitch == key.pitch;
    }

    @Override
    public int hashCode() {
      return ((base * 31 + contrast) * 31 + width) * 31 + pitch;
    }
  }
}
