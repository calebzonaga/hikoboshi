package dev.kotoba.launcher;

import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityManager;
import java.util.function.BooleanSupplier;

/** Leaves native click/Examine available while arbitrating direct finger taps on the train. */
final class TrainCardTouch implements View.OnTouchListener, View.OnAttachStateChangeListener {
  private final View card;
  private final ExamineTouch examine;
  private final Runnable express;
  private final BooleanSupplier active;
  private final AccessibilityManager accessibility;
  private final TrainTapGesture taps;
  private final int timeout;
  private boolean direct;
  private final Runnable confirm = this::confirmTap;
  private final View.OnTouchListener finger = this::fingerGesture;

  TrainCardTouch(View card, ExamineTouch examine, Runnable express, BooleanSupplier active) {
    this.card = card;
    this.examine = examine;
    this.express = express;
    this.active = active;
    accessibility = card.getContext().getSystemService(AccessibilityManager.class);
    timeout = ViewConfiguration.getDoubleTapTimeout();
    ViewConfiguration config = ViewConfiguration.get(card.getContext());
    taps = new TrainTapGesture(timeout,
        ExamineHoldTiming.delay(ViewConfiguration.getLongPressTimeout()),
        config.getScaledTouchSlop(), config.getScaledDoubleTapSlop());
    card.addOnAttachStateChangeListener(this);
  }

  @Override public boolean onTouch(View view, MotionEvent event) {
    return examine.onTouch(view, event, finger);
  }

  private boolean fingerGesture(View view, MotionEvent event) {
    switch (event.getActionMasked()) {
      case MotionEvent.ACTION_DOWN:
        direct = event.getToolType(0) == MotionEvent.TOOL_TYPE_FINGER && !touchExploration();
        card.removeCallbacks(confirm);
        if (!direct) taps.cancel();
        else if (taps.down(event.getEventTime(), event.getX(), event.getY())
            == TrainTapGesture.Result.SINGLE && canAct()) card.performClick();
        return false;
      case MotionEvent.ACTION_MOVE:
        if (direct) taps.move(event.getX(), event.getY());
        return false;
      case MotionEvent.ACTION_POINTER_DOWN:
        taps.cancel();
        return false;
      case MotionEvent.ACTION_CANCEL:
        // Also called by ExamineTouch and parent swipes; no delayed action may survive them.
        cancel();
        return false;
      case MotionEvent.ACTION_UP:
        if (!direct) return false;
        direct = false;
        TrainTapGesture.Result result = taps.up(event.getEventTime(), event.getX(), event.getY());
        // Cancel native click/press without consuming DOWN or interrupting Examine.
        examine.cancel();
        card.cancelLongPress();
        MotionEvent cancel = MotionEvent.obtain(event);
        cancel.setAction(MotionEvent.ACTION_CANCEL);
        card.onTouchEvent(cancel);
        cancel.recycle();
        if (result == TrainTapGesture.Result.CONFIRM_SINGLE) {
          long wait = event.getEventTime() + timeout - SystemClock.uptimeMillis();
          card.postDelayed(confirm, Math.max(0L, wait));
        } else if (result == TrainTapGesture.Result.DOUBLE && canAct()) express.run();
        return true;
      default:
        return false;
    }
  }

  private boolean touchExploration() {
    return accessibility != null && accessibility.isTouchExplorationEnabled();
  }

  private boolean canAct() {
    return card.isAttachedToWindow() && card.isShown() && card.hasWindowFocus()
        && card.isEnabled() && active.getAsBoolean() && !touchExploration();
  }

  private void confirmTap() {
    if (taps.confirm() == TrainTapGesture.Result.SINGLE && canAct()) card.performClick();
  }

  private void cancel() {
    card.removeCallbacks(confirm);
    taps.cancel();
    direct = false;
  }

  @Override public void onViewAttachedToWindow(View view) {}

  @Override public void onViewDetachedFromWindow(View view) { cancel(); }
}
