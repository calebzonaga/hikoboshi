package dev.kotoba.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RenderNode;
import android.os.Handler;
import android.os.SystemClock;
import android.text.TextUtils;
import android.widget.TextView;

/** Draws the clock's text as a seven-segment display without changing its accessible value. */
final class SegmentClockView extends TextView {
  private static final float HEIGHT = 40f;

  // Bit order: top, upper right, lower right, bottom, lower left, upper left, middle.
  private static final int[] DIGIT_MASK = {
      0x3f, 0x06, 0x5b, 0x4f, 0x66, 0x6d, 0x7d, 0x07, 0x7f, 0x6f
  };

  private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Path[] segments = {
      horizontal(1.4f), vertical(18.3f, 2.1f), vertical(18.3f, 20.5f),
      horizontal(38.6f), vertical(3.7f, 20.5f), vertical(3.7f, 2.1f),
      horizontal(20f)
  };

  private boolean pulseEnabled, visibleToUser;
  private final ClockPulseDeadline pulseDeadline = new ClockPulseDeadline();
  private final Runnable drawNextPulse = this::drawNextPulse;
  private String parsedText = "";
  private ClockGlyphLayout layout;
  private RenderNode digitNode;
  private int nodeWidth, nodeHeight, nodeColor;
  private float nodeLeft, nodeTop, nodeScale;

  SegmentClockView(Context context) {
    super(context);
    setSingleLine(true);
    setIncludeFontPadding(false);
  }

  void setColonPulseEnabled(boolean enabled) {
    if (pulseEnabled == enabled) return;
    pulseEnabled = enabled;
    cancelPulse();
    invalidate();
  }

  @Override public void onVisibilityAggregated(boolean visible) {
    super.onVisibilityAggregated(visible);
    visibleToUser = visible;
    if (visible && pulseEnabled) invalidate();
    if (!visible) cancelPulse();
  }

  @Override protected void onDetachedFromWindow() {
    cancelPulse();
    if (digitNode != null) digitNode.discardDisplayList();
    visibleToUser = false;
    super.onDetachedFromWindow();
  }

  private void cancelPulse() {
    if (pulseDeadline.clear()) removeCallbacks(drawNextPulse);
  }

  private void drawNextPulse() {
    pulseDeadline.clear();
    if (pulseEnabled && visibleToUser) invalidate();
  }

  private int colonColor(int color) {
    if (!pulseEnabled || !visibleToUser) return color;
    long now = SystemClock.uptimeMillis();
    int phase = ClockColonPulse.phase(System.currentTimeMillis());
    long deadline = ClockPulseDeadline.next(phase, now);
    if (!pulseDeadline.matches(deadline)) {
      cancelPulse();
      Handler attachedHandler = getHandler();
      if (attachedHandler != null && attachedHandler.postAtTime(drawNextPulse, deadline))
        pulseDeadline.arm(deadline);
    }
    int alpha = ClockColonPulse.alpha(Color.alpha(color), phase);
    return (color & 0x00ffffff) | (alpha << 24);
  }

  private static Path horizontal(float y) {
    Path shape = new Path();
    shape.moveTo(4.5f, y);
    shape.lineTo(6.1f, y - 1.4f);
    shape.lineTo(15.9f, y - 1.4f);
    shape.lineTo(17.5f, y);
    shape.lineTo(15.9f, y + 1.4f);
    shape.lineTo(6.1f, y + 1.4f);
    shape.close();
    return shape;
  }

  private static Path vertical(float x, float y) {
    Path shape = new Path();
    shape.moveTo(x, y);
    shape.lineTo(x + 1.4f, y + 1.8f);
    shape.lineTo(x + 1.4f, y + 15.8f);
    shape.lineTo(x, y + 17.5f);
    shape.lineTo(x - 1.4f, y + 15.8f);
    shape.lineTo(x - 1.4f, y + 1.8f);
    shape.close();
    return shape;
  }

