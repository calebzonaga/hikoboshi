package dev.kotoba.launcher;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.text.Layout;
import android.text.TextUtils;
import android.view.accessibility.AccessibilityManager;
import android.view.animation.LinearInterpolator;
import android.widget.TextView;

/** A fixed touch/accessibility target; only the greeting ink moves inside this viewport. */
final class GreetingTickerView extends TextView {
  private static final LinearInterpolator LINEAR = new LinearInterpolator();

  private final AccessibilityManager accessibility;
  private final AccessibilityManager.TouchExplorationStateChangeListener explorationListener =
      enabled -> refreshPresentation();
  private final Runnable departure = this::startRoll;
  private boolean ambientActive, tickerPreferred, ticker, visible, touching;
  private int offset;
  private ValueAnimator roll;

  GreetingTickerView(Context context) {
    super(context);
    accessibility = context.getSystemService(AccessibilityManager.class);
    setTextDirection(TEXT_DIRECTION_LTR);
  }

  void setTickerPreferred(boolean preferred) {
    tickerPreferred = preferred;
    refreshPresentation();
  }

  void setAmbientActive(boolean active) {
    if (ambientActive == active) return;
    ambientActive = active;
    resetAndDwell();
  }

  void holdPosition(boolean hold) {
    if (touching == hold) return;
    touching = hold;
    if (hold) stopRoll();
    else resetAndDwell();
  }

  int greetingOffsetAt(float x, float y) {
    if (!ticker) return getOffsetForPosition(x, y);
    Layout layout = getLayout();
    if (layout == null || layout.getLineCount() == 0) return -1;
    float localX = x - getCompoundPaddingLeft() + offset;
    if (localX < 0 || localX >= layout.getLineWidth(0)) return -1;
    return layout.getOffsetForHorizontal(0, localX + layout.getLineLeft(0));
  }

  @Override protected void onAttachedToWindow() {
    super.onAttachedToWindow();
    if (accessibility != null)
      accessibility.addTouchExplorationStateChangeListener(explorationListener);
    refreshPresentation();
    resetAndDwell();
  }

  @Override protected void onDetachedFromWindow() {
    if (accessibility != null)
      accessibility.removeTouchExplorationStateChangeListener(explorationListener);
    visible = false;
    touching = false;
    stopRoll();
    moveTo(0);
    super.onDetachedFromWindow();
  }

  @Override public void onVisibilityAggregated(boolean isVisible) {
    super.onVisibilityAggregated(isVisible);
    if (visible != isVisible) {
      visible = isVisible;
      if (!visible) touching = false;
      resetAndDwell();
    }
  }

  @Override public void onWindowFocusChanged(boolean focused) {
    super.onWindowFocusChanged(focused);
    if (!focused) touching = false;
    refreshPresentation();
    resetAndDwell();
  }

  @Override protected void onSizeChanged(int w, int h, int oldWidth, int oldHeight) {
    super.onSizeChanged(w, h, oldWidth, oldHeight);
    if (ticker) resetAndDwell();
  }

  @Override protected void onTextChanged(CharSequence text, int start, int oldLength, int newLength) {
    super.onTextChanged(text, start, oldLength, newLength);
    if (ticker) resetAndDwell();
  }

  private void refreshPresentation() {
    boolean enabled = tickerPreferred && ValueAnimator.areAnimatorsEnabled()
        && (accessibility == null || !accessibility.isTouchExplorationEnabled());
    if (enabled == ticker) return;
    ticker = enabled;
    setHorizontallyScrolling(enabled);
    setMaxLines(enabled ? 1 : 2);
    setEllipsize(enabled ? null : TextUtils.TruncateAt.END);
    resetAndDwell();
  }

  private boolean canRun() {
    return ticker && ambientActive && visible && isAttachedToWindow() && hasWindowFocus()
        && !touching && length() > 0 && ValueAnimator.areAnimatorsEnabled();
  }

  private void resetAndDwell() {
    stopRoll();
    moveTo(0);
    if (canRun()) postDelayed(departure, GreetingTickerMotion.DWELL_MS);
  }

  private void stopRoll() {
    removeCallbacks(departure);
    if (roll == null) return;
    ValueAnimator previous = roll;
    roll = null;
    previous.cancel();
  }

  private void moveTo(int next) {
    if (offset == next) return;
    offset = next;
    invalidate();
  }

  private void startRoll() {
    if (!canRun()) return;
    Layout layout = getLayout();
    if (layout == null || layout.getLineCount() == 0) return;
    int viewport = getWidth() - getCompoundPaddingLeft() - getCompoundPaddingRight();
    int line = (int) Math.ceil(layout.getLineWidth(0));
    if (viewport < 1 || line < 1) return;
    ValueAnimator pass = ValueAnimator.ofInt(0, line + viewport);
    pass.setDuration(GreetingTickerMotion.durationMs(line, viewport,
        getResources().getDisplayMetrics().density));
    pass.setInterpolator(LINEAR);
    pass.addUpdateListener(animation -> moveTo(
        GreetingTickerMotion.position((int) animation.getAnimatedValue(), line, viewport)));
    pass.addListener(new AnimatorListenerAdapter() {
      @Override public void onAnimationEnd(Animator animation) {
        if (roll != animation) return;
        roll = null;
        moveTo(0);
        if (canRun()) postDelayed(departure, GreetingTickerMotion.DWELL_MS);
      }
    });
    roll = pass;
    pass.start();
  }

  @Override protected void onDraw(Canvas canvas) {
    Layout layout = getLayout();
    if (!ticker || layout == null || layout.getLineCount() == 0) {
      super.onDraw(canvas);
      return;
    }
    // Translate the ink without scrolling the View or sending accessibility scroll events.
    getPaint().setColor(getCurrentTextColor());
    getPaint().drawableState = getDrawableState();
    int save = canvas.save();
    canvas.clipRect(getCompoundPaddingLeft(), 0, getWidth() - getCompoundPaddingRight(), getHeight());
    canvas.translate(getCompoundPaddingLeft() - layout.getLineLeft(0) - offset,
        getBaseline() - layout.getLineBaseline(0));
    layout.draw(canvas);
    canvas.restoreToCount(save);
  }
}
