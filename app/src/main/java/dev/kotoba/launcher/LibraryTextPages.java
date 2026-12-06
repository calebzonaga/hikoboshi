package dev.kotoba.launcher;

import java.util.ArrayList;
import java.util.List;

/** Bounded reading layouts; chapter text is never cropped or rewritten. */
final class LibraryTextPages {
  static final int LIMIT = 16_000;

  private LibraryTextPages() {}

  static List<Integer> offsets(String source) {
    List<Integer> pages = new ArrayList<>();
    pages.add(0);
    int start = 0;
    while (start < source.length()) {
      int end = Math.min(start + LIMIT, source.length());
      if (end < source.length()) {
        int paragraph = source.lastIndexOf('\n', end - 1);
        if (paragraph >= start + LIMIT * 3 / 4) end = paragraph + 1;
        else if (Character.isHighSurrogate(source.charAt(end - 1))
            && Character.isLowSurrogate(source.charAt(end))) end--;
      }
      pages.add(end);
      start = end;
    }
    return pages;
  }
}
