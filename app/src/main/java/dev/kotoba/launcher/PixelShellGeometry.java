package dev.kotoba.launcher;

import java.util.LinkedHashMap;

/** Cached outline raster geometry; uses the drawable's physical-pixel coordinates. */
final class PixelShellGeometry {
  interface Point { void at(float x, float y); }

  private PixelShellGeometry() {}

  static final class ContourKey {
    private final int shape, left, top, right, bottom, radius, grid;

    ContourKey(int shape, float left, float top, float right, float bottom, float radius) {
      this(shape, left, top, right, bottom, radius, 1);
    }

    ContourKey(int shape, float left, float top, float right, float bottom, float radius, int grid) {
      this.shape = shape;
      this.grid = grid;
      this.left = Float.floatToIntBits(left);
      this.top = Float.floatToIntBits(top);
      this.right = Float.floatToIntBits(right);
      this.bottom = Float.floatToIntBits(bottom);
      this.radius = Float.floatToIntBits(radius);
    }

    @Override public boolean equals(Object other) {
      if (!(other instanceof ContourKey)) return false;
      ContourKey k = (ContourKey) other;
      return shape == k.shape && grid == k.grid && left == k.left && top == k.top && right == k.right
          && bottom == k.bottom && radius == k.radius;
    }

    @Override public int hashCode() {
      int hash = shape * 31 + left;
      hash = hash * 31 + top;
      hash = hash * 31 + right;
      hash = hash * 31 + bottom;
      return (hash * 31 + radius) * 31 + grid;
    }
  }

  /** Small access-ordered cache: clients publish immutable contour data only. */
  static final class Contours<T> extends LinkedHashMap<ContourKey, T> {
    private final int limit;

    Contours(int limit) {
      super(16, .75f, true);
      this.limit = limit;
    }

    @Override protected boolean removeEldestEntry(java.util.Map.Entry<ContourKey, T> eldest) {
      return size() > limit;
    }
  }

  /** A fine physical-pixel tread, not a rescaled block edge on dense displays. */
  static int designGrid(float density) {
    return Float.isFinite(density) && density > 0f ? Math.max(1, Math.min(2, Math.round(density))) : 1;
  }

  static float bowDepth(float width, float height, float radius) {
    return Math.min(radius * .34f, Math.min(width * .045f, height * .085f));
  }

  static int bowedGrid(float width, float height, float radius, int nominalGrid) {
    // A 3dp stair could consume the entire flare of a slim button. Limit the
    // cross-axis quantization to half the modeled bow where pixel size permits.
    return Math.min(contourGrid(radius, Math.min(width, height), false, nominalGrid),
        Math.max(1, (int) (bowDepth(width, height, radius) * .5f)));
  }

  static int contourGrid(float cornerPx, float shortestSide, boolean capsule, int nominalGrid) {
    // A capsule has a half-height radius even though it has no explicit corner parameter.
    float radius = capsule ? shortestSide * .5f : Math.min(cornerPx, shortestSide * .38f);
    return controlGrid(radius, nominalGrid);
  }

  static int controlGrid(float cornerPx, int nominalGrid) {
    // Keep a readable stair even on miniature controls, rather than collapsing
    // a short corner into a single block or changing the external dimensions.
    return Math.max(1, Math.min(nominalGrid, (int) (cornerPx * .5f)));
  }

  /** Receives a single closed smooth contour as Path.approximate() triples. */
  static void trace(float[] points, float left, float top, float right, float bottom,
      Point move, Point line) {
    trace(points, left, top, right, bottom, 1, move, line);
  }

  static void trace(float[] points, float left, float top, float right, float bottom,
      int grid, Point move, Point line) {
    float x = snap(points[1], left, right, grid), y = snap(points[2], top, bottom, grid);
    move.at(x, y);
    for (int i = 4; i + 1 < points.length; i += 3) {
      float nextX = snap(points[i], left, right, grid), nextY = snap(points[i + 1], top, bottom, grid);
      float dx = nextX - x, dy = nextY - y;
      if (dx != 0 && dy != 0) {
        // Subdivide only diagonals; long flat sides still use one segment.
        boolean alongX = Math.abs(dx) >= Math.abs(dy);
        int steps = (int) Math.ceil(Math.max(Math.abs(dx), Math.abs(dy)) / grid);
        float priorX = x, priorY = y;
        for (int j = 1; j <= steps; j++) {
          float atX = snap(x + dx * j / steps, left, right, grid);
          float atY = snap(y + dy * j / steps, top, bottom, grid);
          if (atX != priorX && atY != priorY) {
            // Mirror the corner order on opposite sides of the silhouette.
            if (alongX == (dx * dy > 0)) line.at(atX, priorY);
            else line.at(priorX, atY);
          }
          if (atX != priorX || atY != priorY) line.at(atX, atY);
          priorX = atX;
          priorY = atY;
        }
      } else if (dx != 0 || dy != 0) line.at(nextX, nextY);
      x = nextX;
      y = nextY;
    }
  }

  private static float snap(float value, float low, float high, int grid) {
    // Keep the original flat edges, including fractional bevel insets.
    if (value <= low) return low;
    if (value >= high) return high;
    if (grid == 1) return Math.min(high, low + Math.round(value - low));
    // Anchor stairs to the nearer edge. Opposite corners then retain the same
    // block widths even when the measured button width isn't a grid multiple.
    float midpoint = low + (high - low) * .5f;
    if (value > midpoint)
      return Math.max(midpoint, high - Math.round((high - value) / grid) * grid);
    return Math.min(midpoint, low + Math.round((value - low) / grid) * grid);
  }
}
