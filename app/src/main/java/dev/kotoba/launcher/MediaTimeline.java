package dev.kotoba.launcher;

/** Converts a session's elapsed time to the compact dock's native seek range. */
final class MediaTimeline {
  static final int SCALE = 1000;

  private MediaTimeline() {}

  /** A repeated session report need not restart the progress refresh. */
  static boolean positionChanged(long previousPosition, long previousUpdate, float previousSpeed,
      long position, long update, float speed, boolean projectsPosition) {
    if (previousPosition != position) return true;
    // Paused, buffering or unknown positions never project against the clock.
    if (!projectsPosition || position < 0) return false;
    // Unknown clock origins and zero/nonfinite rates always render the reported position.
    boolean projectedBefore = previousUpdate > 0 && Float.isFinite(previousSpeed) && previousSpeed != 0f;
    boolean projectedNow = update > 0 && Float.isFinite(speed) && speed != 0f;
    return projectedBefore != projectedNow
        || (projectedNow && (previousUpdate != update || previousSpeed != speed));
  }

  static int progress(long length, long elapsed, long updatedAt, float speed, long now) {
    // -1 is PlaybackState's POSITION_UNKNOWN, not a track that starts at the clock origin.
    if (length <= 0 || elapsed < 0) return 0;
    double projected = elapsed;
    if (updatedAt > 0 && now > updatedAt && Float.isFinite(speed))
      projected += (now - updatedAt) * (double) speed;
    if (projected <= 0) return 0;
    if (projected >= length) return SCALE;
    return (int) (projected * SCALE / length);
  }

  /** A stationary or pinned displayed projection cannot benefit from another timer tick. */
  static boolean progressCanAdvance(long length, long position, long updatedAt, float speed, int progress) {
    if (length <= 0 || position < 0 || updatedAt <= 0 || !Float.isFinite(speed)) return false;
    if (speed > 0f) return progress < SCALE;
    if (speed < 0f) return progress > 0;
    return false;
  }

  static long target(long length, int progress) {
    if (length <= 0 || progress <= 0) return 0;
    if (progress >= SCALE) return length;
    // Exact integer conversion without overflowing duration * progress.
    return (length / SCALE) * progress + (length % SCALE) * progress / SCALE;
  }

  /** Resolves a wheel hold in milliseconds; unknown or live-stream timelines cannot be seeked here. */
  static long relativeTarget(long length, long elapsed, long updatedAt, float speed, long now,
      long delta) {
    if (length <= 0 || elapsed < 0) return -1;
    long current = Math.min(elapsed, length);
    if (updatedAt > 0 && now > updatedAt && Float.isFinite(speed) && speed != 0f) {
      double projected = elapsed + (now - updatedAt) * (double) speed;
      current = projected <= 0 ? 0 : projected >= length ? length : (long) projected;
    }
    if (delta >= 0) return delta >= length - current ? length : current + delta;
    return delta <= -current ? 0 : current + delta;
  }

  static String firstLabel(String primary, String displayFallback) {
    String preferred = primary == null ? "" : primary.trim();
    return preferred.isEmpty() && displayFallback != null ? displayFallback.trim() : preferred;
  }
}
