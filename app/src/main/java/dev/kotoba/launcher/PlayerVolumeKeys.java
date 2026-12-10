package dev.kotoba.launcher;

/** Own one hardware press at a time per direction; never steal a press mid-repeat. */
final class PlayerVolumeKeys {
  static final class Press {
    private int deviceId;
    private long downTime;
    private Object owner;

    void start(int device, long time, Object player) {
      deviceId = device;
      downTime = time;
      owner = player;
    }

    Object owner(int device, long time) {
      return deviceId == device && downTime == time ? owner : null;
    }

    boolean finish(int device, long time) {
      if (owner(device, time) == null) return false;
      owner = null;
      return true;
    }
  }

  private final Press up = new Press(), down = new Press();

  Press direction(boolean raise) { return raise ? up : down; }

  static int percent(int minimum, int maximum, int actual, boolean muted) {
    if (muted || maximum <= minimum) return 0;
    long span = (long) maximum - minimum;
    long level = Math.max(0L, Math.min(span, (long) actual - minimum));
    return (int) ((100L * level + span / 2) / span);
  }

  static int segments(int percent) { return Math.min(10, Math.max(0, (percent + 9) / 10)); }
}
