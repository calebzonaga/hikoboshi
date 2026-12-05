package dev.kotoba.launcher;

final class DrawerFacePoolTest {
  public static void main(String[] args) {
    int[] built = {0};
    DrawerFacePool<Object> pool = new DrawerFacePool<>(color -> {
      built[0]++;
      return new Object();
    });
    for (int i = 0; i < 294; i++)
      pool.get(AppIconPalette.accent("dev.example.synthetic" + i));
    for (String pkg : new String[] {"com.spotify.music", "com.google.android.youtube",
        "com.ichi2.anki", "com.renshuu.renshuu_org", "com.android.chrome", "com.android.settings"})
      pool.get(AppIconPalette.accent(pkg));
    if (built[0] != 15) throw new AssertionError("Expected 15 prepared faces, got " + built[0]);
    int color = AppIconPalette.accent("com.spotify.music");
    Object face = pool.get(color);
    if (face != pool.get(color) || built[0] != 15) throw new AssertionError("Same pigment did not reuse");
    DrawerFacePool<Object> nextTheme = new DrawerFacePool<>(ignored -> new Object());
    if (face == nextTheme.get(color)) throw new AssertionError("New render should not share a stale theme");
    System.out.println("DrawerFacePoolTest: 300 rows reuse 15 prepared faces");
  }
}
