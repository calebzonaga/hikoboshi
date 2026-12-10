package dev.kotoba.launcher;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

public final class EnglishT9CorpusTest {
  private static final String KEYMAP = "22233344455566677778889999";

  private static void reject(byte[] bytes) throws Exception {
    try {
      EnglishT9.readRankedAsset(new ByteArrayInputStream(bytes), null);
      throw new AssertionError("Accepted malformed corpus");
    } catch (IOException expected) {}
  }

  private static final class Tracked extends ByteArrayInputStream {
    boolean closed;
    Tracked(byte[] bytes) { super(bytes); }
    int consumed() { return pos; }
    @Override public void close() { closed = true; }
  }

  public static void main(String[] args) throws Exception {
    Path corpus = Path.of(args[0]);
    byte[] bytes = Files.readAllBytes(corpus);
    List<String> words = Files.readAllLines(corpus, StandardCharsets.US_ASCII);
    Tracked stream = new Tracked(bytes);
    EnglishT9 streamed = EnglishT9.readRankedAsset(stream, () -> false);
    if (stream.closed || stream.consumed() != bytes.length) throw new AssertionError("Stream ownership");
    EnglishT9 baseline = new EnglishT9(words);
    Set<String> prefixes = new HashSet<>();
    for (String word : words) {
      StringBuilder seq = new StringBuilder();
      for (int i = 0; i < word.length(); i++) {
        seq.append(KEYMAP.charAt(word.charAt(i) - 'a'));
        prefixes.add(seq.toString());
      }
    }
    for (String prefix : prefixes) {
      if (!streamed.predict(prefix, 8).equals(baseline.predict(prefix, 8)))
        throw new AssertionError("Rank mismatch at " + prefix);
    }
    if (!streamed.predict("43556", 8).contains("hello")
        || !streamed.predict("4663", 8).contains("home")) throw new AssertionError("Expected suggestions");

    byte[] replaced = bytes.clone();
    replaced[0] = 'z';  // Valid shape and counts; digest must still reject.
    reject(replaced);
    byte[] invalid = bytes.clone();
    invalid[0] = (byte) 0xff;
    reject(invalid);
    reject(Arrays.copyOf(bytes, bytes.length - 1));
    reject(Arrays.copyOf(bytes, bytes.length + 1));
    reject("aaaaaaaaaaaaaaaaaaaaaaaaa\n".getBytes(StandardCharsets.US_ASCII));

    AtomicInteger checks = new AtomicInteger();
    Tracked obsolete = new Tracked(bytes);
    try {
      EnglishT9.readRankedAsset(obsolete, () -> checks.incrementAndGet() == 3);
      throw new AssertionError("Accepted cancelled corpus");
    } catch (InterruptedIOException expected) {}
    if (obsolete.consumed() <= 0 || obsolete.consumed() >= bytes.length || obsolete.closed)
      throw new AssertionError("Cancelled read consumed " + obsolete.consumed());
    System.out.println("T9 corpus passed " + prefixes.size()
        + " rank-parity prefixes, format/digest rejections, and bounded cancellation after "
        + obsolete.consumed() + " bytes.");
  }
}
