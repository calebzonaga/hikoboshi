package dev.kotoba.launcher;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.widget.SeekBar;

/** Native seeking with an optional animated, accent-colored elapsed track. */
final class WaveSeekBar extends SeekBar {
  private static final int WAVE_COLUMNS = 12;
  private static final float TAU = (float) (2.0 * Math.PI);
  private Paint[] waveStrokes;
  private boolean strokesEnabled;
  private final Path wave = new Path();
  private final Path livePath = new Path();
  private final PlaybackWaveSamples liveSamples = new PlaybackWaveSamples();
  private boolean liveWaveform, overlayVisible, nativeProgressHidden, livePathDirty = true;
  private float liveStart = Float.NaN, liveEnd, liveY, liveAmplitude;
  private final float[] samples = new float[WAVE_COLUMNS];
  private final int pixel;
  private final int accent;
  private boolean pixelStyle;
  private boolean playerPixelRail;
  private final Paint railPaint = new Paint();
  private int playerPlayed, playerUnplayed;
  private ColorStateList straightTint;
  private boolean waveEnabled;
  private boolean waveAnimate;
  private boolean interactionActive;
  private boolean cancelledTouch;
  private float phase;
  private float sampledPhase = Float.NaN;
  private float pathStart = Float.NaN, pathDirection, pathLength, pathY, pathAmplitude, pathPhase;
  private long previousTick;
  private boolean tickPending;
  private final Runnable waveTick = () -> {
    tickPending = false;
    if (!shouldAnimate()) {
      stopTicks();
      return;
    }
    long now = SystemClock.uptimeMillis();
    phase = (phase + Math.min(now - previousTick, 50L) * .008f) % TAU;
    previousTick = now;
    invalidate();
  };

  WaveSeekBar(Context context, int accent, boolean pixelStyle) {
    super(context);
    this.accent = accent;
    this.pixelStyle = pixelStyle;
    pixel = Math.max(1, Math.round(2f * getResources().getDisplayMetrics().density));
  }

  /** The MP3 player has no thumb; Home keeps its original native fallback track. */
  void setPlayerPixelRail(boolean enabled, int played, int unplayed) {
    if (playerPixelRail == enabled && playerPlayed == played && playerUnplayed == unplayed) return;
    playerPixelRail = enabled;
    pixelStyle = enabled;
    playerPlayed = played;
    playerUnplayed = unplayed;
    livePathDirty = true;
    pathStart = Float.NaN;
    sampledPhase = Float.NaN;
    waveStrokes = null;
    invalidate();
  }

  void setWaveState(boolean enabled, boolean animate) {
    animate &= enabled;
    if (waveEnabled == enabled && waveAnimate == animate) return;
    waveEnabled = enabled;
    waveAnimate = animate;
    stopTicks();
    if (!enabled) phase = 0f;
    updateOverlayTint();
    if (!liveWaveform) invalidate();
  }

  // UI thread only. The producer can reuse its source as soon as this call returns.
  // No sample access or self-animation from the actual onDraw path.
  void setLiveWaveform(boolean enabled, float[] samples) {
    boolean modeChanged = liveWaveform != enabled;
    boolean frameChanged = liveSamples.replace(enabled ? samples : null);
    if (!modeChanged && !frameChanged) return;
    liveWaveform = enabled;
    livePathDirty |= frameChanged;
    if (modeChanged) stopTicks();
    updateOverlayTint();
    invalidate();
  }

  private void updateOverlayTint() {
    overlayVisible = liveWaveform ? liveSamples.size() != 0 : waveEnabled;
    // The trace replaces only the elapsed stroke; the native unplayed rail and
    // thumb stay in place. Restore native elapsed progress when PCM is unavailable.
    boolean hide = overlayVisible;
    if (hide == nativeProgressHidden) return;
    nativeProgressHidden = hide;
    if (hide) {
      straightTint = getProgressTintList();
      setProgressTintList(ColorStateList.valueOf(Color.TRANSPARENT));
    } else {
      // Restore the tint (including its disabled-state colors), not a substitute track.
      setProgressTintList(straightTint);
    }
  }

  void setInteractionActive(boolean interacting) {
    if (interactionActive == interacting) return;
    interactionActive = interacting;
    if (interacting) stopTicks();
    else if (shouldAnimate()) invalidate();
  }

  boolean cancelledTouch() {
    return cancelledTouch;
  }

  @Override public boolean onTouchEvent(MotionEvent event) {
    // Android can call onStopTrackingTouch for both an up and a cancellation.
    // Expose that distinction only during the synchronous native dispatch.
    cancelledTouch = event.getActionMasked() == MotionEvent.ACTION_CANCEL;
    try {
      return super.onTouchEvent(event);
    } finally {
      cancelledTouch = false;
    }
  }

  private boolean shouldAnimate() {
    return !liveWaveform && waveEnabled && waveAnimate && !interactionActive
        && isAttachedToWindow() && getWindowVisibility() == View.VISIBLE && isShown();
  }

  private void stopTicks() {
    if (tickPending) removeCallbacks(waveTick);
    tickPending = false;
    previousTick = 0L;
  }

