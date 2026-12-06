package dev.kotoba.launcher;

/** Cheap gates for duplicate configuration and notch layout work. */
final class ConfigurationRenderPolicy {
  private ConfigurationRenderPolicy() {}

  static boolean rebuild(boolean hasLayout, boolean changedMultiWindow, int changed, int keyboardOnly) {
    return !hasLayout || changedMultiWindow || (changed & ~keyboardOnly) != 0;
  }

  static boolean notchChanged(int oldWidth, int oldHeight, int oldGravity, int oldLeft, int oldRight,
      int width, int height, int gravity, int left, int right) {
    return width != oldWidth || height != oldHeight || gravity != oldGravity
        || left != oldLeft || right != oldRight;
  }
}
