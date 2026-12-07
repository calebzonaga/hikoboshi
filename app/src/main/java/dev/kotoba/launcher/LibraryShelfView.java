package dev.kotoba.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

/** A tiny original pixel bookshelf. One entrance, then a static scene. */
final class LibraryShelfView extends View {
  private static final long OPEN_MS = 720;
  private final Paint ink = new Paint();
  private final int face, shadow, page, accent;
  private static final long NO_DEADLINE = -1L;
  private long started = -1, nextDeadline = NO_DEADLINE;
  private final Runnable nextFrame = this::redrawFrame;
  private boolean motion, visible, played;

  LibraryShelfView(Context context, int face, int shadow, int page, int accent) {
    super(context);
    this.face = face;
    this.shadow = shadow;
    this.page = page;
    this.accent = accent;
    setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    ink.setAntiAlias(false);
  }

  void setMotionEnabled(boolean enabled) {
    if (motion == enabled) return;
    motion = enabled;
    if (!motion) finishEntrance();
    else startIfVisible();
    if (visible) invalidate();
  }

  @Override public void onVisibilityAggregated(boolean visible) {
    super.onVisibilityAggregated(visible);
    this.visible = visible;
    if (!visible) finishEntrance();
    else startIfVisible();
  }

  @Override protected void onDetachedFromWindow() {
    finishEntrance();
    visible = false;
    super.onDetachedFromWindow();
  }

  private void startIfVisible() {
    if (!motion || !visible || played) return;
    played = true;
    started = SystemClock.uptimeMillis();
    invalidate();
  }

  @Override protected void onDraw(Canvas canvas) {
    super.onDraw(canvas);
    if (getWidth() == 0 || getHeight() == 0) return;
    long now = started < 0 ? 0L : SystemClock.uptimeMillis();
    long elapsed = started < 0 ? OPEN_MS : now - started;
    if (elapsed >= OPEN_MS) finishEntrance();
    // Hold each pixel frame briefly instead of running an idle animator.
    int frame = Math.min(9, (int) (elapsed * 10 / OPEN_MS));
    float scale = Math.min(getWidth() / 104f, getHeight() / 31f);
    int save = canvas.save();
    canvas.translate(Math.round((getWidth() - 104 * scale) / 2),
        Math.round((getHeight() - 31 * scale) / 2));
    canvas.scale(scale, scale);
    rect(canvas, 4, 25, 100, 28, shadow);
    rect(canvas, 6, 24, 98, 26, face);
    for (int i = 0; i < 6; i++) {
      int x = 10 + i * 7, y = 6 + (i * 5 % 7);
      int color = i % 3 == 0 ? accent : face;
      rect(canvas, x, y, x + 5, 24, color);
      rect(canvas, x + 1, y + 3, x + 4, y + 4, shadow);
      rect(canvas, x + 1, 19, x + 4, 21, shadow);
    }
    int width = Math.min(17, 2 + frame * 2);
    rect(canvas, 76 - width, 12, 76 + width, 24, shadow);
    rect(canvas, 76 - width, 10, 76 - width + 3, 21, accent);
    rect(canvas, 79 - width, 12, 76, 23, page);
    rect(canvas, 76, 12, 73 + width, 23, page);
    rect(canvas, 73 + width, 10, 76 + width, 21, accent);
    rect(canvas, 75, 13, 77, 23, shadow);
    if (width >= 9) for (int y = 15; y <= 19; y += 2) {
      rect(canvas, 81 - width, y, 73, y + 1, face);
      rect(canvas, 79, y, 71 + width, y + 1, face);
    }
    canvas.restoreToCount(save);
    if (started >= 0 && motion && visible) {
      long deadline = started + ((frame + 1L) * OPEN_MS + 9) / 10;
      scheduleRedraw(deadline, now);
    }
  }

  private void finishEntrance() {
    started = -1;
    cancelRedraw();
  }

  private void cancelRedraw() {
    if (nextDeadline == NO_DEADLINE) return;
    removeCallbacks(nextFrame);
    nextDeadline = NO_DEADLINE;
  }

  private void redrawFrame() {
    nextDeadline = NO_DEADLINE;
    if (started >= 0 && motion && visible && isAttachedToWindow()) invalidate();
  }

  private void scheduleRedraw(long deadline, long now) {
    if (deadline == nextDeadline || !isAttachedToWindow()) return;
    cancelRedraw();
    if (postDelayed(nextFrame, Math.max(1L, deadline - now))) nextDeadline = deadline;
  }

  private void rect(Canvas canvas, int left, int top, int right, int bottom, int color) {
    if (right <= left) return;
    ink.setColor(color);
    canvas.drawRect(left, top, right, bottom, ink);
  }
}
