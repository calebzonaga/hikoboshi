package dev.kotoba.launcher;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.os.SystemClock;

import java.util.function.BooleanSupplier;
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
  private boolean charging, pulsePending;
  private final int chargeWidth, chargeColor;
  private final Paint chargeInk = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final BooleanSupplier pulsingAllowed;
  private final Runnable pulse = this::onPulse;

  HandheldBatteryDrawable(int widthPx, int heightPx, int activeColor, int outlineColor,
      int trackColor, int chargeWidth, int chargeColor, Typeface typeface, BooleanSupplier pulsingAllowed) {
    width = Math.max(1, widthPx);
    height = Math.max(1, heightPx);
    this.activeColor = activeColor;
    this.outlineColor = outlineColor;
    this.trackColor = trackColor;
    this.chargeWidth = chargeWidth;
    this.chargeColor = chargeColor;
    this.pulsingAllowed = pulsingAllowed;
    chargeInk.setTypeface(typeface);
    chargeInk.setTextSize(height * .79f);
    chargeInk.setTextAlign(Paint.Align.CENTER);
  }

  void setCharging(boolean enabled) {
    if (charging == enabled) return;
    charging = enabled;
    if (!enabled) cancelPulse();
    invalidateSelf();
  }

  void syncChargePulse() {
    if (!charging) return;
    if (!pulsingAllowed.getAsBoolean()) cancelPulse();
    invalidateSelf();
  }

  private void onPulse() {
    pulsePending = false;
    // No new work while detached, covered, screen-off, or reduced motion.
    if (charging && pulsingAllowed.getAsBoolean()) invalidateSelf();
  }

  private void cancelPulse() {
    if (pulsePending) unscheduleSelf(pulse);
    pulsePending = false;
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
    // Hold the space even when unplugged so neither the gauge nor the percent jumps.
    return width + chargeWidth;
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
    int batteryWidth = Math.min(bounds.width(), width);
    canvas.scale(batteryWidth / TILE_WIDTH, bounds.height() / TILE_HEIGHT);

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
    if (charging && bounds.width() > batteryWidth) drawCharge(canvas, bounds, batteryWidth);
  }

  private void drawCharge(Canvas canvas, Rect bounds, int batteryWidth) {
    long now = SystemClock.uptimeMillis();
    boolean animate = pulsingAllowed.getAsBoolean();
    chargeInk.setColor(chargeColor);
    chargeInk.setAlpha(alpha);
    chargeInk.setShadowLayer(BatteryChargeBadge.glowRadius(animate, now) * height,
        0f, 0f, BatteryChargeBadge.glowColor(animate, now));
    canvas.drawText("電", bounds.left + (batteryWidth + bounds.width()) * .5f,
        bounds.exactCenterY() - (chargeInk.ascent() + chargeInk.descent()) * .5f, chargeInk);
    if (animate && !pulsePending) {
      pulsePending = true;
      scheduleSelf(pulse, now + BatteryChargeBadge.FRAME_MS);
    } else if (!animate) cancelPulse();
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
