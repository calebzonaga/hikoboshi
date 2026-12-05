package dev.kotoba.launcher;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/** Compact drawer ordering for the same immutable catalog snapshot used by app search. */
final class DrawerCatalogProjection {
  private final int[] order, starts;

  private DrawerCatalogProjection(int[] order, int[] starts) {
    this.order = order;
    this.starts = starts;
  }

  static DrawerCatalogProjection empty() {
    return new DrawerCatalogProjection(new int[0], new int[AppDrawerIndex.SECTION_ORDER.size() + 1]);
  }

  static <T> DrawerCatalogProjection build(List<T> apps, Function<T, String> section,
      Function<T, String> sortKey, Function<T, String> label) {
    int count = AppDrawerIndex.SECTION_ORDER.size();
    List<List<Integer>> groups = new ArrayList<>(count);
    for (int i = 0; i < count; i++) groups.add(new ArrayList<>());

    String[] keys = new String[apps.size()];
    for (int i = 0; i < apps.size(); i++) {
      T app = apps.get(i);
      keys[i] = sortKey.apply(app);
      groups.get(AppDrawerIndex.SECTION_ORDER.indexOf(section.apply(app))).add(i);
    }
    Collator collation = Collator.getInstance(Locale.JAPANESE);
    Comparator<Integer> byReading = Comparator.comparing((Integer index) -> keys[index], collation)
        .thenComparing(index -> label.apply(apps.get(index)), collation);
    int[] starts = new int[count + 1], order = new int[apps.size()];
    int offset = 0;
    for (int i = 0; i < count; i++) {
      starts[i] = offset;
      List<Integer> group = groups.get(i);
      // List.sort preserves catalog order where both comparisons tie.
      group.sort(byReading);
      for (int index : group) order[offset++] = index;
    }
    starts[count] = offset;
    return new DrawerCatalogProjection(order, starts);
  }

  int start(int section) { return starts[section]; }
  int end(int section) { return starts[section + 1]; }
  int catalogIndex(int offset) { return order[offset]; }
}
