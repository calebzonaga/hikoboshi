package dev.kotoba.launcher;

import android.app.Activity;
import android.content.DialogInterface;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.InputMethodManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.*;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;

/** A modal panel hosted inside Kotoba's own Activity content and window. */
final class LauncherDialog implements DialogInterface {
  static final class Builder {
    final Activity activity;
    final View insetsSource;
    final Runnable onDismiss;
    CharSequence title, message;
    boolean nested, neonOutline, pinnedActions, recycleChoiceRows;
    int fittedWidthDp, fittedHeightDp;
    View body, opener, keyboardOpener;
    Runnable userDismiss;
    CharSequence[] items;
    OnClickListener itemClick;
    BiConsumer<View, CharSequence> actionInspector, headingInspector;
    java.util.function.Consumer<String> actionFeedback;
    java.util.function.BooleanSupplier positiveValidation;
    BiConsumer<View, Integer> itemInspector;
    Typeface typeface;
    final Map<Integer, Action> actions = new LinkedHashMap<>();
    Builder(Activity activity, View insetsSource, Runnable onDismiss) {
      this.activity = activity; this.insetsSource = insetsSource; this.onDismiss = onDismiss;
    }
    Builder setTitle(CharSequence value) { title = value; return this; }
    Builder setMessage(CharSequence value) { message = value; return this; }
    Builder setView(View value) { body = value; return this; }
    /** Give a self-scrolling pane exact bounds inside the console's safe-area margins. */
    Builder fitPane(int widthDp, int heightDp) {
      fittedWidthDp = widthDp;
      fittedHeightDp = heightDp;
      return this;
    }
    boolean compactActions;
    Builder inlineActions() { compactActions = true; return this; }
    Builder onUserDismiss(Runnable callback) { userDismiss = callback; return this; }
    /** For long notices: scroll the heading/body while keeping dismiss actions reachable. */
    Builder pinActions() { pinnedActions = true; return this; }
    Builder returnFocusTo(View value) { opener = value; return this; }
    Builder returnKeyboardFocusTo(View value) { keyboardOpener = value; return this; }
    Builder setTypeface(Typeface value) { typeface = value; return this; }
    Builder setNeonOutline(boolean value) { neonOutline = value; return this; }
    Builder setActionFeedback(java.util.function.Consumer<String> value) {
      actionFeedback = value; return this;
    }
    Builder allowNested() { nested = true; return this; }
    Builder inspectActions(BiConsumer<View, CharSequence> inspector) {
      actionInspector = inspector;
      return this;
    }
    Builder inspectHeading(BiConsumer<View, CharSequence> inspector) {
      headingInspector = inspector;
      return this;
    }
    Builder inspectListItems(BiConsumer<View, Integer> inspector) {
      itemInspector = inspector;
      return this;
    }
    Builder setItems(CharSequence[] value, OnClickListener click) {
      items = value; itemClick = click; return this;
    }
    /** Long secondary pickers can keep real buttons while recycling off-screen rows. */
    Builder recycleChoiceRows() { recycleChoiceRows = true; return this; }
    Builder setPositiveButton(CharSequence value, OnClickListener click) { return put(BUTTON_POSITIVE, value, click); }
    /** Validation runs before dismissing; a false result leaves the original editor intact. */
    Builder validatePositiveButton(java.util.function.BooleanSupplier check) {
      positiveValidation = check;
      return this;
    }
    Builder setNegativeButton(CharSequence value, OnClickListener click) { return put(BUTTON_NEGATIVE, value, click); }
    Builder setNeutralButton(CharSequence value, OnClickListener click) { return put(BUTTON_NEUTRAL, value, click); }
    private Builder put(int id, CharSequence value, OnClickListener click) {
      actions.put(id, new Action(value, click)); return this;
    }
    LauncherDialog create() { return new LauncherDialog(this); }
  }

  private static final class Action {
    final CharSequence name;
    final OnClickListener click;
    Action(CharSequence name, OnClickListener click) { this.name = name; this.click = click; }
  }

