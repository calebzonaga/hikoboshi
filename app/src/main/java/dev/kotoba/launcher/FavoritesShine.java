package dev.kotoba.launcher;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewTreeObserver;
import java.util.ArrayList;
import java.util.Random;

/** Gives one visible Favorites tile a soft, occasional CRT scanline flutter. */
final class FavoritesShine {
  private final Handler handler = new Handler(Looper.getMainLooper());
  private final Random random = new Random();
  private final ArrayList<Entry> entries = new ArrayList<>();
  private final Paint scan = new Paint();
  private final Rect visible = new Rect();
  private final ViewTreeObserver.OnGlobalLayoutListener laidOut = this::onViewportChanged;
  private final ViewTreeObserver.OnScrollChangedListener scrolled = this::onViewportChanged;
  private ViewTreeObserver viewport;
  private final Runnable nextSweep = this::beginSweep;
  private final Runnable nextFrame = this::animateSweep;
  private boolean enabled;
  private boolean waiting;
  private long startedAt;
  private Entry active;
  private Object lastIdentity;

  void register(View tile, ConsoleShellDrawable face) {
    register(tile, face, null);
  }

  void register(View tile, ConsoleShellDrawable face, String stableAppId) {
    if (tile == null || face == null) return;
    for (Entry entry : entries) if (entry.tile == tile) return;
    Entry entry = new Entry(tile, face, stableAppId == null ? tile : stableAppId);
    entries.add(entry);
    tile.setBackground(entry.background);
    tile.addOnAttachStateChangeListener(entry);
    observeViewport(tile);
    queueSweep();
  }

  /** Prior to replacing the tray, release its targets and any pending work. */
  void reset() {
    stop();
    stopObserving();
    for (Entry entry : entries) {
      entry.tile.removeOnAttachStateChangeListener(entry);
      if (entry.tile.getBackground() == entry.background) entry.tile.setBackground(entry.face);
    }
    entries.clear();
    // An explicit stable ID allows no-repeat to survive a tray/page rebuild.
    if (lastIdentity instanceof View) lastIdentity = null;
  }

  /** The caller supplies the effective motion preference and Home/window visibility. */
  void setEnabled(boolean value) {
    enabled = value;
    if (value) {
      for (Entry entry : entries) {
        if (entry.tile.isAttachedToWindow()) {
          observeViewport(entry.tile);
          break;
        }
      }
      queueSweep();
    } else {
      stop();
      stopObserving();
    }
  }

  private void observeViewport(View tile) {
    if (!enabled || !tile.isAttachedToWindow()) return;
    ViewTreeObserver observer = tile.getViewTreeObserver();
    if (!observer.isAlive() || observer == viewport) return;
    stopObserving();
    viewport = observer;
    viewport.addOnGlobalLayoutListener(laidOut);
    viewport.addOnScrollChangedListener(scrolled);
  }

  private void stopObserving() {
    if (viewport != null && viewport.isAlive()) {
      viewport.removeOnGlobalLayoutListener(laidOut);
      viewport.removeOnScrollChangedListener(scrolled);
    }
    viewport = null;
  }

  private void onViewportChanged() {
    if (!enabled) return;
    if (active != null && !isUsable(active)) clearSweep();
    for (Entry entry : entries) {
      if (isUsable(entry)) {
        queueSweep();
        return;
      }
    }
    stop();
  }

  private void stop() {
    handler.removeCallbacks(nextSweep);
    waiting = false;
    clearSweep();
  }

  private void clearSweep() {
    handler.removeCallbacks(nextFrame);
    if (active != null) {
      active.overlay.setStep(-1);
      active = null;
    }
  }

  private void queueSweep() {
    if (!enabled || waiting || active != null) return;
    for (Entry entry : entries) {
      if (!isUsable(entry)) continue;
      waiting = true;
      handler.postDelayed(nextSweep, FavoriteCrtTiming.rest(random.nextInt(FavoriteCrtTiming.REST_CHOICES)));
      return;
    }
  }

