package dev.kotoba.launcher;

import android.graphics.Insets;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableWrapper;
import android.os.Build;
import android.view.DisplayCutout;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.WindowInsets;
import android.widget.ScrollView;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;

/** Redistributes only proven free pieces of a side-cutout band on landscape Home. */
final class LandscapeHomeInsets implements View.OnAttachStateChangeListener,
    ViewTreeObserver.OnGlobalLayoutListener {
  static final int LEFT = 1, RIGHT = 2;

  private final ViewGroup root;
  private final ScrollView viewport;
  private final int gutter, clearance;
  private final ArrayList<Row> rows = new ArrayList<>();
  private final IdentityHashMap<ViewGroup, Integer> originalClipping = new IdentityHashMap<>();
  private final IdentityHashMap<ViewGroup, Boolean> usedParents = new IdentityHashMap<>();
  private final int[] rootXY = new int[2], rowXY = new int[2];
  private ViewTreeObserver observer;
  private int displayWidth, leftDepth, rightDepth, keepLeft, keepRight;
  private int leftTop, leftBottom, rightTop, rightBottom;

  LandscapeHomeInsets(ViewGroup root, ScrollView viewport, int gutter, int clearance) {
    this.root = root;
    this.viewport = viewport;
    this.gutter = gutter;
    this.clearance = clearance;
    root.addOnAttachStateChangeListener(this);
    if (root.isAttachedToWindow()) onViewAttachedToWindow(root);
  }

  void add(View view, int sides) {
    if (view.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)
      rows.add(new Row(view, sides));
  }

  void setGeometry(DisplayCutout physical, int width, WindowInsets insets) {
    displayWidth = width;
    leftTop = rightTop = Integer.MAX_VALUE;
    leftBottom = rightBottom = Integer.MIN_VALUE;
    leftDepth = rightDepth = 0;
    if (physical == null || width <= 0) {
      onGlobalLayout(); // Reapply the full inset when rotation leaves actual lens geometry unknown.
      return;
    }
    leftDepth = physical.getSafeInsetLeft();
    rightDepth = physical.getSafeInsetRight();
    for (Rect rect : physical.getBoundingRects()) {
      if (rect.isEmpty()) continue;
      if (leftDepth > 0 && rect.left < leftDepth && rect.right > 0) {
        leftTop = Math.min(leftTop, rect.top);
        leftBottom = Math.max(leftBottom, rect.bottom);
      }
      if (rightDepth > 0 && rect.right > width - rightDepth && rect.left < width) {
        rightTop = Math.min(rightTop, rect.top);
        rightBottom = Math.max(rightBottom, rect.bottom);
      }
    }
    Insets gesture = insets.getSystemGestureInsets();
    Insets mandatory = insets.getMandatorySystemGestureInsets();
    Insets tappable = insets.getTappableElementInsets();
    keepLeft = Math.max(gesture.left, Math.max(mandatory.left, tappable.left));
    keepRight = Math.max(gesture.right, Math.max(mandatory.right, tappable.right));
    if (Build.VERSION.SDK_INT >= 30) {
      Insets nav = insets.getInsets(WindowInsets.Type.navigationBars());
      keepLeft = Math.max(keepLeft, nav.left);
      keepRight = Math.max(keepRight, nav.right);
    } else {
      // Android 10 combines more inset types in the stable band. Do not assume
      // that padding can be reclaimed if it could be a legacy navigation bar.
      keepLeft = Math.max(keepLeft, insets.getStableInsetLeft());
      keepRight = Math.max(keepRight, insets.getStableInsetRight());
    }
    // Insets can change without changing the root's measured size.
    onGlobalLayout();
  }

  @Override public void onViewAttachedToWindow(View view) {
    observer = view.getViewTreeObserver();
    observer.addOnGlobalLayoutListener(this);
  }

  @Override public void onViewDetachedFromWindow(View view) {
    if (observer != null && observer.isAlive()) observer.removeOnGlobalLayoutListener(this);
    observer = null;
    originalClipping.clear();
    usedParents.clear();
  }

  @Override public void onGlobalLayout() {
    if (!root.isAttachedToWindow() || root.getWidth() <= 0 || root.getHeight() <= 0) return;
    root.getLocationOnScreen(rootXY);
    int leftPad = root.getPaddingLeft(), rightPad = root.getPaddingRight();
    int leftBand = HomeWindowLayout.cutoutOverlap(leftDepth, rootXY[0], root.getWidth());
    int rightBand = HomeWindowLayout.cutoutOverlap(rightDepth,
        displayWidth - rootXY[0] - root.getWidth(), root.getWidth());
    boolean scrollable = viewport != null
        && (viewport.canScrollVertically(1) || viewport.canScrollVertically(-1));
    boolean changed = false;
    usedParents.clear();
    for (int i = 0; i < rows.size(); i++) {
      Row row = rows.get(i);
      View child = row.view;
      if (!(child.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) || !belongsToRoot(child)) {
        rows.remove(i--);
        continue;
      }
      int left = 0, right = 0;
      if (child.isShown() && child.getHeight() > 0 && (child.getParent() == root || !scrollable)) {
        child.getLocationOnScreen(rowXY);
        int top = rowXY[1], bottom = top + child.getHeight();
        // Measure against the original safe edge, excluding the margin this row already recovered.
        boolean direct = child.getParent() == root;
        int leftDistance = rowXY[0] + (direct ? row.left : 0) - rootXY[0] - leftPad;
        int rightDistance = rootXY[0] + root.getWidth() - rightPad
            - (rowXY[0] + child.getWidth() - (direct ? row.right : 0));
        if ((row.sides & LEFT) != 0 && leftDistance >= -clearance && leftDistance <= gutter)
          left = HomeWindowLayout.reclaimSide(leftPad, leftBand, keepLeft,
              top, bottom, leftTop, leftBottom, clearance);
        if ((row.sides & RIGHT) != 0 && rightDistance >= -clearance && rightDistance <= gutter)
          right = HomeWindowLayout.reclaimSide(rightPad, rightBand, keepRight,
              top, bottom, rightTop, rightBottom, clearance);
      }
      if (left != 0 || right != 0) allowSideExtension(child);
      if (left == row.left && right == row.right) continue;
      if (child.getParent() == root) {
        // Only direct children can have their true hit rectangles expanded:
        // descendants cannot receive events outside their parent's measured bounds.
        ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) child.getLayoutParams();
        params.setMargins(params.leftMargin + row.left - left, params.topMargin,
            params.rightMargin + row.right - right, params.bottomMargin);
        child.setLayoutParams(params);
        changed = true;
      } else if (!row.extendBackdrop(left, right)) continue;
      row.left = left;
      row.right = right;
    }
    for (Iterator<Map.Entry<ViewGroup, Integer>> it = originalClipping.entrySet().iterator(); it.hasNext(); ) {
      Map.Entry<ViewGroup, Integer> entry = it.next();
      if (usedParents.containsKey(entry.getKey())) continue;
      entry.getKey().setClipChildren((entry.getValue() & 1) != 0);
      entry.getKey().setClipToPadding((entry.getValue() & 2) != 0);
      it.remove();
    }
    if (changed && observer != null && observer.isAlive()) {
      // Don't draw the now-stale geometry between a margin change and its remeasure.
      ViewTreeObserver pending = observer;
      pending.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
        @Override public boolean onPreDraw() {
          if (pending.isAlive()) pending.removeOnPreDrawListener(this);
          return pending != observer; // If this Home detached, never intercept its replacement.
        }
      });
    }
  }

  private boolean belongsToRoot(View child) {
    View current = child;
    while (current != root && current.getParent() instanceof View)
      current = (View) current.getParent();
    return current == root;
  }

  private void allowSideExtension(View child) {
    View current = child;
    while (current != root && current.getParent() instanceof ViewGroup) {
      ViewGroup parent = (ViewGroup) current.getParent();
      usedParents.put(parent, true);
      if (!originalClipping.containsKey(parent)) {
        originalClipping.put(parent, (parent.getClipChildren() ? 1 : 0) | (parent.getClipToPadding() ? 2 : 0));
        parent.setClipChildren(false);
        parent.setClipToPadding(false);
      }
      current = parent;
    }
  }

  private static final class Row {
    final View view;
    final int sides;
    int left, right;
    SideBackdrop backdrop;

    Row(View view, int sides) {
      this.view = view;
      this.sides = sides;
    }

    boolean extendBackdrop(int left, int right) {
      if (backdrop == null) {
        Drawable face = view.getBackground();
        if (face == null || left == 0 && right == 0) return false;
        int l = view.getPaddingLeft(), t = view.getPaddingTop();
        int r = view.getPaddingRight(), b = view.getPaddingBottom();
        view.setBackground(null);
        backdrop = new SideBackdrop(face);
        view.setBackground(backdrop);
        view.setPadding(l, t, r, b);
      }
      backdrop.extend(left, right);
      return true;
    }
  }

  /** Decorative surface only, never expands the view or moves content outside its hit area. */
  private static final class SideBackdrop extends DrawableWrapper {
    private int left, right;

    SideBackdrop(Drawable face) { super(face); }

    void extend(int left, int right) {
      this.left = left;
      this.right = right;
      onBoundsChange(getBounds());
      invalidateSelf();
    }

    @Override protected void onBoundsChange(Rect bounds) {
      getDrawable().setBounds(bounds.left - left, bounds.top, bounds.right + right, bounds.bottom);
    }
  }
}