  private final Builder spec;
  private Layer layer;
  private View previous, focus, accessibilityFocus;
  private int priorAccessibility;
  private LauncherDialog(Builder spec) { this.spec = spec; }

  private static FrameLayout host(Activity activity) {
    View content = activity.findViewById(android.R.id.content);
    return content instanceof FrameLayout ? (FrameLayout) content : null;
  }

  private static Layer top(Activity activity) {
    FrameLayout host = host(activity);
    if (host == null || host.getChildCount() == 0) return null;
    View last = host.getChildAt(host.getChildCount() - 1);
    return last instanceof Layer ? (Layer) last : null;
  }

  static boolean isShowing(Activity activity) { return top(activity) != null; }

  boolean isPresented() { return layer != null && layer.isAttachedToWindow(); }
  boolean isTopPresented() { return isPresented() && layer == top(spec.activity); }

  private TextView presentedMessage;

  void replacePresentedMessage(CharSequence message) {
    if (isPresented() && presentedMessage != null) presentedMessage.setText(message);
  }

  static boolean dismissTop(Activity activity) {
    Layer last = top(activity);
    if (last == null) return false;
    last.owner.dismiss();
    return true;
  }

  static void dismissAll(Activity activity) {
    Layer last;
    // A screen rebuild or replacement is not a user returning to the underlying content.
    while ((last = top(activity)) != null) last.owner.dismiss(false);
  }

