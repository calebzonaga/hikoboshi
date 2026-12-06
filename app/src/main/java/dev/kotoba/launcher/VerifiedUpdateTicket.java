package dev.kotoba.launcher;

import java.io.File;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;

/** Install-local descriptor, not proof that a cache file is safe to install. */
final class VerifiedUpdateTicket {
  interface Digest { String forFile(File file) throws IOException; }
  interface Archive { void verify(File file) throws IOException; }
  interface Checksum { String read() throws IOException; }

  enum Reverification {
    VERIFIED, REJECTED, RETRY;
    long completedEpoch(long epoch) { return this == RETRY ? -1L : epoch; }
  }

  final UpdatePolicy.ReleaseTag tag;
  final String digest;
  final long size;

  VerifiedUpdateTicket(UpdatePolicy.ReleaseTag tag, String digest, long size) {
    if (tag == null || !UpdatePolicy.hash(digest) || size <= 0 || size > UpdatePolicy.MAX_APK)
      throw new IllegalArgumentException("Invalid update ticket");
    this.tag = tag;
    this.digest = digest;
    this.size = size;
  }

  String encode() { return tag.tag + "|" + digest + "|" + size; }

  static VerifiedUpdateTicket decode(String encoded) {
    if (encoded == null || encoded.length() > 160) return null;
    String[] parts = encoded.split("\\|", -1);
    if (parts.length != 3) return null;
    UpdatePolicy.ReleaseTag tag = UpdatePolicy.tag(parts[0], false);
    if (tag == null) tag = UpdatePolicy.tag(parts[0], true);
    try {
      long bytes = Long.parseLong(parts[2]);
      if (!Long.toString(bytes).equals(parts[2])) return null;
      return new VerifiedUpdateTicket(tag, parts[1], bytes);
    } catch (IllegalArgumentException invalid) {
      return null;
    }
  }

  boolean matchesOffer(UpdatePolicy.ReleaseTag offered, String sha, long bytes, Checksum fallback)
      throws InterruptedIOException {
    if (offered == null || !tag.tag.equals(offered.tag) || size != bytes) return false;
    if (sha != null) return digest.equals(sha);
    try {
      return digest.equals(fallback.read());
    } catch (InterruptedIOException cancelled) {
      throw cancelled;
    } catch (IOException unavailable) {
      // Missing evidence is not contradictory. This exact private cache is already verified.
      return true;
    }
  }

  boolean verify(File file, Digest hash, Archive archive) throws IOException {
    if (!Files.isRegularFile(file.toPath(), LinkOption.NOFOLLOW_LINKS) || file.length() != size
        || !digest.equals(hash.forFile(file))) return false;
    archive.verify(file);
    return true;
  }

  static boolean sameRequest(long request, long currentEpoch, String snapshot, String currentValue) {
    return request == currentEpoch && snapshot != null && snapshot.equals(currentValue);
  }
}
