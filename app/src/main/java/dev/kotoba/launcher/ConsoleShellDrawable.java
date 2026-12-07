package dev.kotoba.launcher;

import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;

/** Original console-style silhouettes, built from the current theme's colors. */
final class ConsoleShellDrawable extends Drawable {
  private enum Shape { BOWED, CHAMFERED, CAPSULE, ROUNDED }

  // Geometry repeats across buttons, app tiles and recreated pages, even when tint changes.
  // The cap evicts transient sizes after rotation; no bitmap or per-view color lives here.
  private static final PixelShellGeometry.Contours<CachedContour> PIXEL_CONTOURS =
      new PixelShellGeometry.Contours<>(96);

  private static final class CachedContour {
    final Path outline, pixels;
    CachedContour(Path outline, Path pixels) { this.outline = outline; this.pixels = pixels; }
  }

  private final Shape shape;
  private final float cornerPx, bevelPx;
  private final int topColor, bottomColor, edgeColor;
  private final boolean recessed;
  private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint face = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint lip = new Paint(Paint.ANTI_ALIAS_FLAG);
  private Paint neonHalo;
  private int haloColor;
  private Paint neonRim, pixelNeonCore;
  private Path neonContour;
  private RectF neonBounds;
  private float neonStrength, neonWidth;
  private int neonColor;
  private final RectF shell = new RectF(), center = new RectF();
  private final Path outer = new Path(), inner = new Path();
  private boolean ready, hasBevel, pixelEdges;
  private Path smoothOuter, transparentRim;
  private int designPixelGrid = 1;
  private int alpha = 255;

  static ConsoleShellDrawable bowed(float radiusPx, float bevelPx, int top, int bottom, int edge) {
    return new ConsoleShellDrawable(Shape.BOWED, radiusPx, bevelPx, top, bottom, edge);
  }

  /** The same contour as the raised channels, without the face highlight or glossy lip. */
  static ConsoleShellDrawable bowedRecess(float radiusPx, float rimPx, int top, int bottom, int edge) {
    return new ConsoleShellDrawable(Shape.BOWED, radiusPx, rimPx, top, bottom, edge, true);
  }

  static ConsoleShellDrawable bowedIcon(float radiusPx, float bevelPx, AppIconPalette.Face colors,
      int haloColor, boolean light) {
    ConsoleShellDrawable icon = bowed(radiusPx, bevelPx, colors.top, colors.base, colors.rim);
    if (Color.alpha(haloColor) > 0) {
      icon.haloColor = haloColor;
      icon.neonHalo = new Paint(Paint.ANTI_ALIAS_FLAG);
    }
    return icon.neonOutline(haloColor | 0xff000000, light ? .28f : .54f);
  }

  static ConsoleShellDrawable roundedMenu(float radiusPx, float bevelPx, int top, int bottom,
      int edge) {
    return new ConsoleShellDrawable(Shape.ROUNDED, radiusPx, bevelPx, top, bottom, edge);
  }

  static ConsoleShellDrawable roundedGradient(float radiusPx, float bevelPx,
      int top, int bottom, int edge) {
    return new ConsoleShellDrawable(Shape.ROUNDED, radiusPx, bevelPx, top, bottom, edge, true);
  }

  ConsoleShellDrawable pixelEdges(boolean enabled) {
    return setPixelMode(enabled, enabled ? Resources.getSystem().getDisplayMetrics().density : 1f);
  }

  ConsoleShellDrawable pixelControl(boolean enabled, float density) {
    return setPixelMode(enabled, density);
  }

  private ConsoleShellDrawable setPixelMode(boolean enabled, float density) {
    int grid = enabled ? PixelShellGeometry.designGrid(density) : 1;
    if (pixelEdges == enabled && designPixelGrid == grid) return this;
    pixelEdges = enabled;
    designPixelGrid = grid;
    // The color ramps stay smooth, but their shell must end on a visible step rather
    // than an antialiased round corner. Keep the contrasting neon stroke legible.
    rim.setAntiAlias(!enabled);
    face.setAntiAlias(!enabled);
    lip.setAntiAlias(!enabled);
    if (neonHalo != null) neonHalo.setAntiAlias(!enabled);
    if (enabled && neonRim != null) ensurePixelNeonCore();
    if (ready) onBoundsChange(getBounds());
    invalidateSelf();
    return this;
  }

