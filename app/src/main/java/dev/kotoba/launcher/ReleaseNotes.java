package dev.kotoba.launcher;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;

/** Version-bound plain-text changelog; its display state is local to each installation. */
final class ReleaseNotes {
  static final String ASSET = "whats-new.txt";
  static final String PREFS = "local_release_notes";
  static final String HANDLED_VERSION = "shown_version"; // Keep the existing once-per-version marker.
  static final String SHOW_AUTOMATICALLY = "show_automatically";
  static final int MAX_MESSAGE_CHARS = 3000;

  private ReleaseNotes() {}

  static boolean isUnseen(long installedCode, long seenCode) {
    return installedCode > 0 && installedCode > seenCode;
  }

  static boolean shouldShow(long installedCode, long handledCode, boolean enabled) {
    return enabled && isUnseen(installedCode, handledCode);
  }

  static long handledThrough(long installedCode, long handledCode) {
    return Math.max(installedCode, handledCode);
  }

  static String read(Reader source, String installedName) throws IOException {
    BufferedReader in = new BufferedReader(source);
    String header = in.readLine();
    if (header == null || !header.equals(installedName)) return "";
    StringBuilder message = new StringBuilder();
    for (String line; (line = in.readLine()) != null; ) {
      if (message.length() + line.length() + 1 > MAX_MESSAGE_CHARS) return "";
      message.append(line).append('\n');
    }
    return message.toString().trim();
  }
}
