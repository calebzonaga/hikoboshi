package dev.kotoba.launcher;

import java.net.URI;
import java.net.URLEncoder;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** Matching and URL rules for the optional Renshuu word export. No I/O or credentials. */
final class RenshuuContract {
  private static final String V1 = "https://api.renshuu.org/v1";

  private RenshuuContract() {}

  enum Kind { LIST, SCHEDULE }

  static final class Destination {
    final Kind kind;
    final long id;

    Destination(Kind kind, long id) {
      this.kind = Objects.requireNonNull(kind, "Destination kind");
      this.id = positive(id, "Destination ID");
    }
  }

  static final class Candidate {
    final long id;
    final String spelling, reading;
    final List<String> alternates;

    Candidate(long id, String spelling, List<String> alternates, String reading) {
      this.id = id;
      this.spelling = spelling;
      this.reading = reading;
      this.alternates = alternates == null ? Collections.emptyList()
          : Collections.unmodifiableList(new ArrayList<>(alternates));
    }
  }

  enum Status { UNIQUE, NOT_FOUND, AMBIGUOUS }

  static final class Match {
    final Status status;
    /** The remote word ID, or 0 if an exact, unique match could not be established. */
    final long wordId;

    private Match(Status status, long wordId) {
      this.status = status;
      this.wordId = wordId;
    }
  }

  static Match match(String spelling, String reading, Iterable<Candidate> candidates) {
    String exactSpelling = spellingKey(spelling);
    String exactReading = readingKey(reading);
    if (exactSpelling.isEmpty() || exactReading.isEmpty() || candidates == null)
      return new Match(Status.NOT_FOUND, 0);

    long matchId = 0;
    for (Candidate candidate : candidates) {
      if (candidate == null || candidate.id <= 0 || candidate.id == matchId
          || !exactReading.equals(readingKey(candidate.reading))) continue;
      boolean hasSpelling = exactSpelling.equals(spellingKey(candidate.spelling));
      for (int i = 0; !hasSpelling && i < candidate.alternates.size(); i++)
        hasSpelling = exactSpelling.equals(spellingKey(candidate.alternates.get(i)));
      if (!hasSpelling) continue;
      if (matchId != 0) return new Match(Status.AMBIGUOUS, 0);
      matchId = candidate.id;
    }
    return matchId == 0 ? new Match(Status.NOT_FOUND, 0) : new Match(Status.UNIQUE, matchId);
  }

  static URI searchUri(String spelling, int page) {
    String exactSpelling = spellingKey(spelling);
    if (exactSpelling.isEmpty()) throw new IllegalArgumentException("Spelling is missing or invalid");
    positive(page, "Page");
    return URI.create(V1 + "/word/search?value=" + encode(exactSpelling) + "&pg=" + page);
  }

  static URI knownVocabularyPageUri(int page) {
    positive(page, "Page");
    return URI.create(V1 + "/list/all/vocab?history=no&pg=" + page);
  }

  static URI listsUri() {
    return URI.create(V1 + "/lists");
  }

  static URI schedulesUri() {
    return URI.create(V1 + "/schedule");
  }

  static URI exportUri(long wordId, Destination destination) {
    positive(wordId, "Word ID");
    Objects.requireNonNull(destination, "Destination");
    String parameter = destination.kind == Kind.LIST ? "list_id" : "sched_id";
    return URI.create(V1 + "/word/" + wordId + "?" + parameter + "=" + destination.id);
  }

  private static long positive(long id, String label) {
    if (id <= 0) throw new IllegalArgumentException(label + " must be positive");
    return id;
  }

  private static String spellingKey(String value) {
    return validText(value) ? Normalizer.normalize(value, Normalizer.Form.NFC) : "";
  }

  private static String readingKey(String value) {
    if (!validText(value)) return "";
    // Only normalize halfwidth kana to fullwidth. Keep punctuation, spaces, small kana,
    // long-vowel marks, dakuten, case and unrelated compatibility characters significant.
    StringBuilder normalized = new StringBuilder(value.length());
    boolean hasKana = false;
    for (int i = 0; i < value.length();) {
      char c = value.charAt(i);
      if (halfwidthKana(c)) {
        int start = i++;
        while (i < value.length() && halfwidthKana(value.charAt(i))) i++;
        normalized.append(Normalizer.normalize(value.substring(start, i), Normalizer.Form.NFKC));
        for (int j = start; !hasKana && j < i; j++)
          hasKana = value.charAt(j) >= '\uff66' && value.charAt(j) <= '\uff9d'
              && value.charAt(j) != '\uff70';
      } else {
        hasKana |= (c >= 'ぁ' && c <= 'ゖ') || (c >= 'ァ' && c <= 'ヺ');
        normalized.append(c);
        i++;
      }
    }
    return hasKana ? AppSearchOrder.readingKey(normalized.toString()) : "";
  }

  private static boolean halfwidthKana(char c) {
    return c >= '\uff66' && c <= '\uff9f';
  }

  /** Reject blank, control-containing, and malformed UTF-16 before transport or matching. */
  private static boolean validText(String value) {
    if (value == null) return false;
    boolean nonSpace = false;
    for (int i = 0; i < value.length();) {
      int cp = value.codePointAt(i);
      if (Character.isISOControl(cp) || (cp >= 0xd800 && cp <= 0xdfff)) return false;
      nonSpace |= !Character.isWhitespace(cp) && !Character.isSpaceChar(cp);
      i += Character.charCount(cp);
    }
    return nonSpace;
  }

  private static String encode(String value) {
    try {
      return URLEncoder.encode(value, "UTF-8").replace("+", "%20").replace("*", "%2A");
    } catch (java.io.UnsupportedEncodingException impossible) {
      throw new AssertionError(impossible);
    }
  }
}
