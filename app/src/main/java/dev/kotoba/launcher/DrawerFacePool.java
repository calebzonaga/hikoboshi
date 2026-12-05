package dev.kotoba.launcher;

import java.util.HashMap;
import java.util.Map;
import java.util.function.IntFunction;

/** One render's prepared icon faces, keyed by the small app palette rather than by app. */
final class DrawerFacePool<T> {
  private final Map<Integer, T> faces = new HashMap<>();
  private final IntFunction<T> factory;

  DrawerFacePool(IntFunction<T> factory) { this.factory = factory; }

  T get(int color) {
    T face = faces.get(color);
    if (face == null) {
      face = factory.apply(color);
      faces.put(color, face);
    }
    return face;
  }
}
