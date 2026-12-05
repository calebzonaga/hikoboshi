package dev.kotoba.launcher;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import java.util.ArrayList;
import java.util.Random;

/** Gives one occupied Favorites tile a soft, occasional console-style reflection. */
final class FavoritesShine {
  private static final long MIN_REST_MS = 9000L;
  private static final int EXTRA_REST_MS = 7001;
  private static final long SWEEP_MS = 760L;

  private final Handler handler = new Handler(Looper.getMainLooper());
  private final Random random = new Random();
  private final ArrayList<Entry> entries = new ArrayList<>();
  private final Matrix shaderMatrix = new Matrix();
  private final float[] transform = {1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f};
  private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final LinearGradient gradient = new LinearGradient(0f, 0f, 1f, 0f,
      new int[] {0x00F5FFFF, 0x0CD8F6FF, 0x25FFFFFF, 0x0BECFAFF, 0x00F5FFFF},
      new float[] {0f, .3f, .51f, .69f, 1f}, Shader.TileMode.CLAMP);
  private final Runnable nextSweep = this::beginSweep;
  private final Runnable nextFrame = this::animateSweep;
  private boolean enabled;
  private boolean waiting;
  private long startedAt;
  private Entry active;
  private Object lastIdentity;

  FavoritesShine() {
    sheen.setShader(gradient);
  }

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
    queueSweep();
  }

  /** Prior to replacing the tray, release its targets and any pending work. */
  void reset() {
    stop();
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
    if (value) queueSweep();
    else stop();
  }

  private void stop() {
    handler.removeCallbacks(nextSweep);
    waiting = false;
    clearSweep();
  }

  private void clearSweep() {
    handler.removeCallbacks(nextFrame);
    if (active != null) {
      active.overlay.setPosition(-1f);
      active = null;
    }
  }

  private void queueSweep() {
    if (!enabled || waiting || active != null) return;
    for (Entry entry : entries) {
      if (!isUsable(entry)) continue;
      waiting = true;
      handler.postDelayed(nextSweep, MIN_REST_MS + random.nextInt(EXTRA_REST_MS));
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
    if (!enabled || !isUsable(active) || active.tile.isPressed()
        || elapsed >= SWEEP_MS) {
      clearSweep();
      queueSweep();
      return;
    }
    active.overlay.setPosition(elapsed / (float) SWEEP_MS);
    handler.postDelayed(nextFrame, AmbientCadence.delayUntilNextFrame(now, 2));
  }

  private static boolean isUsable(Entry entry) {
    View tile = entry.tile;
    return tile.isAttachedToWindow() && tile.isShown()
        && tile.getWindowVisibility() == View.VISIBLE && tile.getAlpha() > 0f
        && tile.getBackground() == entry.background;
  }

  private final class Entry implements View.OnAttachStateChangeListener {
    final View tile;
    final ConsoleShellDrawable face;
    final Object identity;
    final Polish overlay;
    final LayerDrawable background;

    Entry(View tile, ConsoleShellDrawable face, Object identity) {
      this.tile = tile;
      this.face = face;
      this.identity = identity;
      overlay = new Polish(face);
      background = new LayerDrawable(new Drawable[] {face, overlay});
      background.setPaddingMode(LayerDrawable.PADDING_MODE_STACK);
    }

    @Override public void onViewAttachedToWindow(View ignored) {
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

  private final class Polish extends Drawable {
    private final ConsoleShellDrawable face;
    private float position = -1f;
    private int alpha = 255;
    private ColorFilter filter;

    Polish(ConsoleShellDrawable face) {
      this.face = face;
    }

    void setPosition(float value) {
      if (position == value) return;
      position = value;
      invalidateSelf();
    }

    @Override public void draw(Canvas canvas) {
      Rect b = getBounds();
      if (position < 0f || alpha == 0 || b.isEmpty()) return;
      float breadth = Math.min(b.width() * .34f, b.height() * .67f);
      float lean = b.height() * .44f;
      float span = b.width() + breadth + lean;
      // The stripe tilts into the sweep; its entire gradient has zero alpha at both
      // ends, so it can enter and leave without an edge flash.
      transform[0] = breadth;
      transform[1] = -.44f;
      transform[2] = b.left - breadth + span * position + .44f * b.top;
      shaderMatrix.setValues(transform);
      gradient.setLocalMatrix(shaderMatrix);
      sheen.setAlpha(alpha);
      sheen.setColorFilter(filter);
      int save = canvas.save();
      if (face.clipToFace(canvas)) canvas.drawRect(b, sheen);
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
