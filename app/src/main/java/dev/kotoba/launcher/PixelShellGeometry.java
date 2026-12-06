package dev.kotoba.launcher;

/** Cached outline raster geometry; uses the drawable's physical-pixel coordinates. */
final class PixelShellGeometry {
  interface Point { void at(float x, float y); }

  private PixelShellGeometry() {}

  /** Receives a single closed smooth contour as Path.approximate() triples. */
  static void trace(float[] points, float left, float top, float right, float bottom,
      Point move, Point line) {
    float x = snap(points[1], left, right), y = snap(points[2], top, bottom);
    move.at(x, y);
    for (int i = 4; i + 1 < points.length; i += 3) {
      float nextX = snap(points[i], left, right), nextY = snap(points[i + 1], top, bottom);
      float dx = nextX - x, dy = nextY - y;
      if (dx != 0 && dy != 0) {
        // Subdivide only diagonals; long flat sides still use one segment.
        boolean alongX = Math.abs(dx) >= Math.abs(dy);
        int steps = (int) Math.ceil(Math.max(Math.abs(dx), Math.abs(dy)));
        float priorX = x, priorY = y;
        for (int j = 1; j <= steps; j++) {
          float atX = snap(x + dx * j / steps, left, right);
          float atY = snap(y + dy * j / steps, top, bottom);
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

  private static float snap(float value, float low, float high) {
    // Keep the original flat edges, including fractional bevel insets.
    if (value <= low) return low;
    if (value >= high) return high;
    return Math.min(high, low + Math.round(value - low));
  }
}
