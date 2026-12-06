package dev.kotoba.launcher;

import java.util.ArrayList;
import java.util.List;

public final class PixelShellGeometryTest {
  public static void main(String[] args) {
    List<float[]> path = stepped(0, 0, 100, 28, 8, 0, 92, 0, 100, 8, 100, 20, 92, 28,
        8, 28, 0, 20, 0, 8, 8, 0);
    check(path.size() > 50 && path.size() < 90, "steps confined to corners, not 84px flat sides");
    check(path.get(0)[0] == 8 && path.get(1)[0] == 92 && path.get(1)[1] == 0, "flat top unchanged");
    check(path.stream().anyMatch(p -> p[0] == 100) && path.stream().anyMatch(p -> p[1] == 28),
        "outer bounds retained");
    for (int i = 2; i < 17; i++) {
      float[] p = path.get(i), previous = path.get(i - 1);
      check(Math.abs(p[0] - previous[0]) + Math.abs(p[1] - previous[1]) == 1,
          "one-physical-pixel chamfer step");
    }
    List<float[]> inner = stepped(.3f, .3f, 26.65f, 12.65f, 3.3f, .3f, 23.65f, .3f,
        26.65f, 3.65f, 26.65f, 9.65f, 23.65f, 12.65f, 3.3f, 12.65f, .3f, 9.65f,
        .3f, 3.65f, 3.3f, .3f);
    check(inner.stream().anyMatch(p -> p[0] == 26.65f) && inner.stream().anyMatch(p -> p[1] == 12.65f),
        "inner fractional bounds retained");
    List<float[]> flat = stepped(0, 0, 780, 360, 0, 0, 780, 0, 780, 360, 0, 360, 0, 0);
    check(flat.size() == 5, "large rectangles add no points");
    repeatedGeometry();
    System.out.println("Pixel shell geometry: stepped corners, flat edges, and fractional bounds passed.");
  }

  private static void repeatedGeometry() {
    PixelShellGeometry.Contours<Object> cache = new PixelShellGeometry.Contours<>(4);
    int builds = 0;
    for (int frame = 0; frame < 100; frame++) {
      for (int shape = 0; shape < 4; shape++) {
        PixelShellGeometry.ContourKey key = new PixelShellGeometry.ContourKey(shape, 0, 0, 100, 48, 10);
        if (cache.get(key) == null) {
          cache.put(key, new Object());
          builds++;
        }
      }
    }
    check(builds == 4, "400 equal-size requests require only four traces");
    PixelShellGeometry.ContourKey recent = new PixelShellGeometry.ContourKey(0, 0, 0, 100, 48, 10);
    Object path = cache.get(recent);
    PixelShellGeometry.ContourKey shifted = new PixelShellGeometry.ContourKey(0, .25f, 0, 100.25f, 48, 10);
    check(cache.get(shifted) == null, "fractional positions must not alias");
    cache.put(shifted, new Object());
    check(cache.size() == 4 && cache.get(recent) == path, "least recently used contour is evicted");
    check(cache.get(new PixelShellGeometry.ContourKey(1, 0, 0, 100, 48, 10)) == null,
        "older existing shape was evicted");
    check(cache.get(new PixelShellGeometry.ContourKey(0, 0, 0, 100, 48, 9.99f)) == null,
        "bevel/radius strokes do not alias");
  }

  private static List<float[]> stepped(float l, float t, float r, float b, float... points) {
    float[] approx = new float[points.length / 2 * 3];
    for (int i = 0; i < points.length / 2; i++) {
      approx[3 * i + 1] = points[2 * i];
      approx[3 * i + 2] = points[2 * i + 1];
    }
    List<float[]> path = new ArrayList<>();
    PixelShellGeometry.Point sink = (x, y) -> {
      check(x >= l && x <= r && y >= t && y <= b, "bounded polygon");
      if (!path.isEmpty()) {
        float[] previous = path.get(path.size() - 1);
        check(x == previous[0] || y == previous[1], "no visible diagonals");
      }
      path.add(new float[] {x, y});
    };
    PixelShellGeometry.trace(approx, l, t, r, b, sink, sink);
    return path;
  }

  private static void check(boolean value, String label) {
    if (!value) throw new AssertionError(label);
  }
}
