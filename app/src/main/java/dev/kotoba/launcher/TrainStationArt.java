package dev.kotoba.launcher;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.view.animation.LinearInterpolator;

/** Platform postcard with a short exchange only when a different train is selected. */
final class TrainStationArt extends View {
  private final Paint paint = new Paint();
  private final RectF trainBounds = new RectF();
  private final boolean light;
  private TrainRoster.Model shown, wanted;
  private Bitmap train, departing, arriving;
  private ValueAnimator exchange;
  private int elapsed;
  private boolean motion;

  TrainStationArt(Context context, TrainRoster.Model model, boolean light) {
    super(context);
    shown = wanted = model;
    train = ShinkansenView.trainBitmap(model);
    this.light = light;
    setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
  }

  void showTrain(TrainRoster.Model model, boolean animate) {
    wanted = model;
    motion = animate;
    if (!canAnimate()) settle();
    else if (exchange == null) playNext();
  }

  private boolean canAnimate() {
    return motion && isAttachedToWindow() && isShown()
        && getWindowVisibility() == VISIBLE && getWidth() > 0;
  }

  private void playNext() {
    if (!TrainStationMotion.needsChange(shown, wanted)) return;
    if (!canAnimate()) { settle(); return; }
    TrainRoster.Model destination = wanted;
    departing = train;
    arriving = ShinkansenView.trainBitmap(destination);
    elapsed = 0;
    ValueAnimator animator = ValueAnimator.ofInt(0, TrainStationMotion.TOTAL_MS);
    exchange = animator;
    animator.setDuration(TrainStationMotion.TOTAL_MS);
    animator.setInterpolator(new LinearInterpolator());
    animator.addUpdateListener(frame -> {
      if (exchange != animator) return;
      elapsed = (Integer) frame.getAnimatedValue();
      invalidate();
    });
    animator.addListener(new AnimatorListenerAdapter() {
      @Override public void onAnimationEnd(Animator end) {
        if (exchange != animator) return;
        exchange = null;
        shown = destination;
        train = arriving;
        departing = arriving = null;
        if (TrainStationMotion.needsChange(shown, wanted)) playNext();
        else invalidate();
      }
    });
    animator.start();
  }

  private void settle() {
    ValueAnimator old = exchange;
    exchange = null; // Its end listener must not launch anything when canceled.
    if (old != null) old.cancel();
    departing = arriving = null;
    if (shown != wanted) {
      shown = wanted;
      train = ShinkansenView.trainBitmap(shown);
    }
    invalidate();
  }

  @Override protected void onDetachedFromWindow() {
    settle();
    super.onDetachedFromWindow();
  }

  @Override public void onVisibilityAggregated(boolean visible) {
    super.onVisibilityAggregated(visible);
    if (!visible && exchange != null) settle();
  }

  private void block(Canvas c, int left, int top, int right, int bottom, int color) {
    paint.setColor(color);
    c.drawRect(left, top, right, bottom, paint);
  }

  @Override protected void onDraw(Canvas c) {
    // At minimum width keep the sprite aspect intact; at wider widths extend the platform.
    float scale = Math.min(getWidth() / 128f, getHeight() / 43f);
    if (scale <= 0f) return;
    int width = (int) Math.ceil(getWidth() / scale);
    int height = (int) Math.ceil(getHeight() / scale);
    int y = height - 43;
    int save = c.save();
    c.scale(scale, scale);
    c.translate(0, y);

    int sky = light ? 0xff9fcfda : 0xff243850;
    int haze = light ? 0xffcee4df : 0xff38536a;
    int roof = light ? 0xff496875 : 0xff526577;
    int roofEdge = light ? 0xff293e47 : 0xff151f30;
    int deck = light ? 0xff859793 : 0xff4e646b;
    int track = light ? 0xff42565e : 0xff242d3a;
    int rail = light ? 0xffe4e7df : 0xff96a8b8;
    int yellow = light ? 0xfff7d45a : 0xffd9ae48;

    block(c, 0, -y, width, 43, sky);
    block(c, 0, 19, width, 30, haze);
    for (int x = 0; x < width; x += 25) {
      int rise = 2 + x % 7;
      block(c, x, 25 - rise, x + 15, 30, light ? 0xffa0bcbb : 0xff2d4054);
      block(c, x + 3, 22 - rise, x + 9, 25 - rise, light ? 0xffa0bcbb : 0xff2d4054);
    }
    int leftPost = width / 6;
    int rightPost = width - leftPost - 3;
    block(c, leftPost, 8, leftPost + 3, 30, roofEdge);
    block(c, leftPost + 1, 9, leftPost + 2, 30, roof);
    block(c, rightPost, 8, rightPost + 3, 30, roofEdge);
    block(c, rightPost + 1, 9, rightPost + 2, 30, roof);
    block(c, 0, 1, width, 7, roof);
    block(c, 0, 7, width, 10, roofEdge);
    block(c, 0, 2, width, 3, deck);
    block(c, leftPost + 5, 9, leftPost + 15, 10, 0xffffdfa0);
    block(c, rightPost - 12, 9, rightPost - 2, 10, 0xffffdfa0);

    // Passenger bench, tactile boarding line, ballast, ties, steel rail.
    block(c, leftPost + 7, 25, leftPost + 22, 27, roofEdge);
    block(c, leftPost + 8, 27, leftPost + 10, 30, roofEdge);
    block(c, leftPost + 19, 27, leftPost + 21, 30, roofEdge);
    block(c, 0, 30, width, 33, deck);
    block(c, 0, 33, width, 35, yellow);
    for (int x = 1; x < width; x += 3) block(c, x, 33, x + 1, 34, roof);
    block(c, 0, 35, width, 43, track);
    for (int x = 2; x < width; x += 7) block(c, x, 36, x + 2, 43, deck);
    block(c, 0, 37, width, 38, rail);
    block(c, 0, 40, width, 41, rail);
    Bitmap draw = train;
    int trainX = Math.round((width - TrainPixelSprites.WIDTH) / 2f);
    if (exchange != null) {
      int phase = TrainStationMotion.phase(elapsed);
      draw = phase == TrainStationMotion.DEPARTING ? departing
          : phase == TrainStationMotion.ARRIVING ? arriving : null;
      trainX = TrainStationMotion.x(width, TrainPixelSprites.WIDTH, elapsed);
    }
    if (draw != null) {
      trainBounds.set(trainX, 23, trainX + TrainPixelSprites.WIDTH, 41);
      paint.setColor(0xffffffff);
      paint.setFilterBitmap(false);
      c.drawBitmap(draw, null, trainBounds, paint);
    }
    c.restoreToCount(save);
  }
}