  LauncherDialog show(int top, int bottom, int edge, int foreground, int accent, boolean motion) {
    Activity activity = spec.activity;
    FrameLayout host = host(activity);
    if (layer != null || host == null || !host.isAttachedToWindow()
        || activity.isFinishing() || activity.isDestroyed()) return this;
    if (!spec.nested) dismissAll(activity);
    focus = activity.getCurrentFocus();
    if (focus instanceof EditText) hideKeyboard(focus);
    previous = host.getChildCount() == 0 ? null : host.getChildAt(host.getChildCount() - 1);
    if (previous != null) priorAccessibility = previous.getImportantForAccessibility();
    if (within(spec.keyboardOpener, previous)) focus = spec.keyboardOpener;
    if (previous != null && touchExploration(activity)) {
      accessibilityFocus = focusedAccessibilityChild(previous, new Rect());
      if (accessibilityFocus == null && within(spec.opener, previous)) accessibilityFocus = spec.opener;
    }

    Layer scrim = new Layer(activity, this, spec.insetsSource);
    scrim.setBackgroundColor(AppearanceMode.dialogScrim(previous instanceof Layer, top, bottom));
    scrim.setFocusableInTouchMode(true);
    scrim.setOnClickListener(view -> {
      feedback("back");
      dismiss();
    });
    scrim.setContentDescription("外側をタップして閉じる · Tap outside to close");

    LinearLayout panel = new LinearLayout(activity);
    panel.setOrientation(LinearLayout.VERTICAL);
    boolean pinned = spec.pinnedActions && !spec.actions.isEmpty();
    final ViewGroup frame;
    final LinearLayout actionParent;
    final ListView choiceList;
    if (spec.fittedWidthDp > 0) {
      frame = panel;
      actionParent = panel;
      choiceList = null;
    } else if (pinned) {
      LinearLayout fixed = new LinearLayout(activity) {
        @Override protected void onMeasure(int w, int h) {
          super.onMeasure(cappedWidth(w), h);
        }
      };
      fixed.setOrientation(LinearLayout.VERTICAL);
      ScrollView reader = new ScrollView(activity);
      reader.setScrollbarFadingEnabled(false);
      reader.addView(panel, new ScrollView.LayoutParams(-1, -2));
      // On a tall screen the dialog can wrap its message. On a short screen the
      // weighted reader shrinks before the unweighted actions, keeping them visible.
      fixed.addView(reader, new LinearLayout.LayoutParams(-1, -2, 1f));
      frame = fixed;
      actionParent = fixed;
      choiceList = null;
    } else if (spec.recycleChoiceRows && spec.items != null && spec.items.length > 0) {
      choiceList = new ListView(activity) {
        @Override protected void onMeasure(int w, int h) {
          super.onMeasure(cappedWidth(w), h);
        }
      };
      choiceList.setDivider(null);
      choiceList.setCacheColorHint(Color.TRANSPARENT);
      choiceList.setItemsCanFocus(true);
      choiceList.setSelector(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
      frame = choiceList;
      actionParent = new LinearLayout(activity);
      actionParent.setOrientation(LinearLayout.VERTICAL);
    } else {
      ScrollView scrollingFrame = new ScrollView(activity) {
        @Override protected void onMeasure(int w, int h) {
          super.onMeasure(cappedWidth(w), h);
        }
      };
      scrollingFrame.addView(panel, new ScrollView.LayoutParams(-1, -2));
      frame = scrollingFrame;
      actionParent = panel;
      choiceList = null;
    }
    ConsoleShellDrawable framePlate = ConsoleShellDrawable.chamfered(dp(17), dp(2), top, bottom, edge)
        .pixelEdges(spec.typeface != null);
    if (spec.neonOutline) framePlate.neonOutline(accent, .68f);
    frame.setBackground(framePlate);
    frame.setClickable(true); // Taps inside the panel never dismiss it accidentally.
    frame.setPadding(dp(16), dp(16), dp(16), dp(12));
    frame.setClipToPadding(true);

    int ink = contrast(foreground, top);
    if (spec.title != null && spec.title.length() > 0) {
      View mark = new View(activity);
      mark.setBackgroundColor(accent);
      mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
      panel.addView(mark, new LinearLayout.LayoutParams(dp(31), dp(3)));
      TextView title = text(spec.title, ink, 21);
      if (spec.typeface == null)
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
      title.setAccessibilityHeading(true);
      if (spec.headingInspector != null) spec.headingInspector.accept(title, spec.title);
      frame.setAccessibilityPaneTitle(spec.title);
      title.setPadding(dp(4), dp(7), dp(4), dp(9));
      panel.addView(title, new LinearLayout.LayoutParams(-1, -2));
      View rule = new View(activity);
      rule.setBackgroundColor((accent & 0x00ffffff) | 0x55000000);
      rule.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
      panel.addView(rule, new LinearLayout.LayoutParams(-1, Math.max(1, dp(1))));
    }
    // In the long-note layout the opt-out is visible before the long message.
    if (pinned) addBody(panel, ink, top, accent);
    if (spec.message != null && spec.message.length() > 0) {
      TextView message = text(spec.message, ink, 16);
      presentedMessage = message;
      message.setLineSpacing(dp(2), 1.05f);
      message.setPadding(dp(5), dp(11), dp(5), dp(8));
      panel.addView(message, new LinearLayout.LayoutParams(-1, -2));
    }
    if (!pinned) addBody(panel, ink, top, accent);
    if (spec.items != null && choiceList == null) for (int i = 0; i < spec.items.length; i++) {
      Button option = button(spec.items[i], top, bottom, edge, ink, accent, false);
      bindChoice(option, i);
      panel.addView(option, actionSize());
    }
    LinearLayout footer = spec.compactActions ? new LinearLayout(activity) : actionParent;
    if (spec.compactActions) {
      footer.setOrientation(LinearLayout.HORIZONTAL);
      actionParent.addView(footer, actionSize());
    }
    int[] order = {BUTTON_NEGATIVE, BUTTON_NEUTRAL, BUTTON_POSITIVE};
    for (int id : order) {
      Action action = spec.actions.get(id);
      if (action == null || action.name == null) continue;
      Button option = button(action.name, top, bottom, edge, ink, accent, id == BUTTON_POSITIVE);
      option.setOnClickListener(v -> {
        if (id == BUTTON_POSITIVE && spec.positiveValidation != null
            && !spec.positiveValidation.getAsBoolean()) return;
        feedback(id == BUTTON_NEGATIVE ? "back" : "select");
        dismiss();
        if (action.click != null) action.click.onClick(this, id);
      });
      if (spec.actionInspector != null) spec.actionInspector.accept(option, action.name);
      if (spec.compactActions) {
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, -2, 1f);
        if (footer.getChildCount() > 0) size.setMarginStart(dp(8));
        footer.addView(option, size);
      } else actionParent.addView(option, actionSize());
    }
    if (choiceList != null) {
      choiceList.addHeaderView(panel, null, false);
      if (actionParent.getChildCount() > 0) choiceList.addFooterView(actionParent, null, false);
      choiceList.setAdapter(new BaseAdapter() {
        @Override public int getCount() { return spec.items.length; }
        @Override public CharSequence getItem(int position) { return spec.items[position]; }
        @Override public long getItemId(int position) { return position; }
        @Override public boolean hasStableIds() { return true; }

        @Override public View getView(int position, View recycled, ViewGroup parent) {
          final LinearLayout row;
          final Button option;
          if (recycled instanceof LinearLayout && ((LinearLayout) recycled).getChildCount() == 1
              && ((LinearLayout) recycled).getChildAt(0) instanceof Button) {
            row = (LinearLayout) recycled;
            option = (Button) row.getChildAt(0);
          } else {
            row = new LinearLayout(activity);
            row.setPadding(0, dp(6), 0, 0);
            option = button("", top, bottom, edge, ink, accent, false);
            row.addView(option, new LinearLayout.LayoutParams(-1, -2));
          }
          option.setPressed(false);
          option.setText(getItem(position));
          bindChoice(option, position);
          return row;
        }
      });
    }

    boolean fitted = spec.fittedWidthDp > 0;
    scrim.addView(frame, new FrameLayout.LayoutParams(-1, fitted ? -1 : -2, Gravity.CENTER));
    layer = scrim;
    if (previous != null)
      previous.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    host.addView(scrim, new FrameLayout.LayoutParams(-1, -1));
    scrim.requestFocus();
    if (motion) {
      frame.setAlpha(0f);
      frame.setScaleX(.975f);
      frame.setScaleY(.975f);
      frame.setTranslationY(dp(12));
      frame.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
          .setDuration(175).setInterpolator(new DecelerateInterpolator()).start();
    }
    return this;
  }

