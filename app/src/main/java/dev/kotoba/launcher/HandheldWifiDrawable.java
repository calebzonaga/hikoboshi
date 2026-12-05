package dev.kotoba.launcher;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;

/** Original two-part, handheld-style Wi-Fi badge. All dimensions are relative to the bounds. */
final class HandheldWifiDrawable extends Drawable {
  private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final int bars;
  private int opacity = 255;

  HandheldWifiDrawable(int bars, Typeface selected) {
    this.bars = bars;
    paint.setTypeface(selected == null || !WifiBadgeSignal.connected(bars)
        ? Typeface.create("sans-serif-medium", Typeface.NORMAL) : selected);
    paint.setTextAlign(Paint.Align.CENTER);
  }

  @Override public void draw(Canvas canvas) {
    Rect bounds = getBounds();
    if (bounds.isEmpty() || opacity == 0) return;
    canvas.save();
    canvas.translate(bounds.left, bounds.top);
    canvas.scale(bounds.width() / 56f, bounds.height() / 15f);
    boolean neutral = !WifiBadgeSignal.connected(bars);
    paint.setStyle(Paint.Style.FILL);
    ink(neutral ? 0xff4b515c : 0xff2468b5);
    canvas.drawRoundRect(.5f, 1f, 55.5f, 14f, 3f, 3f, paint);
    ink(neutral ? 0xff333943 : 0xff153247);
    canvas.drawRoundRect(.5f, 1f, 21.5f, 14f, 3f, 3f, paint);
    paint.setStyle(Paint.Style.STROKE);
    paint.setStrokeWidth(.65f);
    ink(neutral ? 0xffa1a6af : 0xff87baec);
    canvas.drawRoundRect(.5f, 1f, 55.5f, 14f, 3f, 3f, paint);
    paint.setStyle(Paint.Style.FILL);
    if (bars == WifiBadgeSignal.UNKNOWN) {
      ink(0xffe0e4eb);
      paint.setTextSize(10f);
      canvas.drawText("?", 11f, 7.5f - (paint.ascent() + paint.descent()) / 2f, paint);
    } else if (bars == WifiBadgeSignal.DISCONNECTED) {
      ink(0xffe0e4eb);
      paint.setStrokeWidth(1.2f);
      paint.setStrokeCap(Paint.Cap.ROUND);
      canvas.drawLine(8f, 5f, 14f, 10.5f, paint);
      canvas.drawLine(14f, 5f, 8f, 10.5f, paint);
    } else if (bars < 0) {
      ink(0xffd9edff);
      canvas.drawRoundRect(7f, 7f, 15f, 8.1f, .5f, .5f, paint);
    } else {
      for (int i = 0; i < 4; i++) {
        float x = 4.4f + i * 3.4f;
        ink(i < bars ? 0xffe5f4ff : 0xff54758e);
        canvas.drawRoundRect(x, 10f - 1.85f * i, x + 2.3f, 11.8f, .45f, .45f, paint);
      }
    }
    ink(Color.WHITE);
    paint.setTextSize(8.8f);
    canvas.drawText(WifiBadgeSignal.label(bars), 38.2f, 7.5f - (paint.ascent() + paint.descent()) / 2f, paint);
    canvas.restore();
  }

  private void ink(int color) {
    paint.setColor(color);
    paint.setAlpha(opacity);
  }

  @Override public void setAlpha(int alpha) { opacity = alpha; invalidateSelf(); }
  @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
  @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
