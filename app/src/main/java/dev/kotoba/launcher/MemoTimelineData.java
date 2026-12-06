package dev.kotoba.launcher;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Private timeline format and atomic mutation policy, independent of Android. */
class MemoTimelineData {
  static final String PREF = "memo_timeline_v1", LEGACY_NOTE = "note";
  static final int MAX_TEXT_CHARS = 2_000, MAX_POSTS = 200;
  static final Object LOCK = new Object();
  private static final String LEGACY_ID = "legacy";
  private static final long MIN_TIME = -62_135_596_800_000L;
  private static final long MAX_TIME = 253_402_300_799_999L;
  private static final int MAX_FORMAT_CHARS = MAX_POSTS * (MAX_TEXT_CHARS * 2 + 105) + 80;
  private static final Comparator<Post> NEWEST = Comparator
      .comparingLong((Post post) -> post.postedAtMillis)
      .thenComparingLong(post -> post.sequence).reversed();

  static final class Post {
    final String id, text;
    final long postedAtMillis;
    final boolean imported;
    private final long sequence;

    private Post(String id, String text, long postedAtMillis, boolean imported, long sequence) {
      this.id = id;
      this.text = text;
      this.postedAtMillis = postedAtMillis;
      this.imported = imported;
      this.sequence = sequence;
    }
  }

  static final class Record {
    final String timeline, note;

    Record(String timeline, String note) {
      this.timeline = timeline;
      this.note = note;
    }
  }

  interface Persistence {
    Record load();
    boolean save(Record record);
  }

  private final Persistence persistence;

  MemoTimelineData(Persistence persistence) {
    this.persistence = persistence;
  }

  List<Post> posts() {
    synchronized (LOCK) {
      // Reading legacy memos should not be blocked by a failed write.
      State state = decodeLive(persistence.load());
      sort(state);
      List<Post> result = new ArrayList<>(state.posts);
      if (state.note != null) result.add(new Post(LEGACY_ID, state.note, 0L, true, 0L));
      return Collections.unmodifiableList(result);
    }
  }

  Post add(String text, long postedAtMillis) {
    if (!validText(text) || !validTime(postedAtMillis))
      throw new IllegalArgumentException("Invalid timeline post");
    synchronized (LOCK) {
      State state = decodeLive(persistence.load());
      if (state.posts.size() >= MAX_POSTS) throw new IllegalArgumentException("Timeline is full");
      if (state.nextSequence == Long.MAX_VALUE) throw new IllegalStateException("Timeline sequence exhausted");
      Post post = new Post(UUID.randomUUID().toString(), text, postedAtMillis, false, state.nextSequence++);
      state.posts.add(post);
      save(state);
      return post;
    }
  }

  Post delete(String id) {
    synchronized (LOCK) {
      State state = decodeLive(persistence.load());
      if (LEGACY_ID.equals(id) && state.note != null) {
        Post result = new Post(LEGACY_ID, state.note, 0L, true, 0L);
        state.note = null;
        save(state);
        return result;
      }
      for (int i = 0; i < state.posts.size(); i++) {
        if (state.posts.get(i).id.equals(id)) {
          Post result = state.posts.remove(i);
          save(state);
          return result;
        }
      }
      return null;
    }
  }

  boolean reinstate(Post post) {
    if (post == null) return false;
    synchronized (LOCK) {
      State state = decodeLive(persistence.load());
      if (post.imported) {
        if (state.note != null) return false;
        state.note = post.text;
      } else {
        if (state.posts.size() >= MAX_POSTS || post.sequence >= state.nextSequence) return false;
        for (Post current : state.posts)
          if (current.id.equals(post.id) || current.sequence == post.sequence) return false;
        state.posts.add(post);
      }
      save(state);
      return true;
    }
  }

  /** A v1 backup created today is always explicit, including an intentionally empty timeline. */
  static Record backupRecord(Record local) {
    return encode(decode(local));
  }

  static int postCount(Record record) {
    State state = decode(record);
    return state.posts.size() + (state.note == null ? 0 : 1);
  }

  /** A legacy backup can replace its original memo slot but cannot discard newer authored posts. */
  static Record restoreRecord(Record local, Record incoming, boolean hasLegacyNote) {
    if (incoming.timeline != null) return backupRecord(incoming);
    if (!hasLegacyNote) return local;
    State state = decodeLive(local);
    state.note = noteOrNull(incoming.note);
    return encode(state);
  }

  private void save(State state) {
    if (!persistence.save(encode(state))) throw new IllegalStateException("Could not confirm timeline write");
  }

  private static void sort(State state) {
    state.posts.sort(NEWEST);
  }

  private static final class State {
    long nextSequence = 1;
    String note;
    final List<Post> posts = new ArrayList<>();
  }

  private static String noteOrNull(String value) {
    return value == null || value.isEmpty() ? null : value;
  }

  private static Record encode(State state) {
    sort(state);
    StringBuilder data = new StringBuilder("M1\n")
        .append(state.nextSequence).append('\t').append(state.note == null ? '0' : '1').append('\n');
    for (Post post : state.posts) {
      // XML-backed preferences may normalize literal CR/CRLF; escape CR losslessly.
      String text = post.text.replace("~", "~~").replace("\r", "~r");
      data.append(post.id).append('\t').append(post.postedAtMillis).append('\t').append(post.sequence)
          .append('\t').append(text.length()).append('\n').append(text);
    }
    return new Record(data.toString(), state.note);
  }

