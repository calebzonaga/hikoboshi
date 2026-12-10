package dev.kotoba.launcher;

import android.content.Context;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import java.util.function.Consumer;

/** Native focusable kana key: tap, flick, TalkBack actions, and D-pad center share one callback. */
final class KanaFlickKey extends Button {
  private static final KanaFlick.Direction[] ALTERNATIVES = {
    KanaFlick.Direction.LEFT, KanaFlick.Direction.UP,
    KanaFlick.Direction.RIGHT, KanaFlick.Direction.DOWN
  };
  private static final int[] ACTIONS = {
    R.id.kana_flick_left, R.id.kana_flick_up, R.id.kana_flick_right, R.id.kana_flick_down
  };
  private final AccessibilityManager accessibility;
  private final KanaFlick.Key key;
  private final Consumer<String> input;
  private final float threshold;
  private float downX, downY;
  private int pointer = -1;
  private boolean movedAway;

  KanaFlickKey(Context context, KanaFlick.Key key, Consumer<String> input) {
    super(context);
    this.key = key;
    this.input = input;
    accessibility = context.getSystemService(AccessibilityManager.class);
    float density = getResources().getDisplayMetrics().density;
    threshold = 15f * density;
    setMinWidth(Math.round(48 * density));
    setMinHeight(Math.round(48 * density));
    setText(KanaFlick.output(key, KanaFlick.Direction.CENTER));
    setOnClickListener(v -> insert(KanaFlick.Direction.CENTER));
    setAccessibilityDelegate(new View.AccessibilityDelegate() {
      @Override public void onInitializeAccessibilityNodeInfo(View view, AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(view, info);
        if (!isEnabled()) return;
        for (int i = 0; i < ACTIONS.length; i++) {
          String kana = KanaFlick.output(key, ALTERNATIVES[i]);
          if (!kana.isEmpty()) info.addAction(new AccessibilityNodeInfo.AccessibilityAction(
              ACTIONS[i], kana + " を入力 · Insert " + kana));
        }
      }
      @Override public boolean performAccessibilityAction(View view, int action, Bundle args) {
        for (int i = 0; i < ACTIONS.length; i++)
          if (ACTIONS[i] == action) return insert(ALTERNATIVES[i]);
        return super.performAccessibilityAction(view, action, args);
      }
    });
  }

  private boolean insert(KanaFlick.Direction direction) {
    String kana = KanaFlick.output(key, direction);
    if (kana.isEmpty() || !isEnabled() || !isAttachedToWindow() || !isShown()) return false;
    input.accept(kana);
    return true;
  }

  @Override public boolean onTouchEvent(MotionEvent event) {
    if (!isEnabled() || (accessibility != null && accessibility.isTouchExplorationEnabled())) {
      if (pointer != -1) endTouch();
      return super.onTouchEvent(event);
    }
    switch (event.getActionMasked()) {
      case MotionEvent.ACTION_DOWN:
        pointer = event.getPointerId(0);
        downX = event.getX();
        downY = event.getY();
        movedAway = false;
        setPressed(true);
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
        return true;
      case MotionEvent.ACTION_MOVE:
        int index = event.findPointerIndex(pointer);
        if (index >= 0) {
          KanaFlick.Direction direction = KanaFlickMotion.direction(
              event.getX(index) - downX, event.getY(index) - downY, threshold);
          movedAway |= direction != KanaFlick.Direction.CENTER;
        }
        return true;
      case MotionEvent.ACTION_UP:
        KanaFlick.Direction choice = pointer == event.getPointerId(0)
            ? KanaFlickMotion.finish(event.getX() - downX, event.getY() - downY, threshold, movedAway)
            : null;
        endTouch();
        if (choice == KanaFlick.Direction.CENTER) performClick();
        else insert(choice);
        return true;
      case MotionEvent.ACTION_POINTER_DOWN:
      case MotionEvent.ACTION_CANCEL:
        endTouch();
        return true;
      default:
        return true;
    }
  }

  @Override protected void onDetachedFromWindow() {
    endTouch();
    super.onDetachedFromWindow();
  }

  private void endTouch() {
    pointer = -1;
    movedAway = false;
    setPressed(false);
    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
  }
}
