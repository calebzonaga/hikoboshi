package dev.kotoba.launcher;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/** Bounded cold extraction; called while the caller holds its process-wide installation lock. */
final class DictionaryAssetInstall {
  static final int CHUNK_BYTES = 64 * 1024;
  private static final byte[] SQLITE_MAGIC = "SQLite format 3\0".getBytes(StandardCharsets.US_ASCII);

  interface Source {
    InputStream open() throws IOException;
  }

  private DictionaryAssetInstall() {}

  static void install(File target, Source source, Runnable checkCanceled) throws IOException {
    checkCanceled.run();
    if (target.isFile()) return;
    // One named sibling is enough: abandon any incomplete copy after a process stop.
    File partial = new File(target.getParentFile(), target.getName() + ".installing");
    try {
      try (InputStream input = source.open(); FileOutputStream output = new FileOutputStream(partial)) {
        byte[] chunk = new byte[CHUNK_BYTES];
        readHeader(input, chunk, checkCanceled);
        long expected = databaseBytes(chunk);
        checkCanceled.run();
        output.write(chunk, 0, 100);
        long length = 100L;
        while (length < expected) {
          checkCanceled.run();
          int n = input.read(chunk, 0, (int) Math.min(chunk.length, expected - length));
          if (n <= 0) throw new IOException("Incomplete dictionary asset");
          checkCanceled.run();
          output.write(chunk, 0, n);
          length += n;
        }
        // The full payload is already written. Finish validating/publishing even if
        // visibility changes during the sync; discarding it would force a full recopy.
        if (input.read() != -1) throw new IOException("Unexpected dictionary asset length");
        output.getFD().sync();
      }
      Files.move(partial.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE);
    } finally {
      // Failed or canceled installs never replace the usable database. The path is reused
      // on the next attempt even if the process was force-stopped before reaching here.
      if (partial.exists()) partial.delete();
    }
  }

  private static void readHeader(InputStream input, byte[] chunk, Runnable checkCanceled)
      throws IOException {
    for (int offset = 0; offset < 100; ) {
      checkCanceled.run();
      int n = input.read(chunk, offset, 100 - offset);
      if (n <= 0) throw new IOException("Incomplete dictionary header");
      offset += n;
    }
  }

  // This app builds a fixed SQLite asset with a valid in-header page count. Check the
  // envelope here; ordinary SQLite validation remains part of the read-only open.
  private static long databaseBytes(byte[] header) throws IOException {
    for (int i = 0; i < SQLITE_MAGIC.length; i++)
      if (header[i] != SQLITE_MAGIC[i]) throw new IOException("Invalid dictionary header");
    int pageSize = ((header[16] & 255) << 8) | (header[17] & 255);
    if (pageSize == 1) pageSize = 65_536;
    long pages = unsigned32(header, 28);
    if (pageSize < 512 || pageSize > 65_536 || (pageSize & (pageSize - 1)) != 0
        || pages == 0 || unsigned32(header, 24) != unsigned32(header, 92))
      throw new IOException("Invalid dictionary page count");
    return pages * pageSize;
  }

  private static long unsigned32(byte[] bytes, int offset) {
    long value = 0;
    for (int i = 0; i < 4; i++) value = (value << 8) | (bytes[offset + i] & 255L);
    return value;
  }
}
