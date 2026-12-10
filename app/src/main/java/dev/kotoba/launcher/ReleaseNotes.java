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


  static final String HISTORY_ASSET = "whats-new-history.txt";
  private static final int MAX_HISTORY_CHARS = 48_000;
  private static final int MAX_PREVIOUS = 10;

  /** Current notes first, then bounded archived notes for known skipped installs. */
  static String withSkipped(String current, Reader source, long installedCode, long handledCode)
      throws IOException {
    if (current.isEmpty() || handledCode <= 0 || installedCode <= handledCode
        || installedCode - handledCode <= 1) return current;
    StringBuilder raw = new StringBuilder();
    char[] buffer = new char[1024];
    for (int n; (n = source.read(buffer)) != -1; ) {
      if (raw.length() + n > MAX_HISTORY_CHARS) return current;
      raw.append(buffer, 0, n);
    }
    StringBuilder out = new StringBuilder(current);
    long previousCode = Long.MAX_VALUE;
    int shown = 0;
    for (String block : raw.toString().split("(?m)^@")) {
      if (block.trim().isEmpty()) continue;
      int newline = block.indexOf('\n');
      if (newline < 0) return current;
      String header = block.substring(0, newline);
      int tab = header.indexOf('\t');
      if (tab < 1 || !header.substring(tab + 1).matches("[0-9]+(\\.[0-9]+){2}"))
        return current;
      long code;
      try {
        code = Long.parseLong(header.substring(0, tab));
      } catch (NumberFormatException invalid) {
        return current;
      }
      String notes = block.substring(newline + 1).trim();
      if (code <= 0 || code >= previousCode || notes.isEmpty() || notes.length() > MAX_MESSAGE_CHARS)
        return current;
      previousCode = code;
      if (code >= installedCode || code <= handledCode) continue;
      if (shown == MAX_PREVIOUS) {
        out.append("\n\nOlder notes are not shown here.");
        break;
      }
      out.append("\n\nHikoboshi ").append(header.substring(tab + 1)).append('\n').append(notes);
      shown++;
    }
    return out.toString();
  }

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
