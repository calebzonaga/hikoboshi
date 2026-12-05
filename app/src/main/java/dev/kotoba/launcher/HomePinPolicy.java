package dev.kotoba.launcher;

/** Rules for implicit Home favorites and the pin control in the app editor. */
final class HomePinPolicy {
  private HomePinPolicy() {}

  static boolean isDefaultPackage(String pkg) {
    return "com.ichi2.anki".equals(pkg)
        || "com.renshuu.renshuu_org".equals(pkg)
        || "com.spotify.music".equals(pkg)
        || "com.android.chrome".equals(pkg);
  }

  static boolean shouldWriteEdit(boolean initial, boolean requested, boolean current) {
    // An untouched or restored checkbox doesn't override changes that arrived during editing.
    return initial != requested && current != requested;
  }
}
