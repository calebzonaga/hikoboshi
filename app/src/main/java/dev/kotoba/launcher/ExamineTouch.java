package dev.kotoba.launcher;

import android.os.Handler;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityManager;
import android.widget.EditText;
import android.widget.TextView;
import java.lang.ref.WeakReference;

/** One short, cancelable touch deadline for launcher labels that explicitly support Examine. */
final class ExamineTouch implements View.OnTouchListener {
  private final Handler handler;
  private final Runnable fire = this::examine;
  private View armed;
  private View.OnTouchListener armedDelegate;
  private WeakReference<View> consumed;
  private float downX, downY;
  private long downTime;
  private int slop;

  ExamineTouch(Handler handler) { this.handler = handler; }

  @Override public boolean onTouch(View view, MotionEvent event) {
    return onTouch(view, event, null);
  }

  boolean onTouch(View view, MotionEvent event, View.OnTouchListener delegate) {
    int action = event.getActionMasked();
    if (action == MotionEvent.ACTION_DOWN) cancel();
    if (consumed != null && consumed.get() == view) {
      if (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_UP) cancel();
      return true;
    }
    if (delegate != null && delegate.onTouch(view, event)) return true;
    if (action == MotionEvent.ACTION_DOWN) {
      int nativeDelay = ViewConfiguration.getLongPressTimeout();
      int delay = ExamineHoldTiming.delay(nativeDelay);
      if (delay == nativeDelay || event.getToolType(0) != MotionEvent.TOOL_TYPE_FINGER
          || !view.isEnabled() || !view.isLongClickable() || view instanceof EditText
          || (view instanceof TextView && ((TextView) view).isTextSelectable())) return false;
      AccessibilityManager accessibility =
          view.getContext().getSystemService(AccessibilityManager.class);
      if (accessibility != null && accessibility.isTouchExplorationEnabled()) return false;
      armed = view;
      armedDelegate = delegate;
      downTime = event.getDownTime();
      downX = event.getX();
      downY = event.getY();
      slop = ViewConfiguration.get(view.getContext()).getScaledTouchSlop();
      handler.postDelayed(fire, delay);
    } else if (armed == view) {
      if (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_UP) cancel();
      else if (ExamineHoldTiming.abandonsTouch(action == MotionEvent.ACTION_POINTER_DOWN,
          action == MotionEvent.ACTION_MOVE, downX, downY, event.getX(), event.getY(), slop)) {
        // Stop the framework's pending click and long click too. A wide row could otherwise
        // still launch or open Examine after the finger moved well away from where it landed.
        cancelChildGesture(view, delegate);
        return true;
      }
    }
    return false; // Preserve native taps, accessibility actions, and parent interception.
  }

  private void examine() {
    View view = armed;
    View.OnTouchListener delegate = armedDelegate;
    armed = null;
    armedDelegate = null;
    if (view == null || !view.isAttachedToWindow() || !view.hasWindowFocus()
        || !view.isPressed() || !view.isEnabled() || !view.isLongClickable()
        || !view.performLongClick()) return;
    cancelChildGesture(view, delegate);
  }

  private void cancelChildGesture(View view, View.OnTouchListener delegate) {
    cancel();
    consumed = new WeakReference<>(view);
    view.cancelLongPress();
    // Clear the native tap/pressed state without sending a second event through the hierarchy.
    MotionEvent cancel = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(),
        MotionEvent.ACTION_CANCEL, downX, downY, 0);
    if (delegate != null) delegate.onTouch(view, cancel);
    view.onTouchEvent(cancel);
    cancel.recycle();
  }

  void cancel() {
    handler.removeCallbacks(fire);
    armed = null;
    armedDelegate = null;
    consumed = null;
  }
}