  private void beginSweep() {
    waiting = false;
    if (!enabled) return;
    Entry choice = null;
    Entry repeat = null;
    int count = 0;
    // Reservoir sampling makes every visible non-repeating tile equally likely.
    for (Entry entry : entries) {
      if (!isUsable(entry) || entry.tile.isPressed()) continue;
      if (entry.identity.equals(lastIdentity)) repeat = entry;
      else if (random.nextInt(++count) == 0) choice = entry;
    }
    active = choice != null ? choice : repeat;
    if (active == null) {
      queueSweep();
      return;
    }
    lastIdentity = active.identity;
    startedAt = SystemClock.uptimeMillis();
    animateSweep();
  }

  private void animateSweep() {
    if (active == null) return;
    long now = SystemClock.uptimeMillis();
    long elapsed = now - startedAt;
    int step = FavoriteCrtTiming.step(elapsed);
    if (!enabled || !isUsable(active) || active.tile.isPressed() || step < 0) {
      clearSweep();
      queueSweep();
      return;
    }
    active.overlay.setStep(step);
    handler.postDelayed(nextFrame, FavoriteCrtTiming.next(elapsed));
  }

  private boolean isUsable(Entry entry) {
    View tile = entry.tile;
    return tile.isAttachedToWindow() && tile.isShown()
        && tile.getWindowVisibility() == View.VISIBLE && tile.getAlpha() > 0f
        && tile.getBackground() == entry.background && tile.getLocalVisibleRect(visible)
        && !visible.isEmpty();
  }

  private final class Entry implements View.OnAttachStateChangeListener {
    final View tile;
    final ConsoleShellDrawable face;
    final Object identity;
    final Scanlines overlay;
    final LayerDrawable background;

    Entry(View tile, ConsoleShellDrawable face, Object identity) {
      this.tile = tile;
      this.face = face;
      this.identity = identity;
      int pixel = Math.max(1, Math.round(tile.getResources().getDisplayMetrics().density * .7f));
      overlay = new Scanlines(face, pixel);
      background = new LayerDrawable(new Drawable[] {face, overlay});
      background.setPaddingMode(LayerDrawable.PADDING_MODE_STACK);
    }

    @Override public void onViewAttachedToWindow(View ignored) {
      observeViewport(tile);
      queueSweep();
    }

    @Override public void onViewDetachedFromWindow(View ignored) {
      if (active == this) clearSweep();
      // Detach can be dispatched before View.isAttachedToWindow() changes. Do not let
      // the detached target be the one that keeps an idle callback alive.
      for (Entry entry : entries) {
        if (entry != this && isUsable(entry)) {
          queueSweep();
          return;
        }
      }
      stop();
    }
  }

  private final class Scanlines extends Drawable {
    private final ConsoleShellDrawable face;
    private final int pixel;
    private int step = -1;
    private int alpha = 255;
    private ColorFilter filter;

    Scanlines(ConsoleShellDrawable face, int pixel) {
      this.face = face;
      this.pixel = pixel;
    }

    void setStep(int value) {
      if (step == value) return;
      step = value;
      invalidateSelf();
    }

    @Override public void draw(Canvas canvas) {
      Rect b = getBounds();
      if (step < 0 || alpha == 0 || b.isEmpty()) return;
      int y = b.top + Math.round(b.height() * (.24f + .50f * step / (FavoriteCrtTiming.STEPS - 1)));
      int save = canvas.save();
      if (face.clipToFace(canvas)) {
        scan.setColorFilter(filter);
        scan.setColor((FavoriteCrtTiming.dark(step) * alpha / 255) << 24);
        canvas.drawRect(b.left, y - 4 * pixel, b.right, y - 3 * pixel, scan);
        canvas.drawRect(b.left, y - 2 * pixel, b.right, y - pixel, scan);
        canvas.drawRect(b.left, y + 2 * pixel, b.right, y + 3 * pixel, scan);
        scan.setColor(((FavoriteCrtTiming.light(step) * alpha / 255) << 24) | 0x00D0F3FF);
        canvas.drawRect(b.left, y, b.right, y + pixel, scan);
      }
      canvas.restoreToCount(save);
    }

    @Override public void setAlpha(int value) {
      if (alpha == value) return;
      alpha = value;
      invalidateSelf();
    }

    @Override public void setColorFilter(ColorFilter value) {
      filter = value;
      invalidateSelf();
    }

    @Override public int getOpacity() {
      return PixelFormat.TRANSLUCENT;
    }
  }
}
