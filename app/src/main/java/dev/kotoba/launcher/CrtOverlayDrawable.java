package dev.kotoba.launcher;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.BlendMode;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.ComposeShader;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/** Static scanlines and darkened corners, normally composed in one full-window draw. */
final class CrtOverlayDrawable extends Drawable {
  private final Paint lines = new Paint();
  private final Paint corner = new Paint();
  private final Paint composite = new Paint();
  private final Bitmap linePattern;
  private final BitmapShader scanline;
  private final Matrix scale = new Matrix();
  private final RadialGradient vignette = new RadialGradient(0f, 0f, 1f,
      new int[] {Color.TRANSPARENT, Color.TRANSPARENT, CrtFilterStyle.CORNER},
      new float[] {0f, .68f, 1f}, Shader.TileMode.CLAMP);
  final int period;

  CrtOverlayDrawable(int period) {
    this.period = period;
    int[] pixels = new int[period];
    pixels[period - 1] = CrtFilterStyle.SCANLINE;
    linePattern = Bitmap.createBitmap(pixels, 1, period, Bitmap.Config.ARGB_8888);
    linePattern.setDensity(Bitmap.DENSITY_NONE);
    lines.setFilterBitmap(false);
    scanline = new BitmapShader(linePattern, Shader.TileMode.CLAMP, Shader.TileMode.REPEAT);
    lines.setShader(scanline);
    composite.setFilterBitmap(false);
    corner.setShader(vignette);
  }

  @Override protected void onBoundsChange(Rect bounds) {
    super.onBoundsChange(bounds);
    if (bounds.isEmpty()) return;
    scale.setScale(bounds.width() * .70f, bounds.height() * .70f);
    scale.postTranslate(bounds.exactCenterX(), bounds.exactCenterY());
    vignette.setLocalMatrix(scale);
    composite.setShader(new ComposeShader(scanline, vignette, BlendMode.SRC_OVER));
  }

  @Override public void draw(Canvas canvas) {
    Rect bounds = getBounds();
    if (bounds.isEmpty()) return;
    if (lines.getAlpha() == 255 && lines.getColorFilter() == null) {
      canvas.drawRect(bounds, composite);
      return;
    }
    // Retain the individual pass semantics when a caller changes alpha or applies a filter.
    canvas.drawRect(bounds, lines);
    canvas.drawRect(bounds, corner);
  }

  @Override public void setAlpha(int alpha) {
    lines.setAlpha(alpha);
    corner.setAlpha(alpha);
    invalidateSelf();
  }

  @Override public void setColorFilter(ColorFilter filter) {
    lines.setColorFilter(filter);
    corner.setColorFilter(filter);
    invalidateSelf();
  }

  @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
