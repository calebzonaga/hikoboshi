package dev.kotoba.launcher;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;

final class ExactAppSearchIndexTest {
  private record Entry(String label, String english, String partial) {}
  public static void main(String[] args) {
    List<Entry> entries = new ArrayList<>();
    for (int i = 0; i < 998; i++) entries.add(new Entry("other" + i, "english" + i, "match"));
    Entry late = new Entry("match", "match", "match");
    entries.add(late);
    entries.add(new Entry("last", "different", "match"));
    ExactAppSearchIndex<Entry> index = new ExactAppSearchIndex<>(entries, Entry::label, Entry::english);
    AtomicInteger beforeExact = new AtomicInteger(), afterExact = new AtomicInteger(), partial = new AtomicInteger();
    Predicate<Entry> exact = e -> hasName(e, "match");
    List<Entry> old = AppSearchOrder.matches(entries, e -> {
      beforeExact.incrementAndGet(); return exact.test(e);
    }, e -> true, 12);
    List<Entry> updated = index.matches(entries, "match", e -> {
      afterExact.incrementAndGet(); return exact.test(e);
    }, e -> { partial.incrementAndGet(); return true; }, 12);
    check(old.equals(updated) && updated.get(0) == late, "prioritize even the penultimate exact match");
    check(beforeExact.get() == 1000 && afterExact.get() == 11 && partial.get() == 11,
        "one exact + eleven partials only need eleven scanned candidates");
    check(index.singleExact("match") == late, "same localized/English alias counts once");
    check(index.singleExact("different") == entries.get(999), "other-language alias works");
    check(index.singleExact("absent") == null, "missing names do not launch");

    Random rng = new Random(2718L);
    for (int trial = 0; trial < 200; trial++) {
      entries.clear();
      for (int i = 0; i < 30; i++)
        entries.add(new Entry("a" + rng.nextInt(11), "a" + rng.nextInt(11), "b" + rng.nextInt(5)));
      String query = "a" + rng.nextInt(14);
      String contains = "b" + rng.nextInt(6);
      int limit = rng.nextInt(17);
      ExactAppSearchIndex<Entry> sample = new ExactAppSearchIndex<>(entries, Entry::label, Entry::english);
      Predicate<Entry> matchName = e -> hasName(e, query);
      Predicate<Entry> matchPartial = e -> e.partial.contains(contains);
      check(sample.matches(entries, query, matchName, matchPartial, limit)
              .equals(AppSearchOrder.matches(entries, matchName, matchPartial, limit)),
          "preserves exact order, partial order, dedup, and result cap");
      check(sample.singleExact(query) == AppSearchOrder.singleExact(entries, matchName),
          "preserves unique-only launch including ambiguous aliases");
    }
    System.out.println("ExactAppSearchIndexTest: 1000 → 11 scanned candidates, 200 randomized parity catalogs");
  }

  private static boolean hasName(Entry e, String query) {
    return e.label.equals(query) || e.english.equals(query);
  }

  private static void check(boolean value, String label) {
    if (!value) throw new AssertionError(label);
  }
}