  private int cappedWidth(int widthSpec) {
    int max = dp(430);
    return View.MeasureSpec.getMode(widthSpec) != View.MeasureSpec.UNSPECIFIED
        && View.MeasureSpec.getSize(widthSpec) > max
        ? View.MeasureSpec.makeMeasureSpec(max, View.MeasureSpec.EXACTLY) : widthSpec;
  }

  private void addBody(LinearLayout panel, int ink, int surface, int accent) {
    View item = spec.body;
    if (item == null) return;
    if (item instanceof ScrollView && ((ScrollView) item).getChildCount() == 1)
      item = ((ScrollView) item).getChildAt(0); // One scroll axis for text, body and focus.
    if (item.getParent() instanceof ViewGroup) ((ViewGroup) item.getParent()).removeView(item);
    styleInputs(item, ink, surface, accent);
    panel.addView(item, spec.fittedWidthDp > 0
        ? new LinearLayout.LayoutParams(-1, 0, 1f)
        : new LinearLayout.LayoutParams(-1, -2));
  }

  private void feedback(String cue) {
    if (spec.actionFeedback != null) spec.actionFeedback.accept(cue);
  }

  private LinearLayout.LayoutParams actionSize() {
    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
    params.topMargin = dp(6);
    return params;
  }

  private void bindChoice(Button option, int index) {
    option.setOnClickListener(v -> {
      feedback("select");
      dismiss();
      if (spec.itemClick != null) spec.itemClick.onClick(this, index);
    });
    if (spec.itemInspector != null) spec.itemInspector.accept(option, index);
  }

