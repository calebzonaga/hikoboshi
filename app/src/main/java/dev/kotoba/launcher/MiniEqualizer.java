package dev.kotoba.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

/** A tiny playback-state animation next to the track title. */
final class MiniEqualizer extends View {
  private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final int accent;
  private final boolean pixelStyle;
  private final int pixelUnit;
  private boolean playing, animate, framePending;
  private double renderedSeconds;
  private final int[] drawnPixelTops = new int[3];
  private boolean pixelBarsDrawn;
  private final Runnable nextFrame = this::animateFrame;

  private void animateFrame() {
    framePending = false;
    if (!isMoving()) return;
    long now = SystemClock.uptimeMillis();
    if (pixelStyle && pixelBarsUnchanged(now / 1000d)) {
      scheduleFrame(now);
      return;
    }
    invalidate();
  }

  MiniEqualizer(Context context, int accent, boolean pixelStyle) {
    super(context);
    this.accent = accent;
    this.pixelStyle = pixelStyle;
    paint.setAntiAlias(!pixelStyle);
    pixelUnit = Math.max(1, Math.round(getResources().getDisplayMetrics().density));
    setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    setVisibility(GONE);
  }

  void setPlayback(boolean show, boolean playing, boolean animate) {
    int visibility = show ? VISIBLE : GONE;
    if (this.playing == playing && this.animate == animate && getVisibility() == visibility) return;
    this.playing = playing;
    this.animate = animate;
    pixelBarsDrawn = false;
    setVisibility(visibility);
    if (!isMoving()) cancelFrame();
    invalidate();
  }

  void setMotionEnabled(boolean enabled) {
    setPlayback(getVisibility() == VISIBLE, playing, enabled);
  }

  @Override public void onVisibilityAggregated(boolean visible) {
    super.onVisibilityAggregated(visible);
    if (!visible) cancelFrame();
    else if (isMoving()) invalidate();
  }

  @Override protected void onDetachedFromWindow() {
    cancelFrame();
    super.onDetachedFromWindow();
  }

  private boolean isMoving() {
    return animate && isAttachedToWindow()
        && isShown() && getWindowVisibility() == VISIBLE;
  }

  private void cancelFrame() {
    if (framePending) removeCallbacks(nextFrame);
    framePending = false;
  }

  private void scheduleFrame(long now) {
    if (!framePending)
      framePending = postDelayed(nextFrame, AmbientCadence.delayUntilNextFrame(now));
  }

  private boolean pixelBarsUnchanged(double seconds) {
    if (!pixelBarsDrawn || getHeight() <= 0) return false;
    float baseline = getHeight() * .90f;
    for (int i = 0; i < drawnPixelTops.length; i++)
      if (drawnPixelTops[i] != EqualizerMotion.pixelTop(i, seconds, playing, animate, baseline, pixelUnit))
        return false;
    return true;
  }

  @Override protected void onDraw(Canvas canvas) {
    int width = getWidth(), height = getHeight();
    if (width <= 0 || height <= 0) return;
    boolean moving = isMoving();
    long now = moving ? SystemClock.uptimeMillis() : 0L;
    if (moving) renderedSeconds = now / 1000d;
    boolean shaped = animate;
    double seconds = renderedSeconds;
    paint.setColor(accent);
    paint.setAlpha(playing ? 225 : 125);
    float step = width / 3f;
    float barWidth = step * .58f;
    float baseline = height * .90f;
    for (int i = 0; i < 3; i++) {
      float left = step * i + (step - barWidth) / 2f;
      if (pixelStyle) {
        int bottom = Math.round(baseline);
        int top = EqualizerMotion.pixelTop(i, seconds, playing, shaped, baseline, pixelUnit);
        drawnPixelTops[i] = top;
        canvas.drawRect(Math.round(left), top, Math.round(left + barWidth), bottom, paint);
      } else {
        float barHeight = baseline * EqualizerMotion.height(i, seconds, playing, shaped);
        canvas.drawRoundRect(left, baseline - barHeight, left + barWidth, baseline,
            barWidth * .32f, barWidth * .32f, paint);
      }
    }
    pixelBarsDrawn = pixelStyle;
    if (moving) scheduleFrame(now);
  }
}
