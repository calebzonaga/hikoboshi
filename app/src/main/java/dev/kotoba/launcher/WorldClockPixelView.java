package dev.kotoba.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RenderNode;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import java.util.List;
import java.util.function.Consumer;

/** Pixel silhouette and city-pin previews; the adjacent real city list is the keyboard/a11y route. */
final class WorldClockPixelView extends View {
  private final Paint ink = new Paint();
  private RenderNode staticMap;
  private final int ocean, land, grid, normalPin, selectedPin;
  private final int[] landRuns = WorldClockMap.landRuns();
  private final float[] pinX = new float[WorldClockMap.PINS.length];
  private final float[] pinY = new float[WorldClockMap.PINS.length];
  private final Consumer<List<HomeWeather.City>> preview;
  private final float hitRadius, crowdRadius;
  private final int slop;
  private HomeWeather.City selected;
  private List<HomeWeather.City> clicked;
  private float left, top, scale, downX, downY;
  private boolean tracking;

  WorldClockPixelView(Context context, int ocean, int land, int grid, int normalPin,
      int selectedPin, Consumer<List<HomeWeather.City>> preview) {
    super(context);
    this.ocean = ocean;
    this.land = land;
    this.grid = grid;
    this.normalPin = normalPin;
    this.selectedPin = selectedPin;
    this.preview = preview;
    hitRadius = 17f * getResources().getDisplayMetrics().density;
    crowdRadius = 7f * getResources().getDisplayMetrics().density;
    slop = ViewConfiguration.get(context).getScaledTouchSlop();
    // Closely packed pins are optional shortcuts. Every target has a real labeled list button.
    setClickable(true);
    setFocusable(false);
    setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    setSoundEffectsEnabled(false);
  }

  void select(HomeWeather.City city) {
    if (city == selected) return;
    selected = city;
    invalidate();
  }

  @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
    if (staticMap != null) staticMap.discardDisplayList();
    float margin = 3f * getResources().getDisplayMetrics().density;
    scale = Math.max(0f, Math.min((w - 2f * margin) / WorldClockMap.WIDTH,
        (h - 2f * margin) / WorldClockMap.HEIGHT));
    left = (w - scale * WorldClockMap.WIDTH) / 2f;
    top = (h - scale * WorldClockMap.HEIGHT) / 2f;
    for (int i = 0; i < WorldClockMap.PINS.length; i++) {
      pinX[i] = (float) WorldClockMap.pinX(WorldClockMap.PINS[i]);
      pinY[i] = (float) WorldClockMap.pinY(WorldClockMap.PINS[i]);
    }
  }

  @Override protected void onDetachedFromWindow() {
    if (staticMap != null) {
      staticMap.discardDisplayList();
      staticMap = null;
    }
    super.onDetachedFromWindow();
  }

  @Override protected void onDraw(Canvas canvas) {
    super.onDraw(canvas);
    if (scale <= 0f) return;
    if (canvas.isHardwareAccelerated()) {
      if (staticMap == null) staticMap = new RenderNode("World clock map");
      if (!staticMap.hasDisplayList()) {
        staticMap.setPosition(0, 0, getWidth(), getHeight());
        Canvas map = staticMap.beginRecording();
        try {
          drawStaticMap(map);
        } finally {
          staticMap.endRecording();
        }
      }
      canvas.drawRenderNode(staticMap);
    } else drawStaticMap(canvas);
    if (selected != null) {
      int i = selected.ordinal();
      ink.setColor(ocean);
      dot(canvas, i, 3.9f);
      ink.setColor(selectedPin);
      dot(canvas, i, 2.9f);
      ink.setColor(ocean);
      dot(canvas, i, 1.1f);
    }
  }

  private void drawStaticMap(Canvas canvas) {
    ink.setColor(ocean);
    rectangle(canvas, 0, 0, WorldClockMap.WIDTH, WorldClockMap.HEIGHT);
    ink.setColor(grid);
    for (int x = 15; x < WorldClockMap.WIDTH; x += 15)
      canvas.drawRect(Math.round(left + x * scale), top, Math.round(left + x * scale) + 1,
          top + WorldClockMap.HEIGHT * scale, ink);
    for (int y = 7; y < WorldClockMap.HEIGHT; y += 7)
      canvas.drawRect(left, Math.round(top + y * scale), left + WorldClockMap.WIDTH * scale,
          Math.round(top + y * scale) + 1, ink);
    ink.setColor(land);
    for (int i = 0; i < landRuns.length; i += 3)
      rectangle(canvas, landRuns[i], landRuns[i + 2], landRuns[i + 1], landRuns[i + 2] + 1);
    for (int i = 0; i < WorldClockMap.PINS.length; i++) {
      HomeWeather.City pin = WorldClockMap.PINS[i];
      ink.setColor(pin == HomeWeather.City.TOKYO ? selectedPin : normalPin);
      dot(canvas, i, 1.12f);
    }
  }

  private void dot(Canvas canvas, int i, float cells) {
    float x = pinX[i], y = pinY[i], half = cells / 2f;
    rectangle(canvas, x - half, y - half, x + half, y + half);
  }

  private void rectangle(Canvas canvas, float x1, float y1, float x2, float y2) {
    canvas.drawRect(Math.round(left + x1 * scale), Math.round(top + y1 * scale),
        Math.round(left + x2 * scale), Math.round(top + y2 * scale), ink);
  }

  @Override public boolean onTouchEvent(MotionEvent event) {
    switch (event.getActionMasked()) {
      case MotionEvent.ACTION_DOWN:
        if (!isEnabled() || scale <= 0f) return false;
        downX = event.getX();
        downY = event.getY();
        tracking = true;
        return true;
      case MotionEvent.ACTION_MOVE:
        if (outsideSlop(event)) tracking = false;
        return true;
      case MotionEvent.ACTION_POINTER_DOWN:
      case MotionEvent.ACTION_CANCEL:
        tracking = false;
        return true;
      case MotionEvent.ACTION_UP:
        if (tracking && !outsideSlop(event)) {
          List<HomeWeather.City> pins = WorldClockMap.nearbyPins((event.getX() - left) / scale,
              (event.getY() - top) / scale, hitRadius / scale, crowdRadius / scale);
          if (!pins.isEmpty()) {
            clicked = pins;
            performClick();
          }
        }
        tracking = false;
        return true;
      default:
        return true;
    }
  }

  private boolean outsideSlop(MotionEvent e) {
    return Math.abs(e.getX() - downX) > slop || Math.abs(e.getY() - downY) > slop;
  }

  @Override public boolean performClick() {
    boolean handled = super.performClick();
    List<HomeWeather.City> pins = clicked;
    clicked = null;
    if (pins == null || pins.isEmpty()) return handled;
    preview.accept(pins);
    return true;
  }
}
