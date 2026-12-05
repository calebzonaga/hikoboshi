package dev.kotoba.launcher;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;

/** Immutable exact-name aliases in the catalog's display order. Construct off the UI thread. */
final class ExactAppSearchIndex<T> {
  private final Map<String, List<T>> byName = new HashMap<>();

  ExactAppSearchIndex(List<T> entries, Function<T, String> label, Function<T, String> english) {
    for (T entry : entries) {
      String primary = label.apply(entry), secondary = english.apply(entry);
      put(primary, entry);
      if (!primary.equals(secondary)) put(secondary, entry);
    }
  }

  private void put(String key, T entry) {
    if (key.isEmpty()) return;
    List<T> found = byName.get(key);
    if (found == null) {
      byName.put(key, Collections.singletonList(entry));
    } else if (found.size() == 1) {
      List<T> multiple = new ArrayList<>(4);
      multiple.add(found.get(0));
      multiple.add(entry);
      byName.put(key, multiple);
    } else found.add(entry);
  }

  T singleExact(String key) {
    List<T> exact = byName.get(key);
    return exact != null && exact.size() == 1 ? exact.get(0) : null;
  }

  List<T> matches(List<T> entries, String key, Predicate<T> isExact, Predicate<T> partial, int limit) {
    if (limit <= 0) return Collections.emptyList();
    List<T> exact = byName.get(key);
    List<T> matches = new ArrayList<>(Math.min(entries.size(), limit));
    if (exact != null) {
      matches.addAll(exact.subList(0, Math.min(exact.size(), limit)));
      if (matches.size() == limit) return matches;
    }
    for (T entry : entries) {
      if ((exact == null || !isExact.test(entry)) && partial.test(entry)) {
        matches.add(entry);
        if (matches.size() == limit) break;
      }
    }
    return matches;
  }
}
