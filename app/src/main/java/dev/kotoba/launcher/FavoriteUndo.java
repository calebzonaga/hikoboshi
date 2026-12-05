package dev.kotoba.launcher;

import java.util.ArrayList;
import java.util.List;

/** Captures one removal; reinsertion never shuffles the current shortcuts. */
final class FavoriteUndo {
  private final List<String> prior;
  final String key;
  private final int slot;

  FavoriteUndo(List<String> prior, String key) {
    this.prior = new ArrayList<>(prior);
    this.key = key;
    slot = prior.indexOf(key);
  }

  boolean captured() { return slot >= 0; }

  List<String> restore(List<String> current) {
    ArrayList<String> restored = new ArrayList<>(current);
    if (slot < 0 || current.contains(key)) return restored;
    int before = -1, after = -1, beforeDistance = Integer.MAX_VALUE, afterDistance = Integer.MAX_VALUE;
    for (int i = slot - 1; i >= 0; i--) {
      before = current.indexOf(prior.get(i));
      if (before >= 0) {
        beforeDistance = slot - i;
        break;
      }
    }
    for (int i = slot + 1; i < prior.size(); i++) {
      after = current.indexOf(prior.get(i));
      if (after >= 0) {
        afterDistance = i - slot;
        break;
      }
    }
    int insert = Math.min(slot, current.size());
    if (before >= 0 && after > before) insert = Math.max(before + 1, Math.min(insert, after));
    else if (before >= 0 && after >= 0) {
      // If the anchors crossed, honor the nearer former neighbor, and never move either.
      insert = beforeDistance < afterDistance ? before + 1
          : afterDistance < beforeDistance ? after
          : Math.abs(insert - (before + 1)) < Math.abs(insert - after) ? before + 1 : after;
    } else if (before >= 0) insert = before + 1;
    else if (after >= 0) insert = after;
    restored.add(insert, key);
    return restored;
  }
}