  @Override protected void onDraw(Canvas canvas) {
    CharSequence value = getText();
    if (value == null || value.length() == 0) {
      cancelPulse();
      return;
    }
    if (!TextUtils.equals(parsedText, value)) {
      parsedText = value.toString();
      layout = ClockGlyphLayout.read(parsedText);
      if (digitNode != null) digitNode.discardDisplayList();
    }
    if (layout == null) {
      cancelPulse();
      // Preserve the TextView rendering if a locale supplies an unsupported delimiter.
      super.onDraw(canvas);
      return;
    }

    float width = getWidth() - getPaddingLeft() - getPaddingRight();
    float height = getHeight() - getPaddingTop() - getPaddingBottom();
    float scale = Math.min(width / layout.width, height * .9f / HEIGHT);
    if (scale <= 0f) {
      cancelPulse();
      return;
    }
    float left = getWidth() - getPaddingRight() - layout.width * scale;
    float top = getPaddingTop() + (height - HEIGHT * scale) / 2f;
    int active = getCurrentTextColor();

    if (canvas.isHardwareAccelerated()) drawDigitNode(canvas, left, top, scale, active);
    else drawDigits(canvas, left, top, scale, active);

    int colon = colonColor(active);
    int save = canvas.save();
    canvas.translate(left, top);
    canvas.scale(scale, scale);
    ink.setColor(colon);
    float x = 0f;
    for (int glyph : layout.glyphs) {
      if (glyph == ClockGlyphLayout.COLON_GLYPH) {
        canvas.drawRoundRect(x + 2.5f, 12.2f, x + 5.5f, 15.2f, .55f, .55f, ink);
        canvas.drawRoundRect(x + 2.5f, 24.8f, x + 5.5f, 27.8f, .55f, .55f, ink);
        x += ClockGlyphLayout.COLON_WIDTH + ClockGlyphLayout.GAP;
      } else x += ClockGlyphLayout.DIGIT_WIDTH + ClockGlyphLayout.GAP;
    }
    canvas.restoreToCount(save);
  }

  private void drawDigitNode(Canvas canvas, float left, float top, float scale, int active) {
    if (digitNode == null) digitNode = new RenderNode("Hikoboshi clock digits");
    int width = getWidth(), height = getHeight();
    if (!digitNode.hasDisplayList() || width != nodeWidth || height != nodeHeight || active != nodeColor
        || left != nodeLeft || top != nodeTop || scale != nodeScale) {
      digitNode.setPosition(0, 0, width, height);
      Canvas recording = digitNode.beginRecording();
      try {
        drawDigits(recording, left, top, scale, active);
      } finally {
        digitNode.endRecording();
      }
      nodeWidth = width;
      nodeHeight = height;
      nodeColor = active;
      nodeLeft = left;
      nodeTop = top;
      nodeScale = scale;
    }
    canvas.drawRenderNode(digitNode);
  }

  private void drawDigits(Canvas canvas, float left, float top, float scale, int active) {
    int ghost = (active & 0x00ffffff) | ((Color.alpha(active) * 12 / 100) << 24);
    int save = canvas.save();
    canvas.translate(left, top);
    canvas.scale(scale, scale);
    float x = 0f;
    for (int glyph : layout.glyphs) {
      if (glyph == ClockGlyphLayout.COLON_GLYPH) {
        x += ClockGlyphLayout.COLON_WIDTH + ClockGlyphLayout.GAP;
        continue;
      }
      if (glyph >= 0) {
        int mask = DIGIT_MASK[glyph];
        int character = canvas.save();
        canvas.translate(x, 0f);
        for (int segment = 0; segment < segments.length; segment++) {
          ink.setColor((mask & (1 << segment)) != 0 ? active : ghost);
          canvas.drawPath(segments[segment], ink);
        }
        canvas.restoreToCount(character);
      }
      x += ClockGlyphLayout.DIGIT_WIDTH + ClockGlyphLayout.GAP;
    }
    canvas.restoreToCount(save);
  }
}
