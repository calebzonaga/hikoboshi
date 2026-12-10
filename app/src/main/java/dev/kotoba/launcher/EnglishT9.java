package dev.kotoba.launcher;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.nio.charset.StandardCharsets;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BooleanSupplier;

/** Offline English keypad index. The input order is the sole frequency rank. */
final class EnglishT9 {
  static final int MAX_WORD_LENGTH = 24;
  static final int MAX_RANKED_WORDS = 16_384;
  static final int MAX_RESULTS = 8;

  private static final int ASSET_WORDS = 8_192;
  private static final int ASSET_BYTES = 62_475;
  private static final String ASSET_SHA256 =
      "200bd1cf16838acf4f498cd3cdcbd9064f8111a81ab4c5406773163012fec5ec";
  private final Node root = new Node();

  private EnglishT9() {}

  /**
   * Read the packaged ranked data on an opt-in worker. The caller owns the stream. No partially
   * built index is returned on stale ownership, IO failure, or mismatched data.
   */
  static EnglishT9 readRankedAsset(InputStream input, BooleanSupplier cancelled) throws IOException {
    checkCancelled(cancelled);
    final MessageDigest digest;
    try {
      digest = MessageDigest.getInstance("SHA-256");
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
    InputStream in = new BufferedInputStream(new DigestInputStream(input, digest), 4096);
    byte[] word = new byte[MAX_WORD_LENGTH];
    EnglishT9 result = new EnglishT9();
    int bytes = 0, rows = 0, length = 0;
    for (int value; (value = in.read()) != -1;) {
      if (++bytes > ASSET_BYTES) throw new IOException("T9 corpus exceeds the expected byte count");
      if ((bytes & 4095) == 0) checkCancelled(cancelled);
      if (value == '\n') {
        if (length == 0 || (length == 1 && word[0] != 'a' && word[0] != 'i')
            || ++rows > ASSET_WORDS) throw new IOException("Invalid T9 corpus row");
        result.addWord(new String(word, 0, length, StandardCharsets.US_ASCII));
        length = 0;
      } else {
        if (value < 'a' || value > 'z' || length == word.length)
          throw new IOException("Invalid T9 corpus letter");
        word[length++] = (byte) value;
      }
    }
    checkCancelled(cancelled);
    if (bytes != ASSET_BYTES || rows != ASSET_WORDS || length != 0
        || !MessageDigest.isEqual(digest.digest(), expectedDigest()))
      throw new IOException("T9 corpus did not match the packaged data");
    return result;
  }

  private static byte[] expectedDigest() {
    byte[] bytes = new byte[32];
    for (int i = 0; i < bytes.length; i++) {
      int j = 2 * i;
      bytes[i] = (byte) (16 * Character.digit(ASSET_SHA256.charAt(j), 16)
          + Character.digit(ASSET_SHA256.charAt(j + 1), 16));
    }
    return bytes;
  }

  private static void checkCancelled(BooleanSupplier cancelled) throws InterruptedIOException {
    if (Thread.currentThread().isInterrupted() || (cancelled != null && cancelled.getAsBoolean()))
      throw new InterruptedIOException("T9 corpus load no longer needed");
  }

  EnglishT9(List<String> rankedWords) {
    if (rankedWords == null) throw new IllegalArgumentException("Word list is null");
    int inspected = 0;
    for (String raw : rankedWords) {
      if (inspected++ == MAX_RANKED_WORDS) break;
      String word = asciiWord(raw);
      if (word != null) addWord(word);
    }
  }

  private void addWord(String word) {
    Node node = root;
    for (int i = 0; i < word.length(); i++) {
      node = node.child(key(word.charAt(i)), true);
      if (i + 1 == word.length()) node.exact = append(node.exact, word);
      else node.longer = append(node.longer, word);
    }
  }

  /** Returns exact-length matches before completions; invalid input returns no candidates. */
  List<String> predict(CharSequence digits, int limit) {
    if (digits == null || digits.length() == 0 || digits.length() > MAX_WORD_LENGTH || limit <= 0)
      return Collections.emptyList();
    Node node = root;
    for (int i = 0; i < digits.length(); i++) {
      int slot = digits.charAt(i) - '2';
      if (slot < 0 || slot >= 8) return Collections.emptyList();
      node = node.child(slot, false);
      if (node == null) return Collections.emptyList();
    }
    limit = Math.min(limit, MAX_RESULTS);
    List<String> out = new ArrayList<>(limit);
    copy(node.exact, out, limit);
    copy(node.longer, out, limit);
    return out.isEmpty() ? Collections.emptyList() : Collections.unmodifiableList(out);
  }

  private static void copy(List<String> source, List<String> out, int limit) {
    if (source == null) return;
    for (int i = 0; i < source.size() && out.size() < limit; i++) out.add(source.get(i));
  }

  private static List<String> append(List<String> words, String word) {
    if (words == null) words = new ArrayList<>(1);
    if (words.size() < MAX_RESULTS && !words.contains(word)) words.add(word);
    return words;
  }

  private static String asciiWord(String raw) {
    if (raw == null || raw.isEmpty() || raw.length() > MAX_WORD_LENGTH) return null;
    char[] letters = raw.toCharArray();
    for (int i = 0; i < letters.length; i++) {
      char c = letters[i];
      if (c >= 'A' && c <= 'Z') c += 'a' - 'A';
      if (c < 'a' || c > 'z') return null;
      letters[i] = c;
    }
    return new String(letters);
  }

  private static int key(char letter) {
    return "00011122233344455556667777".charAt(letter - 'a') - '0';
  }

  private static final class Node {
    private Node[] children;
    private List<String> exact, longer;

    Node child(int slot, boolean create) {
      if (children == null) {
        if (!create) return null;
        children = new Node[8];
      }
      if (children[slot] == null && create) children[slot] = new Node();
      return children[slot];
    }
  }
}
