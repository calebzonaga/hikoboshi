package dev.kotoba.launcher;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

final class VerifiedUpdateTicketTest {
  public static void main(String[] args) throws Exception {
    Path file = Files.createTempFile("hikoboshi-verified-ticket-", ".apk");
    try {
      Files.write(file, new byte[]{1, 2, 3});
      String digest = hash(file);
      VerifiedUpdateTicket ticket = new VerifiedUpdateTicket(
          UpdatePolicy.tag("v0.2.43-beta.1", true), digest, 3);
      String state = ticket.encode();
      VerifiedUpdateTicket restored = VerifiedUpdateTicket.decode(state);
      int[] validations = {0};
      check(restored != null && restored.tag.preview(), "Ticket survives Activity recreation");
      check(!UpdatePolicy.Track.STABLE.permits(restored.tag), "Stable cannot restore a beta");
      check(UpdatePolicy.Track.BETA.permits(restored.tag), "Beta may restore its candidate");
      check(restored.verify(file.toFile(), f -> hash(f.toPath()), f -> validations[0]++),
          "Offline restored file requires both SHA-256 and archive validation");
      check(validations[0] == 1, "Archive validation ran once");
      try {
        restored.verify(file.toFile(), f -> hash(f.toPath()), f -> { throw new IOException("bad signer"); });
        throw new AssertionError("Rejected APK must never become ready");
      } catch (IOException expected) {
        check("bad signer".equals(expected.getMessage()), "Archive failure propagated");
      }
      Files.write(file, new byte[]{3, 2, 1});
      check(!restored.verify(file.toFile(), f -> hash(f.toPath()), f -> validations[0]++),
          "Identical-length corrupt bytes fail SHA-256");
      check(validations[0] == 1, "Do not parse mismatched bytes");
      Files.delete(file);
      check(!restored.verify(file.toFile(), f -> { throw new AssertionError("missing file hashed"); },
          f -> { throw new AssertionError("missing file parsed"); }), "Evicted cache disables Install");
      check(!VerifiedUpdateTicket.sameRequest(4, 6, state, state), "Track switch and round trip discard prior result");
      check(!VerifiedUpdateTicket.sameRequest(4, 4, state, null), "Removed ticket discards late result");
      check(VerifiedUpdateTicket.sameRequest(4, 4, state, state), "Current exact verification accepted");
      UpdatePolicy.ReleaseTag offered = UpdatePolicy.tag("v0.2.43-beta.1", true);
      VerifiedUpdateTicket.Checksum never = () -> { throw new AssertionError("Unexpected network lookup"); };
      check(restored.matchesOffer(offered, digest, 3, never), "Exact feed ticket preserved");
      check(!restored.matchesOffer(UpdatePolicy.tag("v0.2.43-beta.2", true), digest, 3, never),
          "Same version, different beta is distinct");
      check(!restored.matchesOffer(offered, null, 2, never), "Different length rejects before fallback");
      check(!restored.matchesOffer(offered, "0".repeat(64), 3, never), "Changed metadata digest rejects");
      check(restored.matchesOffer(offered, null, 3, () -> digest), "Nullable metadata with same checksum keeps Install");
      check(!restored.matchesOffer(offered, null, 3, () -> "0".repeat(64)), "Changed fallback checksum rejects");
      check(restored.matchesOffer(offered, null, 3, () -> { throw new IOException("offline"); }),
          "Unavailable checksum cannot invalidate already verified bytes");
      try {
        restored.matchesOffer(offered, null, 3, () -> { throw new java.io.InterruptedIOException(); });
        throw new AssertionError("Lifecycle cancellation must not publish metadata");
      } catch (java.io.InterruptedIOException expected) {
        // Not a successful unchanged check.
      }
      check(VerifiedUpdateTicket.Reverification.RETRY.completedEpoch(8) == -1L
          && VerifiedUpdateTicket.Reverification.REJECTED.completedEpoch(8) == 8L
          && VerifiedUpdateTicket.Reverification.VERIFIED.completedEpoch(8) == 8L,
          "Only transient recovery rearms the next check");
      check(VerifiedUpdateTicket.decode("v0.2.43|../../x|3") == null
          && VerifiedUpdateTicket.decode("v0.2.43|" + digest + "|03") == null
          && VerifiedUpdateTicket.decode("v0.2.43|" + digest + "|120000001") == null,
          "Reject untrusted names and invalid size");
      System.out.println("Verified update tickets require exact offline digest/archive, and fence stale results.");
    } finally {
      Files.deleteIfExists(file);
    }
  }

  private static String hash(Path path) throws IOException {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path)));
    } catch (NoSuchAlgorithmException unavailable) {
      throw new AssertionError(unavailable);
    }
  }

  private static void check(boolean condition, String reason) {
    if (!condition) throw new AssertionError(reason);
  }
}
