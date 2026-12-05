package dev.kotoba.launcher;

import java.util.HashSet;
import java.util.List;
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
    selection();
    System.out.println("Media dock status passed; 120 position-only events need no full refresh.");
  }

  private static void selection() {
    if (MediaDockStatus.selectSession(null, Sample::read) != null
        || MediaDockStatus.selectSession(List.of(), Sample::read) != null) {
      throw new AssertionError("Missing session list must clear the selection");
    }

    Sample playing = new Sample(MediaDockStatus.PLAYING);
    Sample laterPlaying = new Sample(MediaDockStatus.PLAYING);
    eq(playing, MediaDockStatus.selectSession(List.of(playing, laterPlaying), Sample::read));
    eq(1, playing.reads);
    eq(0, laterPlaying.reads);

    Sample paused = new Sample(MediaDockStatus.PAUSED);
    Sample buffering = new Sample(MediaDockStatus.BUFFERING);
    Sample unknown = new Sample(MediaDockStatus.UNKNOWN);
    Sample error = new Sample(MediaDockStatus.ERROR);
    eq(laterPlaying, MediaDockStatus.selectSession(
        List.of(paused, unknown, buffering, laterPlaying, error), Sample::read));
    eq(1, paused.reads);
    eq(1, unknown.reads);
    eq(1, buffering.reads);
    eq(1, laterPlaying.reads);
    eq(0, error.reads);

    // Paused and buffering have equal priority: keep whichever Android listed first.
    Sample firstBuffering = new Sample(MediaDockStatus.BUFFERING);
    Sample nextPaused = new Sample(MediaDockStatus.PAUSED);
    eq(firstBuffering, MediaDockStatus.selectSession(
        List.of(error, firstBuffering, nextPaused), Sample::read));
    eq(1, error.reads);
    eq(1, firstBuffering.reads);
    eq(1, nextPaused.reads);

    Sample connecting = new Sample(MediaDockStatus.CONNECTING);
    Sample stopped = new Sample(MediaDockStatus.STOPPED);
    eq(connecting, MediaDockStatus.selectSession(List.of(connecting, stopped), Sample::read));
    eq(1, connecting.reads);
    eq(1, stopped.reads);
    System.out.println("Media session selection passed; first controller sampled once, not twice.");
  }

  private static final class Sample {
    private final MediaDockStatus state;
    private int reads;

    Sample(MediaDockStatus state) { this.state = state; }

    MediaDockStatus read() {
      if (++reads != 1) throw new AssertionError("Controller sampled more than once");
      return state;
    }
  }

  private static void eq(Object want, Object got) {
    if (!want.equals(got)) throw new AssertionError("Expected " + want + ", got " + got);
  }
}