  private void ensurePixelNeonCore() {
    if (pixelNeonCore != null) return;
    pixelNeonCore = new Paint(neonRim);
    pixelNeonCore.setAntiAlias(false);
    pixelNeonCore.setStrokeJoin(Paint.Join.MITER);
  }

  /** Layer translucent strokes like the playback wave, with no blur or animation layer. */
  ConsoleShellDrawable neonOutline(int color, float strength) {
    neonColor = color;
    neonStrength = strength;
    neonRim = new Paint(Paint.ANTI_ALIAS_FLAG);
    neonRim.setStyle(Paint.Style.STROKE);
    neonRim.setStrokeJoin(Paint.Join.ROUND);
    if (pixelEdges) ensurePixelNeonCore();
    neonContour = new Path();
    neonBounds = new RectF();
    if (ready) updateNeonContour();
    invalidateSelf();
    return this;
  }

  static ConsoleShellDrawable chamfered(float cutPx, float bevelPx, int top, int bottom, int edge) {
    return new ConsoleShellDrawable(Shape.CHAMFERED, cutPx, bevelPx, top, bottom, edge);
  }

  static ConsoleShellDrawable capsule(float bevelPx, int top, int bottom, int edge) {
    return new ConsoleShellDrawable(Shape.CAPSULE, 0f, bevelPx, top, bottom, edge);
  }

  private ConsoleShellDrawable(Shape shape, float cornerPx, float bevelPx,
      int top, int bottom, int edge) {
    this(shape, cornerPx, bevelPx, top, bottom, edge, false);
  }

  private ConsoleShellDrawable(Shape shape, float cornerPx, float bevelPx,
      int top, int bottom, int edge, boolean recessed) {
    this.shape = shape;
    this.cornerPx = Float.isFinite(cornerPx) ? Math.max(0f, cornerPx) : 0f;
    this.bevelPx = Float.isFinite(bevelPx) ? Math.max(0f, bevelPx) : 0f;
    topColor = top;
    bottomColor = bottom;
    edgeColor = edge;
    this.recessed = recessed;
    lip.setStyle(Paint.Style.STROKE);
    lip.setStrokeJoin(Paint.Join.ROUND);
  }