  private Button button(CharSequence label, int top, int bottom, int edge, int ink, int accent,
      boolean primary) {
    Button view = new Button(spec.activity);
    if (spec.actionFeedback != null) view.setHapticFeedbackEnabled(false);
    view.setText(label);
    view.setAllCaps(false);
    view.setTextSize(14);
    applyTypeface(view);
    view.setTextColor(ink);
    view.setMinHeight(dp(48));
    view.setPadding(dp(12), dp(6), dp(12), dp(6));
    // Match the bowed Favorites tiles while preserving button bounds and primary emphasis.
    ConsoleShellDrawable buttonPlate = ConsoleShellDrawable.bowed(dp(10),
        dp(primary ? 1.5f : 1.4f), top, bottom, primary ? accent : edge)
        .pixelControl(spec.typeface != null, spec.activity.getResources().getDisplayMetrics().density);
    if (spec.neonOutline) buttonPlate.neonOutline(accent, primary ? .58f : .32f);
    view.setBackground(new RippleDrawable(ColorStateList.valueOf((accent & 0x00ffffff) | 0x48000000),
        buttonPlate, null));
    return view;
  }

  private TextView text(CharSequence label, int color, float sp) {
    TextView view = new TextView(spec.activity);
    view.setText(label); view.setTextColor(color); view.setTextSize(sp);
    applyTypeface(view);
    return view;
  }

  private void applyTypeface(TextView view) {
    if (spec.typeface == null) return;
    view.setTypeface(spec.typeface);
    view.setTextLocale(Locale.JAPANESE);
  }

  private void styleInputs(View view, int ink, int surface, int accent) {
    if (view instanceof EditText) {
      EditText input = (EditText) view;
      applyTypeface(input);
      input.setTextColor(ink);
      input.setHintTextColor((ink & 0x00ffffff) | 0xbc000000);
      input.setBackgroundTintList(ColorStateList.valueOf(contrast(accent, surface)));
    } else if (view instanceof CompoundButton) {
      CompoundButton check = (CompoundButton) view;
      applyTypeface(check);
      check.setTextColor(ink);
      check.setButtonTintList(ColorStateList.valueOf(contrast(accent, surface)));
    }
    if (view instanceof ViewGroup) {
      ViewGroup group = (ViewGroup) view;
      for (int i = 0; i < group.getChildCount(); i++)
        styleInputs(group.getChildAt(i), ink, surface, accent);
    }
  }

  private static int contrast(int requested, int surface) {
    double a = Color.luminance(requested), b = Color.luminance(surface);
    return (Math.max(a, b) + .05) / (Math.min(a, b) + .05) >= 4.5 ? requested
        : b > .18 ? Color.BLACK : Color.WHITE;
  }

  private int dp(float n) {
    return Math.round(n * spec.activity.getResources().getDisplayMetrics().density);
  }

  private void hideKeyboard(View field) {
    InputMethodManager ime = spec.activity.getSystemService(InputMethodManager.class);
    if (ime != null && field.getWindowToken() != null)
      ime.hideSoftInputFromWindow(field.getWindowToken(), 0);
  }

  @Override public void cancel() { dismiss(); }

  @Override public void dismiss() { dismiss(true); }

  private void dismiss(boolean restoreFocus) {
    if (layer == null) return;
    Layer current = layer; layer = null;
    presentedMessage = null;
    FrameLayout dialogHost = current.getParent() instanceof FrameLayout
        ? (FrameLayout) current.getParent() : null;
    boolean wasTop = dialogHost != null && lastChild(dialogHost) == current;
    View priorLayer = previous, keyboardTarget = focus, spokenTarget = accessibilityFocus;
    View field = current.findFocus();
    if (field instanceof EditText) hideKeyboard(field);
    if (current.getParent() instanceof ViewGroup)
      ((ViewGroup) current.getParent()).removeView(current);
    if (previous != null) previous.setImportantForAccessibility(priorAccessibility);
    View automaticallyFocused = spec.activity.getCurrentFocus();
    previous = null;
    focus = null;
    accessibilityFocus = null;
    if (restoreFocus && spec.userDismiss != null) spec.userDismiss.run();
    if (spec.onDismiss != null) spec.onDismiss.run();
    if (restoreFocus && wasTop && priorLayer != null
        && (keyboardTarget != null || spokenTarget != null)) {
      // Let the action and its onDismiss work finish first. A preset change, page switch,
      // or replacement modal must not receive a focus request for the old view tree.
      dialogHost.postOnAnimation(() -> restorePriorFocus(dialogHost, priorLayer, keyboardTarget,
          spokenTarget, automaticallyFocused));
    }
  }

