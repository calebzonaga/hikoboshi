package dev.kotoba.launcher;

import android.content.SharedPreferences;
import java.util.Objects;

/** One durable preference record. Call load/save on the serial MP3 library worker. */
final class Mp3PlaylistStore {
  private static final String KEY = "mp3_custom_playlists_v1";
  private final SharedPreferences prefs;

  Mp3PlaylistStore(SharedPreferences prefs) {
    this.prefs = Objects.requireNonNull(prefs);
  }

  Mp3Playlists load() {
    try {
      String raw = prefs.getString(KEY, null);
      return raw == null ? Mp3Playlists.empty() : Mp3Playlists.decode(raw);
    } catch (ClassCastException | IllegalArgumentException invalid) {
      // Do not erase a damaged record or expose its contents in an exception.
      throw new IllegalStateException("Could not read playlists");
    }
  }

  boolean save(Mp3Playlists playlists) {
    return prefs.edit().putString(KEY, playlists.encode()).commit();
  }
}
