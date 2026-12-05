package dev.kotoba.launcher;

import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableWrapper;

/** Shared control feedback that preserves the outline, padding, and reduced-motion behavior. */
final class ControlSurfaceDrawable extends DrawableWrapper {
  private final PorterDuffColorFilter pressed, focused;
  private PorterDuffColorFilter current;

  ControlSurfaceDrawable(Drawable face, int tint, boolean light) {
    super(face);
    pressed = filter(tint, light ? 42 : 55);
    focused = filter(tint, light ? 23 : 33);
  }

  @Override public boolean isStateful() { return true; }

  @Override protected boolean onStateChange(int[] state) {
    boolean changed = super.onStateChange(state);
    boolean enabled = false, down = false, hasFocus = false;
    for (int value : state) {
      enabled |= value == android.R.attr.state_enabled;
      down |= value == android.R.attr.state_pressed;
      hasFocus |= value == android.R.attr.state_focused;
    }
    PorterDuffColorFilter next = !enabled ? null : down ? pressed : hasFocus ? focused : null;
    if (next == current) return changed;
    current = next;
    getDrawable().setColorFilter(current);
    return true;
  }

  private static PorterDuffColorFilter filter(int tint, int alpha) {
    return new PorterDuffColorFilter((alpha << 24) | (tint & 0x00ffffff), PorterDuff.Mode.SRC_ATOP);
  }
}