  private void scheduleTick() {
    if (tickPending) return;
    long now = SystemClock.uptimeMillis();
    if (previousTick == 0L) previousTick = now;
    // Advance phase at the shared decorative deadline, not on unrelated UI redraws.
    tickPending = postDelayed(waveTick, AmbientCadence.delayUntilNextFrame(now));
  }

  @Override protected void onDetachedFromWindow() {
    stopTicks();
    super.onDetachedFromWindow();
  }

  @Override
  protected synchronized void onDraw(Canvas canvas) {
    if (!playerPixelRail) super.onDraw(canvas);
    if (!overlayVisible && !playerPixelRail) return;

    float range = (float) getMax() - getMin();
    float fraction = range <= 0 ? 0f : (getProgress() - getMin()) / range;
    boolean rtl = getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
    float left = getPaddingLeft(), right = getWidth() - getPaddingRight();
    float start = rtl ? right : left;
    float direction = rtl ? -1f : 1f;
    float length = (right - left) * fraction;
    Drawable thumb = getThumb();
    Rect thumbBounds = thumb == null ? null : thumb.getBounds();
    boolean hasThumb = thumbBounds != null && !thumbBounds.isEmpty();
    int thumbXOffset = getPaddingLeft() - getThumbOffset();
    int thumbYOffset = getPaddingTop();
    float center = (getHeight() + getPaddingTop() - getPaddingBottom()) / 2f;
    // The native drawable can have transparent margins or change size when pressed.
    // Follow its actual drawing center rather than the mathematical seek fraction or rim.
    if (hasThumb) {
      float thumbX = thumbXOffset + thumbBounds.exactCenterX();
      length = (thumbX - start) * direction;
      center = thumbYOffset + thumbBounds.exactCenterY();
    }
    float y = pixelStyle ? Math.round(center - .5f * pixel) + .5f * pixel : center;
    if (playerPixelRail) {
      length = PixelSeekRail.playedLength(right - left, fraction, pixel);
      float join = start + direction * length;
      // Draw only the unplayed side under a waveform, so there is never a second line.
      drawPixelRail(canvas, join, rtl ? left : right, y, playerUnplayed);
      if (!overlayVisible) {
        drawPixelRail(canvas, start, join, y, playerPlayed);
        return;
      }
    }
    if (fraction <= 0f || length <= 0f) {
      stopTicks();
      return;
    }

    float amplitude = Math.min(1.7f * pixel, Math.max(0f, 0.5f * (getHeight()
        - getPaddingTop() - getPaddingBottom()) - 2.5f * pixel));
    float end = start + direction * length;
    Path track;
    if (liveWaveform) {
      float available = Math.min(y, getHeight() - y);
      // Give real PCM more vertical room without clipping the primary stroke.
      float liveHeight = Math.min(4.25f * pixel, Math.max(0f, available - 1.5f * pixel));
      updateLivePath(start, direction, length, end, y, liveHeight);
      track = livePath;
    } else {
      updatePath(start, direction, length, end, y, amplitude, pixel);
      track = wave;
    }
    int save = canvas.save();
    // Keep the halo on the played side and put the circle back above the joint.
    canvas.clipRect(Math.min(start, end), 0, Math.max(start, end), getHeight());
    boolean vivid = liveWaveform || isEnabled();
    if (waveStrokes == null || strokesEnabled != vivid) prepareWaveStrokes(vivid);
    for (Paint stroke : waveStrokes) canvas.drawPath(track, stroke);
    if (hasThumb) {
      // super drew the native thumb before the overlay. Repaint only its overlap with the
      // connector so the tip stays round; the unplayed side keeps its native drawing.
      canvas.translate(thumbXOffset, thumbYOffset);
      thumb.draw(canvas);
    }
    canvas.restoreToCount(save);

    if (liveWaveform) return; // Live redraws come from playback, progress, or UI state only.
    boolean visibleMotion = pixelStyle
        ? AmbientCadence.pixelWaveCanMove(length, pixel, amplitude) : amplitude > 0f;
    if (shouldAnimate() && visibleMotion) scheduleTick();
    else stopTicks();
  }

  private void drawPixelRail(Canvas canvas, float start, float end, float y, int color) {
    float left = Math.min(start, end), right = Math.max(start, end);
    if (right <= left) return;
    float cap = Math.min(.5f * pixel, .25f * (right - left));
    railPaint.setColor(color);
    canvas.drawRect(left + cap, y - pixel, right - cap, y + pixel, railPaint);
    canvas.drawRect(left, y - .5f * pixel, right, y + .5f * pixel, railPaint);
  }