  @Override protected void onBoundsChange(Rect bounds) {
    super.onBoundsChange(bounds);
    outer.rewind();
    inner.rewind();
    ready = !bounds.isEmpty();
    if (!ready) return;
    shell.set(bounds);
    float shortest = Math.min(shell.width(), shell.height());
    float inset = Math.min(bevelPx, shortest * .17f);
    hasBevel = inset > 0f;
    center.set(shell);
    center.inset(inset, inset);
    createShape(outer, shell, cornerPx);
    createShape(inner, center, Math.max(0f, cornerPx - inset * .55f));
    // Different bevel insets can snap to different coarse columns. Intersect
    // once per size to prevent a face corner from painting outside its shell.
    if (pixelEdges && designPixelGrid > 1 && hasBevel) inner.op(outer, Path.Op.INTERSECT);
    if (recessed && hasBevel && topColor == Color.TRANSPARENT && bottomColor == Color.TRANSPARENT) {
      if (transparentRim == null) transparentRim = new Path();
      transparentRim.rewind();
      transparentRim.setFillType(Path.FillType.EVEN_ODD);
      transparentRim.addPath(outer);
      transparentRim.addPath(inner);
    }

    if (recessed) {
      rim.setColor(edgeColor);
      if (topColor == bottomColor) {
        face.setShader(null);
        face.setColor(topColor);
      } else {
        face.setShader(new LinearGradient(center.left, center.top, center.left, center.bottom,
            topColor, bottomColor, Shader.TileMode.CLAMP));
      }
      return;
    }

    if (neonRim != null) updateNeonContour();
    if (neonHalo != null) {
      int pigment = haloColor & 0x00ffffff;
      neonHalo.setShader(new RadialGradient(center.centerX(), center.centerY(),
          Math.max(1f, Math.min(center.width(), center.height()) * .49f),
          new int[] {haloColor, pigment | ((Color.alpha(haloColor) / 2) << 24), pigment},
          new float[] {0f, .47f, 1f}, Shader.TileMode.CLAMP));
    }
    boolean light = Color.luminance(topColor) > .35;
    float sheen = light ? .28f : .17f;
    if (hasBevel) {
      rim.setShader(vertical(shell,
          new int[] {mix(edgeColor, Color.WHITE, sheen + .14f), mix(edgeColor, topColor, .20f),
              edgeColor, mix(edgeColor, Color.BLACK, light ? .22f : .40f)},
          new float[] {0f, .24f, .63f, 1f}));
      lip.setStrokeWidth(Math.min(inset * .47f, 2.25f));
      lip.setShader(new LinearGradient(center.left, center.top, center.right, center.bottom,
          new int[] {withAlpha(Color.WHITE, light ? 132 : 92), withAlpha(Color.WHITE, 34),
              withAlpha(Color.WHITE, 0), withAlpha(Color.BLACK, light ? 51 : 81)},
          new float[] {0f, .22f, .62f, 1f}, Shader.TileMode.CLAMP));
    }
    if (AppearanceMode.isPureBlackSurface(topColor, bottomColor)) {
      // Keep the shaped rim but never add a gray highlight to a black fill.
      face.setShader(null);
      face.setColor(AppearanceMode.BLACK);
    } else {
      face.setShader(vertical(center,
          new int[] {mix(topColor, Color.WHITE, light ? .13f : .09f), topColor,
              mix(topColor, bottomColor, .43f), bottomColor},
          new float[] {0f, .24f, .56f, 1f}));
    }
  }

  private void updateNeonContour() {
    neonContour.rewind();
    float shortest = Math.min(shell.width(), shell.height());
    neonWidth = Math.min(Math.max(.75f, bevelPx), shortest * .09f);
    float inset = Math.min(neonWidth * 1.45f, shortest * .15f);
    neonBounds.set(shell);
    neonBounds.inset(inset, inset);
    createShape(neonContour, neonBounds, Math.max(0f, cornerPx - inset * .60f));
  }

  private static LinearGradient vertical(RectF r, int[] colors, float[] stops) {
    return new LinearGradient(r.left, r.top, r.left, r.bottom, colors, stops, Shader.TileMode.CLAMP);
  }

  private void createShape(Path path, RectF r, float corner) {
    if (!pixelEdges) {
      createSmoothShape(path, r, corner);
      return;
    }
    float effectiveCorner = shape == Shape.CAPSULE ? 0f
        : Math.min(corner, Math.min(r.width(), r.height()) * .38f);
    if (shape != Shape.CAPSULE && effectiveCorner < .5f) {
      path.addRect(r, Path.Direction.CW);
      if (path == outer) smoothOuter = outer;
      return;
    }
    int grid = shape == Shape.BOWED
        ? PixelShellGeometry.bowedGrid(r.width(), r.height(), effectiveCorner, designPixelGrid)
        : PixelShellGeometry.contourGrid(effectiveCorner, Math.min(r.width(), r.height()),
            shape == Shape.CAPSULE, designPixelGrid);
    PixelShellGeometry.ContourKey key = new PixelShellGeometry.ContourKey(
        shape.ordinal(), r.left, r.top, r.right, r.bottom, effectiveCorner, grid);
    CachedContour cached;
    synchronized (PIXEL_CONTOURS) {
      cached = PIXEL_CONTOURS.get(key);
    }
    if (cached == null) {
      Path smooth = new Path(), stepped = new Path();
      createSmoothShape(smooth, r, effectiveCorner);
      PixelShellGeometry.trace(smooth.approximate(.20f), r.left, r.top, r.right, r.bottom, grid,
          stepped::moveTo, stepped::lineTo);
      stepped.close();
      cached = new CachedContour(smooth, stepped);
      synchronized (PIXEL_CONTOURS) {
        PIXEL_CONTOURS.put(key, cached);
      }
    }
    // Path.set shares native geometry copy-on-write; only the drawable's own path
    // can be rewound. Keep the original smooth convex outline for Android 10.
    path.set(cached.pixels);
    if (path == outer) smoothOuter = cached.outline;
  }