  private static State decode(Record record) { return decode(record, false); }

  private static State decodeLive(Record record) { return decode(record, true); }

  private static State decode(Record record, boolean useCanonicalNote) {
    State state = new State();
    state.note = noteOrNull(record.note);
    String raw = record.timeline;
    if (raw == null) return state;
    if (raw.length() > MAX_FORMAT_CHARS || !raw.startsWith("M1\n")) throw invalid();
    int tab = delimiter(raw, '\t', 3, 20);
    int newline = delimiter(raw, '\n', tab + 1, 1);
    state.nextSequence = number(raw, 3, tab);
    if (state.nextSequence < 1 || newline != tab + 2) throw invalid();
    char legacyMarker = raw.charAt(tab + 1);
    // The live legacy preference is canonical; imported backups remain strict.
    if (legacyMarker != '0' && legacyMarker != '1'
        || !useCanonicalNote && legacyMarker != (state.note == null ? '0' : '1')) throw invalid();
    Set<String> ids = new HashSet<>();
    Set<Long> sequences = new HashSet<>();
    for (int position = newline + 1; position < raw.length(); ) {
      if (state.posts.size() == MAX_POSTS) throw invalid();
      int idEnd = delimiter(raw, '\t', position, 36);
      if (idEnd - position != 36) throw invalid();
      String id = raw.substring(position, idEnd);
      if (!validId(id) || !ids.add(id)) throw invalid();
      int timeEnd = delimiter(raw, '\t', idEnd + 1, 20);
      long time = number(raw, idEnd + 1, timeEnd);
      int sequenceEnd = delimiter(raw, '\t', timeEnd + 1, 20);
      long sequence = number(raw, timeEnd + 1, sequenceEnd);
      int lengthEnd = delimiter(raw, '\n', sequenceEnd + 1, 4);
      long length = number(raw, sequenceEnd + 1, lengthEnd);
      if (!validTime(time) || sequence < 1 || sequence >= state.nextSequence
          || !sequences.add(sequence) || length < 1 || length > MAX_TEXT_CHARS * 2
          || length > raw.length() - lengthEnd - 1) throw invalid();
      position = lengthEnd + 1 + (int) length;
      String text = unescape(raw, lengthEnd + 1, position);
      if (!validText(text)) throw invalid();
      state.posts.add(new Post(id, text, time, false, sequence));
    }
    return state;
  }

  private static String unescape(String raw, int start, int end) {
    int marker = start;
    while (marker < end && raw.charAt(marker) != '~') marker++;
    if (marker == end) return raw.substring(start, end);
    StringBuilder text = new StringBuilder(end - start).append(raw, start, marker);
    for (int i = marker; i < end; i++) {
      char c = raw.charAt(i);
      if (c != '~') text.append(c);
      else {
        if (++i == end) throw invalid();
        char code = raw.charAt(i);
        if (code == '~') text.append('~');
        else if (code == 'r') text.append('\r');
        else throw invalid();
      }
    }
    return text.toString();
  }

  private static int delimiter(String raw, char delimiter, int start, int max) {
    for (int i = start; i < raw.length() && i <= start + max; i++)
      if (raw.charAt(i) == delimiter) return i;
    throw invalid();
  }

  private static long number(String raw, int start, int end) {
    if (start >= end) throw invalid();
    int begin = raw.charAt(start) == '-' ? start + 1 : start;
    if (begin == end) throw invalid();
    for (int i = begin; i < end; i++)
      if (raw.charAt(i) < '0' || raw.charAt(i) > '9') throw invalid();
    try {
      return Long.parseLong(raw.substring(start, end));
    } catch (NumberFormatException overflow) {
      throw invalid();
    }
  }

  private static boolean validId(String id) {
    for (int i = 0; i < id.length(); i++) {
      char c = id.charAt(i);
      if (i == 8 || i == 13 || i == 18 || i == 23 ? c != '-'
          : !((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f'))) return false;
    }
    return true;
  }

  private static boolean validTime(long time) {
    return time >= MIN_TIME && time <= MAX_TIME;
  }

  static boolean canPost(CharSequence draft, boolean pending) {
    if (pending || draft == null) return false;
    for (int i = 0; i < draft.length(); i++) {
      char c = draft.charAt(i);
      if (!Character.isWhitespace(c) && !Character.isSpaceChar(c)) return true;
    }
    return false;
  }

  static boolean validText(String text) {
    if (text == null || text.length() > MAX_TEXT_CHARS) return false;
    boolean visible = false;
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      if (c < 32 && c != '\t' && c != '\n' && c != '\r') return false;
      if (c == '\ufffe' || c == '\uffff' || Character.isLowSurrogate(c)) return false;
      if (!Character.isWhitespace(c) && !Character.isSpaceChar(c)) visible = true;
      if (Character.isHighSurrogate(c)
          && (++i == text.length() || !Character.isLowSurrogate(text.charAt(i)))) return false;
    }
    return visible;
  }

  private static IllegalStateException invalid() {
    return new IllegalStateException("Invalid timeline data");
  }
}
