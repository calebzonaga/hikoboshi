package dev.kotoba.launcher;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

public final class UiSoundLaneTest {
  public static void main(String[] args) {
    ArrayDeque<Runnable> queue = new ArrayDeque<>();
    List<String> events = new ArrayList<>();
    UiSoundLane lane = new UiSoundLane(queue::addLast, () -> {
      events.add("init");
      return new UiSoundLane.Engine() {
        public boolean play(String name, float volume) {
          events.add(name);
          return volume > 0f;
        }
        public void close() { events.add("close"); }
      };
    }, e -> { throw new AssertionError(e); });
    lane.play("first", 1f, null);
    lane.play("another", 1f, null);
    check(events.isEmpty() && lane.requested(), "Input thread must not initialize or play audio");
    run(queue);
    check(events.equals(List.of("init", "first", "another")), "Preserve order of cues");

    lane.play("stale sound", 1f, () -> events.add("stale error"));
    lane.release();
    lane.play("next session", 1f, null);
    run(queue);
    check(events.equals(List.of("init", "first", "another", "close", "init", "next session")),
        "Mute/stop must invalidate queued old sound before the next session");

    lane.play("preview", 0f, () -> events.add("preview error"));
    run(queue);
    check(events.subList(events.size() - 2, events.size()).equals(List.of("preview", "preview error")),
        "Failure remains observable for explicit preview");
    lane.release();
    lane.release();
    run(queue);
    check(!lane.requested() && events.get(events.size() - 1).equals("close"),
        "Release once, on per-session worker");
    System.out.println("Audio initialization, cue playback, fallback, and teardown are off input; order and mute preserved.");
  }

  private static void run(ArrayDeque<Runnable> queue) {
    while (!queue.isEmpty()) queue.removeFirst().run();
  }

  private static void check(boolean ok, String message) {
    if (!ok) throw new AssertionError(message);
  }
}
