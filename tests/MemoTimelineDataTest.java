package dev.kotoba.launcher;

import dev.kotoba.launcher.MemoTimelineData.Record;

import java.util.List;
import static dev.kotoba.launcher.MemoTimelineData.*;

public final class MemoTimelineDataTest {
  private static final class FileModel implements Persistence {
    Record durable, inMemory;
    boolean fail;
    int writes;

    FileModel(Record record) {
      durable = inMemory = record;
    }

    @Override public Record load() { return inMemory; }
    @Override public boolean save(Record record) {
      writes++;
      inMemory = record; // Android can expose in-memory changes even when commit reports false.
      if (fail) return false;
      durable = record;
      return true;
    }

    void restart() { inMemory = durable; }
  }

  public static void main(String[] args) {
    String old = "fixture memo 🚄\n" + "長".repeat(250_000);
    FileModel disk = new FileModel(new Record(null, old));
    MemoTimelineData timeline = new MemoTimelineData(disk);
    disk.fail = true;
    require(timeline.posts().size() == 1 && disk.writes == 0,
        "legacy note still loads without requiring a write");
    require(disk.durable.timeline == null && disk.durable.note.equals(old), "no old data discarded");
    disk.restart();
    disk.fail = false;
    List<Post> imported = timeline.posts();
    require(imported.size() == 1 && imported.get(0).imported && imported.get(0).postedAtMillis == 0
        && imported.get(0).text.equals(old), "exact original, no fabricated time");
    require(disk.durable.timeline == null && disk.durable.note.equals(old), "one canonical copy");
    int writes = disk.writes;
    disk.restart();
    require(timeline.posts().size() == 1 && disk.writes == writes, "reload stays read-only");
    require(canPost("新しいメモ", false) && !canPost("新しいメモ", true)
        && !canPost("　\t", false), "Post depends on draft and ongoing writes");

    Post first = timeline.add("fixture ~r\r\n一 🚄\t", 12);
    Post second = timeline.add("fixture two", 12);
    Post older = timeline.add("fixture three", 8);
    disk.restart();
    List<Post> replay = timeline.posts();
    require(ids(replay).equals(List.of(second.id, first.id, older.id, imported.get(0).id)), "stable ties");
    require(replay.get(1).text.equals(first.text) && !disk.durable.timeline.contains("\r"),
        "literal escape, CRLF, Japanese, tab, and surrogate pair round trip");
    Post undone = timeline.delete(first.id);
    require(undone.id.equals(first.id) && timeline.delete(first.id) == null && timeline.reinstate(undone),
        "one-shot Undo");
    require(!timeline.reinstate(undone) && ids(timeline.posts()).equals(ids(replay)), "no repeat or order change");
    Post removedLegacy = timeline.delete(imported.get(0).id);
    disk.restart();
    require(disk.durable.note == null && timeline.posts().size() == 3, "deleted migration must not return");
    require(timeline.reinstate(removedLegacy) && disk.durable.note.equals(old), "legacy Undo exact");

    Record current = disk.durable;
    Record archived = backupRecord(current);
    require(postCount(archived) == 4 && archived.timeline.equals(current.timeline)
        && archived.note.equals(old), "new backup complete");
    require(restoreRecord(current, new Record(null, null), false) == current, "legacy archive missing Memo");
    Record merge = restoreRecord(current, new Record(null, "replacement fixture mem"), true);
    require(postCount(merge) == 4 && merge.note.equals("replacement fixture mem"),
        "legacy restore replaces only imported slot");
    Record clearLegacy = restoreRecord(current, new Record(null, ""), true);
    require(clearLegacy.note == null && postCount(clearLegacy) == 3, "legacy empty note leaves authored entries");
    Record empty = backupRecord(new Record(null, null));
    require(postCount(restoreRecord(current, empty, false)) == 0, "explicit new empty backup replaces timeline");
    throwsType(IllegalStateException.class, () -> postCount(new Record(archived.timeline, null)));
    throwsType(IllegalStateException.class, () -> postCount(new Record("M1\n1\t0\ntruncated", null)));
    throwsType(IllegalStateException.class, () -> postCount(new Record("X".repeat(900_000), null)));

    FileModel staleMarker = new FileModel(new Record(archived.timeline, null));
    MemoTimelineData live = new MemoTimelineData(staleMarker);
    require(live.posts().size() == 3 && staleMarker.writes == 0, "stale redundant marker is recoverable");
    Post next = live.add("new memo after a stale marker", 15);
    staleMarker.restart();
    require(live.posts().get(0).id.equals(next.id) && live.posts().size() == 4
        && postCount(staleMarker.durable) == 4, "successful post preserves other rows and normalizes marker");
    FileModel unreadable = new FileModel(new Record("M1\n1\t0\ntruncated", old));
    MemoTimelineData invalidTimeline = new MemoTimelineData(unreadable);
    throwsType(IllegalStateException.class, () -> invalidTimeline.add("draft remains intact", 15));
    require(unreadable.writes == 0 && unreadable.durable.note.equals(old), "real corruption is never overwritten");

    for (String invalid : new String[] {"", " \t\n", "　", "\u0000", "\ud800", "a".repeat(MAX_TEXT_CHARS + 1)})
      throwsType(IllegalArgumentException.class, () -> timeline.add(invalid, 0));
    throwsType(IllegalArgumentException.class, () -> timeline.add("invalid clock fixture", Long.MAX_VALUE));
    MemoTimelineData cap = new MemoTimelineData(new FileModel(new Record(null, null)));
    for (int i = 0; i < MAX_POSTS; i++) cap.add("fixture " + i, 0);
    throwsType(IllegalArgumentException.class, () -> cap.add("at capacity", 0));
    require(cap.posts().size() == MAX_POSTS, "capacity never silently drops old posts");
    System.out.println("Memo timeline migration, order, caps, durable delete/undo and backup compatibility passed.");
  }

  private static List<String> ids(List<Post> posts) { return posts.stream().map(p -> p.id).toList(); }

  private static void throwsType(Class<? extends RuntimeException> type, Runnable action) {
    try {
      action.run();
    } catch (RuntimeException expected) {
      if (type.isInstance(expected)) return;
      throw new AssertionError("Unexpected failure type", expected);
    }
    throw new AssertionError("Expected failed mutation");
  }

  private static void require(boolean result, String detail) {
    if (!result) throw new AssertionError(detail);
  }
}
