package dev.kotoba.launcher;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.ToLongFunction;

final class MemoFeedOrder {
  static final String OLDEST_FIRST_PREF = "memoOldestFirst";

  private MemoFeedOrder() {}

  /** Keep storage's exact-timestamp order and leave the undated legacy entry after real posts. */
  static <T> List<T> visible(List<T> newest, boolean oldestFirst, Predicate<T> undated,
      ToLongFunction<T> stamp) {
    if (!oldestFirst || newest.size() < 2) return newest;
    List<T> ordered = new ArrayList<>(newest);
    ordered.sort((left, right) -> {
      boolean l = undated.test(left), r = undated.test(right);
      if (l || r) return Boolean.compare(l, r);
      return Long.compare(stamp.applyAsLong(left), stamp.applyAsLong(right));
    });
    return ordered;
  }
}
