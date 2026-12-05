package dev.kotoba.launcher;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/** Compact four-segment handheld-style battery, drawn without external artwork. */
final class HandheldBatteryDrawable extends Drawable {
  private static final float TILE_WIDTH = 24f;
  private static final float TILE_HEIGHT = 12f;
  private final int width;
  private final int height;
  private final int activeColor;
  private final int outlineColor;
  private final int trackColor;
  private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private int alpha = 255;
  private int bars;

  HandheldBatteryDrawable(int widthPx, int heightPx, int activeColor, int outlineColor, int trackColor) {
    width = Math.max(1, widthPx);
    height = Math.max(1, heightPx);
    this.activeColor = activeColor;
    this.outlineColor = outlineColor;
    this.trackColor = trackColor;
  }

  /** Applies a literal percentage. A negative or unknown percentage shows an empty cell. */
  void setBatteryPercent(int percent) {
    setLevel(Math.max(0, Math.min(100, percent)));
  }

  @Override
  protected boolean onLevelChange(int level) {
    // 0 is empty; 1–25, 26–50, 51–75 and 76–100 fill one through four segments.
    int filled = (Math.max(0, Math.min(100, level)) + 24) / 25;
    if (bars == filled) return false;
    bars = filled;
    invalidateSelf();
    return true;
  }

  @Override
  public int getIntrinsicWidth() {
    return width;
  }

  @Override
  public int getIntrinsicHeight() {
    return height;
  }

  @Override
  public void draw(Canvas canvas) {
    Rect bounds = getBounds();
    if (bounds.isEmpty() || alpha == 0) return;
    int saved = canvas.save();
    canvas.translate(bounds.left, bounds.top);
    canvas.scale(bounds.width() / TILE_WIDTH, bounds.height() / TILE_HEIGHT);

    paint.setStyle(Paint.Style.FILL);
    color(outlineColor);
    canvas.drawRoundRect(21.1f, 4.05f, 23.55f, 7.95f, .62f, .62f, paint);

    paint.setStyle(Paint.Style.STROKE);
    paint.setStrokeWidth(1.2f);
    canvas.drawRoundRect(.8f, 1.05f, 21.15f, 10.95f, 1.9f, 1.9f, paint);

    paint.setStyle(Paint.Style.FILL);
    for (int i = 0; i < 4; i++) {
      color(i < bars ? activeColor : trackColor);
      float x = 2.65f + i * 4.38f;
      canvas.drawRoundRect(x, 2.65f, x + 3.52f, 9.35f, .62f, .62f, paint);
    }
    canvas.restoreToCount(saved);
  }

  private void color(int color) {
    paint.setColor(color);
    paint.setAlpha((Color.alpha(color) * alpha + 127) / 255);
  }

  @Override
  public void setAlpha(int value) {
    int next = Math.max(0, Math.min(255, value));
    if (alpha == next) return;
    alpha = next;
    invalidateSelf();
  }

  @Override
  public int getAlpha() {
    return alpha;
  }

  @Override
  public void setColorFilter(ColorFilter colorFilter) {
    paint.setColorFilter(colorFilter);
    invalidateSelf();
  }

  @Override
  public int getOpacity() {
    return PixelFormat.TRANSLUCENT;
  }
}
