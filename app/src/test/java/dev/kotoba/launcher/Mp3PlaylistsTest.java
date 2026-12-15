package dev.kotoba.launcher;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class Mp3PlaylistsTest {
  public static void main(String[] args) {
    final String a = "content://fixture/doc/a", b = "content://fixture/doc/b";
    List<String> library = Arrays.asList(a, b);
    Mp3Playlists start = Mp3Playlists.empty();
    Mp3Playlists custom = start.create("road", "旅の音楽").withTrack("road", b)
        .withTrack("road", a).withTrack("road", b);
    check(start.entries().isEmpty());
    check(custom.trackUris(Mp3Playlists.ALL_SONGS, library).equals(library));
    check(custom.trackUris("road", library).equals(Arrays.asList(b, a)));
    check(custom.trackUris("road", Collections.singletonList(a)).equals(Collections.singletonList(a)));
    check(custom.trackUris("road", library).equals(Arrays.asList(b, a)));
    check(custom.trackUris("missing", library).isEmpty());
    check(custom.withoutTrack("road", a).entries().get(0).members.equals(Collections.singletonList(b)));
    Mp3Playlists restored = Mp3Playlists.decode(custom.encode());
    check(restored.encode().equals(custom.encode()));
    check("旅の音楽".equals(restored.entries().get(0).title));
    check("New name".equals(restored.rename("road", "New name").entries().get(0).title));
    check(restored.delete("road").entries().isEmpty());
    final String c = "content://fixture/doc/c";
    Mp3Playlists queue = restored.withTrack("road", c);
    check(queue.playbackMembers("road", a).equals(Arrays.asList(b, a, c)));
    check(queue.withoutTrack("road", c).playbackMembers("road", a).equals(Arrays.asList(b, a)));
    check(queue.withoutTrack("road", a).playbackMembers("road", a) == null);
    check(queue.delete("road").playbackMembers("road", a) == null);
    check(queue.rename("road", "Renamed").playbackMembers("road", a).equals(Arrays.asList(b, a, c)));
    reject(() -> custom.delete(Mp3Playlists.ALL_SONGS));
    reject(() -> custom.create(Mp3Playlists.ALL_SONGS, "attempt"));
    reject(() -> custom.rename("road", "invalid\nname"));
    reject(() -> custom.withTrack("road", "https://fixture/doc/b"));
    reject(() -> Mp3Playlists.decode(custom.encode() + "\nmalformed"));
    for (int i = 0; i < 512; i++) {
      if (i == 0) restored = Mp3Playlists.empty().create("limit", "Limit");
      restored = restored.withTrack("limit", "content://fixture/doc/" + i);
    }
    final Mp3Playlists full = restored;
    reject(() -> full.withTrack("limit", "content://fixture/doc/extra"));
    check(Mp3Playlists.decode(full.encode()).entries().get(0).members.size() == 512);
  }

  private static void check(boolean condition) { if (!condition) throw new AssertionError(); }

  private static void reject(Runnable check) {
    try { check.run(); } catch (IllegalArgumentException expected) { return; }
    throw new AssertionError("Expected invalid data to be rejected");
  }
}
