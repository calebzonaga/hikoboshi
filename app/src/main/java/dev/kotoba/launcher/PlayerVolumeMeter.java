package dev.kotoba.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** Transient 3DS-like meter belonging only to the visible player overlay. */
final class PlayerVolumeMeter extends View {
  private static final long VISIBLE_MS = 1050;
  private final Runnable hide = this::hideNow;
  private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final float density;
  private final int ink, bright, dim;
  private int percent = -1;

  PlayerVolumeMeter(Context context, boolean light, int face, int ink, int muted, int edge,
      boolean pixels) {
    super(context);
    density = getResources().getDisplayMetrics().density;
    this.ink = ink;
    bright = light ? 0xff0876ad : 0xff5bd8ff;
    dim = ((light ? 0x33 : 0x55) << 24) | (muted & 0x00ffffff);
    setBackground(ConsoleShellDrawable.roundedMenu(dp(7), dp(1), face, face, edge)
        .pixelControl(pixels, density));
    setVisibility(GONE);
    setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
  }

  private int dp(float value) { return Math.round(value * density); }

  void showLevel(int next) {
    if (percent != next) {
      percent = next;
      setContentDescription("音量 · Media volume " + next + "%");
      invalidate();
    }
    if (getVisibility() != VISIBLE) {
      setVisibility(VISIBLE);
      bringToFront();
    }
    removeCallbacks(hide);
    postDelayed(hide, VISIBLE_MS);
  }

  void hideNow() {
    removeCallbacks(hide);
    setVisibility(GONE);
  }

  @Override protected void onDetachedFromWindow() {
    hideNow();
    super.onDetachedFromWindow();
  }

  @Override protected void onDraw(Canvas canvas) {
    super.onDraw(canvas);
    int lit = PlayerVolumeKeys.segments(percent);
    float baseline = getHeight() / 2f;
    paint.setColor(ink);
    paint.setTextSize(dp(11));
    canvas.drawText("音量", dp(9), baseline - (paint.ascent() + paint.descent()) / 2f, paint);
    int gap = Math.max(1, dp(2));
    float left = dp(36), right = getWidth() - dp(9);
    float pitch = (right - left + gap) / 10f;
    if (pitch <= gap) return;
    for (int i = 0; i < 10; i++) {
      float x = left + i * pitch;
      // Rise in paired steps, like the handheld's physical volume gauge.
      float height = dp(7 + i / 2 * 2);
      paint.setColor(i < lit ? bright : dim);
      canvas.drawRect(x, baseline + dp(9) - height, x + pitch - gap, baseline + dp(9), paint);
    }
  }
}