  private void createSmoothShape(Path path, RectF r, float corner) {
    if (shape == Shape.CAPSULE) {
      float radius = Math.min(r.width(), r.height()) * .5f;
      path.addRoundRect(r, radius, radius, Path.Direction.CW);
      return;
    }
    float radius = Math.min(corner, Math.min(r.width(), r.height()) * .38f);
    if (radius < .5f) {
      path.addRect(r, Path.Direction.CW);
      return;
    }
    if (shape == Shape.CHAMFERED) cutCorners(path, r, radius);
    else if (shape == Shape.ROUNDED) path.addRoundRect(r, radius, radius, Path.Direction.CW);
    else bowSides(path, r, radius);
  }

  private static void bowSides(Path p, RectF r, float radius) {
    float l = r.left, t = r.top, x = r.right, b = r.bottom;
    float bow = PixelShellGeometry.bowDepth(r.width(), r.height(), radius);
    float span = b - t - 2f * radius;
    // The side starts slightly inset and reaches the maximum width at mid-height.
    // The end tangents of the corner and side share a slope, without a visible seam.
    float flare = bow / 3f;
    float squeeze = span * .26f;
    float tangent = Math.min(radius * .55f, squeeze * .75f);
    float hand = (bow + flare) / squeeze * tangent;
    p.moveTo(l + bow + radius, t);
    p.lineTo(x - bow - radius, t);
    p.cubicTo(x - bow - radius * .42f, t, x - bow - hand, t + radius - tangent,
        x - bow, t + radius);
    p.cubicTo(x + flare, t + radius + squeeze, x + flare, b - radius - squeeze,
        x - bow, b - radius);
    p.cubicTo(x - bow - hand, b - radius + tangent, x - bow - radius * .42f, b,
        x - bow - radius, b);
    p.lineTo(l + bow + radius, b);
    p.cubicTo(l + bow + radius * .42f, b, l + bow + hand, b - radius + tangent,
        l + bow, b - radius);
    p.cubicTo(l - flare, b - radius - squeeze, l - flare, t + radius + squeeze,
        l + bow, t + radius);
    p.cubicTo(l + bow + hand, t + radius - tangent, l + bow + radius * .42f, t,
        l + bow + radius, t);
    p.close();
  }

  private static void cutCorners(Path p, RectF r, float cut) {
    float l = r.left, t = r.top, x = r.right, b = r.bottom;
    float ease = cut * .18f;
    p.moveTo(l + cut + ease, t);
    p.lineTo(x - cut - ease, t);
    p.quadTo(x - cut, t, x - cut + ease, t + ease);
    p.lineTo(x - ease, t + cut - ease);
    p.quadTo(x, t + cut, x, t + cut + ease);
    p.lineTo(x, b - cut - ease);
    p.quadTo(x, b - cut, x - ease, b - cut + ease);
    p.lineTo(x - cut + ease, b - ease);
    p.quadTo(x - cut, b, x - cut - ease, b);
    p.lineTo(l + cut + ease, b);
    p.quadTo(l + cut, b, l + cut - ease, b - ease);
    p.lineTo(l + ease, b - cut + ease);
    p.quadTo(l, b - cut, l, b - cut - ease);
    p.lineTo(l, t + cut + ease);
    p.quadTo(l, t + cut, l + ease, t + cut - ease);
    p.lineTo(l + cut - ease, t + ease);
    p.quadTo(l + cut, t, l + cut + ease, t);
    p.close();
  }

  /** A content frame can clip its children to the same cached silhouette as its face. */
  boolean clipToFace(Canvas canvas) {
    return ready && canvas.clipPath(inner);
  }