  private void restorePriorFocus(FrameLayout dialogHost, View priorLayer, View keyboardTarget,
      View spokenTarget, View automaticallyFocused) {
    Activity activity = spec.activity;
    if (activity.isFinishing() || activity.isDestroyed() || !activity.hasWindowFocus()
        || host(activity) != dialogHost || lastChild(dialogHost) != priorLayer
        || !priorLayer.isAttachedToWindow()) return;
    if (touchExploration(activity) && usableTarget(spokenTarget, priorLayer)
        && spokenTarget.isImportantForAccessibility()) {
      // The service may already have placed focus itself. Don't re-announce the same item.
      if (!spokenTarget.isAccessibilityFocused()
          && focusedAccessibilityChild(priorLayer, new Rect()) == null)
        spokenTarget.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
      return;
    }
    View currentFocus = activity.getCurrentFocus();
    if (!dialogHost.isInTouchMode() && usableTarget(keyboardTarget, priorLayer)
        && keyboardTarget.isFocusable() && currentFocus != keyboardTarget
        && (currentFocus == null || currentFocus == automaticallyFocused))
      keyboardTarget.requestFocus();
  }

  private static View lastChild(ViewGroup group) {
    return group.getChildCount() == 0 ? null : group.getChildAt(group.getChildCount() - 1);
  }

  static boolean touchExploration(Activity activity) {
    AccessibilityManager manager = activity.getSystemService(AccessibilityManager.class);
    return manager != null && manager.isTouchExplorationEnabled();
  }

  private static boolean usableTarget(View view, View layer) {
    return within(view, layer) && view.isAttachedToWindow() && view.isShown()
        && view.isEnabled() && view.getLocalVisibleRect(new Rect());
  }

  private static boolean within(View view, View ancestor) {
    while (view != null) {
      if (view == ancestor) return true;
      view = view.getParent() instanceof View ? (View) view.getParent() : null;
    }
    return false;
  }

  static View focusedAccessibilityChild(View view, Rect visible) {
    if (!view.isShown() || !view.getLocalVisibleRect(visible)) return null;
    if (view.isAccessibilityFocused()) return view;
    if (view instanceof ViewGroup) {
      ViewGroup group = (ViewGroup) view;
      for (int i = 0; i < group.getChildCount(); i++) {
        View found = focusedAccessibilityChild(group.getChildAt(i), visible);
        if (found != null) return found;
      }
    }
    return null;
  }

  private static final class Layer extends FrameLayout {
    final LauncherDialog owner;
    final View safe;
    Layer(Context context, LauncherDialog owner, View safe) {
      super(context); this.owner = owner; this.safe = safe;
    }
    @Override protected void onMeasure(int width, int height) {
      final int p = owner.dp(12);
      if (safe == null) setPadding(p, p, p, p);
      else setPadding(p + safe.getPaddingLeft(), p + safe.getPaddingTop(),
          p + safe.getPaddingRight(), p + safe.getPaddingBottom());
      if (owner.spec.fittedWidthDp > 0 && getChildCount() == 1) {
        LayoutParams bounds = (LayoutParams) getChildAt(0).getLayoutParams();
        bounds.width = Math.min(owner.dp(owner.spec.fittedWidthDp),
            Math.max(0, MeasureSpec.getSize(width) - getPaddingLeft() - getPaddingRight()));
        bounds.height = Math.min(owner.dp(owner.spec.fittedHeightDp),
            Math.max(0, MeasureSpec.getSize(height) - getPaddingTop() - getPaddingBottom()));
      }
      super.onMeasure(width, height);
    }
  }
}
