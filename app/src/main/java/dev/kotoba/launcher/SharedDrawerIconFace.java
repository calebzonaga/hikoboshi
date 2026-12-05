package dev.kotoba.launcher;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/** Gives each icon its own Drawable bounds and appearance without rebuilding the face geometry. */
final class SharedDrawerIconFace extends Drawable {
  private final Drawable face;
  private Paint composite;
  private int alpha = 255;

  SharedDrawerIconFace(Drawable face) { this.face = face; }

  @Override public void draw(Canvas canvas) {
    Rect output = getBounds(), source = face.getBounds();
    if (alpha == 0 || output.isEmpty() || source.isEmpty()) return;
    int state = canvas.save();
    canvas.translate(output.left, output.top);
    if (output.width() != source.width() || output.height() != source.height())
      canvas.scale(output.width() / (float) source.width(), output.height() / (float) source.height());
    // Only uncommon per-view alpha/filter effects need a layer. The normal path draws directly.
    if (composite != null) canvas.saveLayer(0f, 0f, source.width(), source.height(), composite);
    face.draw(canvas);
    canvas.restoreToCount(state);
  }

  @Override public int getAlpha() { return alpha; }

  @Override public void setAlpha(int value) {
    if (alpha == value) return;
    alpha = value;
    if (composite == null) composite = new Paint();
    composite.setAlpha(value);
    if (value == 255 && composite.getColorFilter() == null) composite = null;
    invalidateSelf();
  }

  @Override public void setColorFilter(ColorFilter filter) {
    if (composite == null && filter == null) return;
    if (composite == null) composite = new Paint();
    composite.setColorFilter(filter);
    if (filter == null && alpha == 255) composite = null;
    invalidateSelf();
  }

  @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