  void drawFaceLip(Canvas canvas) {
    if (ready && hasBevel) canvas.drawPath(inner, lip);
  }

  @Override public void draw(Canvas canvas) {
    if (!ready || alpha == 0) return;
    int saved = alpha < 255
        ? canvas.saveLayerAlpha(shell.left, shell.top, shell.right, shell.bottom, alpha)
        : -1;
    if (hasBevel) canvas.drawPath(transparentRim == null ? outer : transparentRim, rim);
    canvas.drawPath(inner, face);
    if (neonHalo != null) canvas.drawPath(inner, neonHalo);
    if (hasBevel && !recessed) canvas.drawPath(inner, lip);
    if (neonRim != null) {
      neonRim.setColor(neonColor);
      // Keep both soft glow passes; only the finest visible edge is fully pixel-crisp.
      for (int pass = 0; pass < 3; pass++) {
        Paint stroke = pass == 2 && pixelEdges ? pixelNeonCore : neonRim;
        if (stroke != neonRim) stroke.setColor(neonColor);
        float width = neonWidth * (pass == 0 ? 2.6f : pass == 1 ? 1.6f : .60f);
        stroke.setStrokeWidth(stroke == pixelNeonCore ? Math.max(1f, width) : width);
        stroke.setAlpha(Math.round(Color.alpha(neonColor) * neonStrength
            * (pass == 0 ? .15f : pass == 1 ? .30f : 1f)));
        canvas.drawPath(neonContour, stroke);
      }
    }
    if (saved != -1) canvas.restoreToCount(saved);
  }

  /** Reuse the measured inset geometry, including the selected font mode's corner treatment. */
  boolean clipInsetFace(Canvas canvas) {
    return ready && canvas.clipPath(hasBevel ? inner : outer);
  }

  @Override public void getOutline(Outline outline) {
    if (!ready) {
      outline.setEmpty();
      return;
    }
    if (shape == Shape.CAPSULE) {
      outline.setRoundRect(getBounds(), Math.min(shell.width(), shell.height()) * .5f);
    } else if (Build.VERSION.SDK_INT >= 30) {
      outline.setPath(pixelEdges ? smoothOuter : outer);
    } else if (Build.VERSION.SDK_INT >= 29) {
      outline.setConvexPath(pixelEdges ? smoothOuter : outer);
    } else {
      // No non-convex outline support, if this class is ever used below the app's current minSdk.
      outline.setRoundRect(getBounds(), Math.min(cornerPx, shell.height() * .5f));
    }
    int colorAlpha = Math.min(Color.alpha(topColor), Color.alpha(bottomColor));
    if (hasBevel) colorAlpha = Math.min(colorAlpha, Color.alpha(edgeColor));
    outline.setAlpha((alpha / 255f) * (colorAlpha / 255f));
  }

  void clipToInnerFace(Canvas canvas) {
    if (ready) canvas.clipPath(inner);
  }

  @Override public void setAlpha(int value) {
    int next = Math.max(0, Math.min(255, value));
    if (alpha != next) {
      alpha = next;
      invalidateSelf();
    }
  }

  @Override public int getAlpha() { return alpha; }

  @Override public void setColorFilter(ColorFilter filter) {
    rim.setColorFilter(filter);
    face.setColorFilter(filter);
    lip.setColorFilter(filter);
    if (neonHalo != null) neonHalo.setColorFilter(filter);
    if (neonRim != null) neonRim.setColorFilter(filter);
    if (pixelNeonCore != null) pixelNeonCore.setColorFilter(filter);
    invalidateSelf();
  }

  @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }

  private static int mix(int a, int b, float amount) {
    float keep = 1f - amount;
    return Color.argb(Color.alpha(a),
        Math.round(Color.red(a) * keep + Color.red(b) * amount),
        Math.round(Color.green(a) * keep + Color.green(b) * amount),
        Math.round(Color.blue(a) * keep + Color.blue(b) * amount));
  }

  private static int withAlpha(int color, int alpha) {
    return (color & 0x00ffffff) | (alpha << 24);
  }
}
