package dev.kotoba.launcher;

import java.util.HashSet;
import java.util.Set;

public final class MediaDockStatusTest {
  public static void main(String[] args) {
    eq(MediaDockStatus.PERMISSION_OFF,
        MediaDockStatus.resolve(false, true, true, true, MediaDockStatus.PLAYING));
    eq(MediaDockStatus.CHECKING, MediaDockStatus.resolve(null, false, false, false, null));
    eq(MediaDockStatus.CHECKING, MediaDockStatus.resolve(true, false, false, false, null));
    eq(MediaDockStatus.UNAVAILABLE, MediaDockStatus.resolve(true, false, true, false, null));
    eq(MediaDockStatus.NO_SESSION, MediaDockStatus.resolve(true, true, false, false, null));
    eq(MediaDockStatus.UNKNOWN, MediaDockStatus.resolve(true, true, false, true, null));
    for (MediaDockStatus observed : new MediaDockStatus[] {
        MediaDockStatus.PLAYING, MediaDockStatus.PAUSED, MediaDockStatus.BUFFERING,
        MediaDockStatus.CONNECTING, MediaDockStatus.STOPPED, MediaDockStatus.SEEKING,
        MediaDockStatus.UNKNOWN, MediaDockStatus.ERROR}) {
      eq(observed, MediaDockStatus.resolve(true, true, false, true, observed));
    }
    eq(MediaDockStatus.Hint.SETTINGS, MediaDockStatus.PERMISSION_OFF.hint(false));
    eq(MediaDockStatus.Hint.START_OTHER_APP, MediaDockStatus.NO_SESSION.hint(false));
    eq(MediaDockStatus.Hint.LAST_PLAYER, MediaDockStatus.NO_SESSION.hint(true));
    eq(MediaDockStatus.Hint.NO_TITLE, MediaDockStatus.PLAYING.hint(true));
    Set<String> labels = new HashSet<>();
    for (MediaDockStatus status : MediaDockStatus.values()) {
      if (!labels.add(status.japanese) || status.reading.isEmpty() || status.english.isEmpty())
        throw new AssertionError("Status without distinct Japanese/reading/English: " + status);
    }
    int fullRefreshes = 0;
    for (int i = 0; i < 120; i++) {
      if (MediaDockStatus.redrawControls(true, 3, 7L, true, 3, 7L)) fullRefreshes++;
    }
    if (fullRefreshes != 0
        || !MediaDockStatus.redrawControls(true, 3, 7L, true, 2, 7L)
        || !MediaDockStatus.redrawControls(true, 3, 7L, true, 3, 3L)
        || !MediaDockStatus.redrawControls(true, 3, 7L, false, 0, 0L)
        || !MediaDockStatus.redrawControls(false, 0, 0L, true, 3, 7L)
        || MediaDockStatus.redrawControls(false, 0, 0L, false, 5, 7L)) {
      throw new AssertionError("Only position-only reports may bypass full dock refresh");
    }
    System.out.println("Media dock status passed; 120 position-only events need no full refresh.");
  }

  private static void eq(Object want, Object got) {
    if (!want.equals(got)) throw new AssertionError("Expected " + want + ", got " + got);
  }
}