  private void updateLivePath(float start, float direction, float length, float end,
      float y, float amplitude) {
    if (!livePathDirty && start == liveStart && end == liveEnd && y == liveY
        && amplitude == liveAmplitude) return;
    livePathDirty = false;
    liveStart = start;
    liveEnd = end;
    liveY = y;
    liveAmplitude = amplitude;
    livePath.rewind();
    livePath.moveTo(start, y);
    float neck = Math.max(0f, length - 2f * pixel);
    int columns = liveSamples.wideColumns(neck, pixel);
    float previousX = start, previousY = y, offset = 0f;
    for (int column = 0; amplitude > 0f && column < columns; column++) {
      float distance = neck * (column + 1) / (columns + 1);
      float level = -liveSamples.displayLevel(column, columns) * amplitude;
      if (pixelStyle) {
        distance = Math.round(distance / pixel) * pixel;
        float x = start + direction * distance;
        level = Math.round(level / pixel) * pixel;
        if (offset == level) continue;
        livePath.lineTo(x, y + offset);
        livePath.lineTo(x, y + level);
        offset = level;
      } else {
        float x = start + direction * distance;
        float height = y + level;
        livePath.quadTo(previousX, previousY, (previousX + x) / 2f, (previousY + height) / 2f);
        previousX = x;
        previousY = height;
      }
    }
    float neckX = start + direction * neck;
    if (pixelStyle) {
      if (offset != 0f) livePath.lineTo(neckX, y + offset);
      livePath.lineTo(neckX, y);
    } else if (columns > 0 && amplitude > 0f) {
      livePath.cubicTo(previousX, previousY, start + direction * Math.max(0f, neck - pixel), y,
          neckX, y);
    }
    // Clean flat connector into the actual native thumb (or the elapsed point).
    livePath.lineTo(end, y);
  }

  private void prepareWaveStrokes(boolean enabled) {
    if (waveStrokes == null) {
      waveStrokes = new Paint[3];
      for (int pass = 0; pass < waveStrokes.length; pass++) {
        Paint stroke = new Paint();
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.BUTT);
        stroke.setStrokeJoin(pixelStyle ? Paint.Join.MITER : Paint.Join.ROUND);
        stroke.setAntiAlias(!pixelStyle);
        stroke.setColor(accent);
        stroke.setStrokeWidth((pass == 0 ? 5f : pass == 1 ? 3f : 1f) * pixel);
        waveStrokes[pass] = stroke;
      }
    }
    strokesEnabled = enabled;
    int baseAlpha = Color.alpha(accent);
    float opacity = enabled ? 1f : .45f;
    for (int pass = 0; pass < waveStrokes.length; pass++)
      waveStrokes[pass].setAlpha(Math.round(baseAlpha * opacity * (pass == 0 ? .09f : pass == 1 ? .22f : 1f)));
  }

  private void updatePath(float start, float direction, float length, float end,
      float y, float amplitude, int pixel) {
    if (start == pathStart && direction == pathDirection && length == pathLength && y == pathY
        && amplitude == pathAmplitude && phase == pathPhase) return;
    pathStart = start;
    pathDirection = direction;
    pathLength = length;
    pathY = y;
    pathAmplitude = amplitude;
    pathPhase = phase;
    wave.rewind();
    wave.moveTo(start, y);
    if (amplitude > 0f) {
      if (sampledPhase != phase) {
        for (int i = 0; i < WAVE_COLUMNS; i++)
          samples[i] = (float) Math.sin(i * (2.0 * Math.PI / WAVE_COLUMNS) - phase);
        sampledPhase = phase;
      }
      if (!pixelStyle) {
        appendSmoothWave(start, direction, y, length, amplitude, pixel);
        wave.lineTo(end, y);
        return;
      }
      // Fixed columns and quantized levels retain the pixel edges while progress advances.
      float offset = 0f;
      float neck = Math.max(0f, length - 2f * pixel);
      for (int i = 1; i * pixel < neck; i++) {
        int column = i * pixel;
        float x = start + direction * column;
        float taper = Math.min(1f, Math.min(column, neck - column) / (2f * pixel));
        float next = Math.round(samples[i % WAVE_COLUMNS] * amplitude * taper / pixel) * pixel;
        if (offset == next) continue;
        wave.lineTo(x, y + offset);
        wave.lineTo(x, y + next);
        offset = next;
      }
      if (offset != 0f) {
        float neckX = start + direction * neck;
        wave.lineTo(neckX, y + offset);
        wave.lineTo(neckX, y);
      }
    }
    // Finish flat into the circle, so the joint stays put while the wave moves or seeks.
    wave.lineTo(end, y);
  }

  private void appendSmoothWave(float start, float direction, float y, float length,
      float amplitude, int step) {
    float neck = Math.max(0f, length - 2f * step);
    float previousX = start, previousY = y;
    for (int i = 1; i * step < neck; i++) {
      int column = i * step;
      float x = start + direction * column;
      float taper = Math.min(1f, Math.min(column, neck - column) / (2f * step));
      float height = y + samples[i % WAVE_COLUMNS] * amplitude * taper;
      wave.quadTo(previousX, previousY, (previousX + x) / 2f, (previousY + height) / 2f);
      previousX = x;
      previousY = height;
    }
    // Clean, horizontal segment from the end of the wave to the native thumb.
    wave.cubicTo(previousX, previousY, start + direction * Math.max(0f, neck - step), y,
        start + direction * neck, y);
  }
}
