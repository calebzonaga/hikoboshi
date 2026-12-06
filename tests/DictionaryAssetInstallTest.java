package dev.kotoba.launcher;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

public final class DictionaryAssetInstallTest {
  private static final int PAGE_SIZE = 4096;
  private static final int CORPUS_BYTES = 48_873_472;
  private static final Runnable NO_CANCEL = () -> {};

  private static final class Cancelled extends RuntimeException {}

  /** Synthetic valid SQLite envelope with a deterministic body, no large in-memory fixture. */
  private static class Fixture extends InputStream {
    final byte[] header = new byte[100];
    final int length;
    int delivered;
    boolean closed;

    Fixture(int declared, int length) {
      ByteBuffer.wrap(header).put("SQLite format 3\0".getBytes(StandardCharsets.US_ASCII))
          .putShort((short) PAGE_SIZE).putInt(28, declared / PAGE_SIZE);
      this.length = length;
    }

    @Override public int read() {
      if (delivered == length) return -1;
      return delivered < header.length ? header[delivered++] & 255 : (delivered++ & 255);
    }

    @Override public int read(byte[] target, int offset, int n) {
      if (delivered == length) return -1;
      int size = Math.min(n, length - delivered);
      for (int i = 0; i < size; i++) target[offset + i] = (byte) read();
      return size;
    }

    @Override public void close() {
      closed = true;
    }
  }

  public static void main(String[] args) throws Exception {
    Path dir = Files.createTempDirectory("hikoboshi-dictionary-install");
    File target = dir.resolve("dictionary.db").toFile();
    File partial = dir.resolve("dictionary.db.installing").toFile();
    try {
      Fixture huge = new Fixture(CORPUS_BYTES, CORPUS_BYTES);
      int cancelAt = 2 * DictionaryAssetInstall.CHUNK_BYTES + 101;
      try {
        DictionaryAssetInstall.install(target, () -> huge, () -> {
          if (huge.delivered >= cancelAt) throw new Cancelled();
        });
        throw new AssertionError("Expected cancellation");
      } catch (Cancelled expected) {
        require(huge.closed && !target.exists() && !partial.exists(),
            "cancellation must close source and never publish its partial");
        require(huge.delivered >= cancelAt && huge.delivered - cancelAt < DictionaryAssetInstall.CHUNK_BYTES,
            "cancellation must stop within one chunk");
      }

      try {
        DictionaryAssetInstall.install(target, () -> { throw new AssertionError("Asset opened"); },
            () -> { throw new Cancelled(); });
        throw new AssertionError("Expected pre-open cancellation");
      } catch (Cancelled expected) { /* no reads */ }

      for (int size : new int[] {99, PAGE_SIZE - 1, PAGE_SIZE + 1}) {
        try {
          DictionaryAssetInstall.install(target, () -> new Fixture(PAGE_SIZE, size), NO_CANCEL);
          throw new AssertionError("Invalid asset was accepted");
        } catch (IOException expected) {
          require(!target.exists() && !partial.exists(), "invalid asset must not publish");
        }
      }
      Files.write(partial.toPath(), new byte[PAGE_SIZE * 2]);
      boolean[] cancelAtEof = {false};
      Fixture normal = new Fixture(PAGE_SIZE, PAGE_SIZE) {
        @Override public int read() {
          int b = super.read();
          if (b < 0) cancelAtEof[0] = true;
          return b;
        }
      };
      DictionaryAssetInstall.install(target, () -> normal, () -> {
        if (cancelAtEof[0]) throw new Cancelled();
      });
      require(cancelAtEof[0], "test must cancel after the complete write");
      byte[] expected = new byte[PAGE_SIZE];
      new Fixture(PAGE_SIZE, PAGE_SIZE).read(expected);
      require(Arrays.equals(expected, Files.readAllBytes(target.toPath())),
          "whole source must be published exactly, with no stale bytes");
      require(normal.closed && !partial.exists(), "successful install closes and retires partial");
      DictionaryAssetInstall.install(target, () -> { throw new AssertionError("Redundant copy"); }, NO_CANCEL);

      System.out.printf("Cold dictionary: cancelled after %,d of %,d bytes (%,d avoided);"
          + " no partial publish; complete installs reused.%n",
          huge.delivered, CORPUS_BYTES, CORPUS_BYTES - huge.delivered);
    } finally {
      Files.deleteIfExists(target.toPath());
      Files.deleteIfExists(partial.toPath());
      Files.deleteIfExists(dir);
    }
  }

  private static void require(boolean condition, String message) {
    if (!condition) throw new AssertionError(message);
  }
}
