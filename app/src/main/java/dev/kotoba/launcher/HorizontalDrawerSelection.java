package dev.kotoba.launcher;

import java.text.BreakIterator;
import java.util.Locale;

/** Cursor over the indexed catalog without duplicating its sort order or app objects. */
final class HorizontalDrawerSelection {
  private HorizontalDrawerSelection() {}

  static int step(int current, int direction, int count) {
    return count == 0 ? -1 : Math.max(0, Math.min(count - 1, current + Integer.signum(direction)));
  }

  static int section(DrawerCatalogProjection projection, int offset) {
    for (int i = 0; i < AppDrawerIndex.SECTION_ORDER.size(); i++)
      if (offset >= projection.start(i) && offset < projection.end(i)) return i;
    return -1;
  }

  static int neighbor(DrawerCatalogProjection projection, int offset, int direction) {
    int section = section(projection, offset);
    if (section < 0) return -1;
    int neighbor = offset + direction;
    return neighbor >= projection.start(section) && neighbor < projection.end(section) ? neighbor : -1;
  }

  static int previewDepth(int availableForCardsDp) {
    // Five 48dp targets plus gaps need more room than a narrow split view has.
    return availableForCardsDp < 288 ? 1 : 2;
  }

  static int reelWidth(int previewDepth) { return previewDepth <= 1 ? 200 : 320; }

  static String verticalLabel(String title, int cells) {
    if (title.isEmpty() || cells <= 0) return "";
    BreakIterator graphemes = BreakIterator.getCharacterInstance(Locale.JAPANESE);
    graphemes.setText(title);
    StringBuilder result = new StringBuilder();
    int shown = 0, last = 0;
    for (int start = graphemes.first(), end = graphemes.next(); end != BreakIterator.DONE;
        start = end, end = graphemes.next()) {
      int cp = title.codePointAt(start);
      if (Character.isWhitespace(cp) || Character.isSpaceChar(cp)) continue;
      if (shown == cells) {
        result.setLength(last);
        result.append('︙');
        break;
      }
      if (shown++ > 0) result.append('\n');
      last = result.length();
      if (end - start == 1) {
        switch (cp) {
          case 'ー': result.append('︱'); break;
          case '「': result.append('﹁'); break;
          case '」': result.append('﹂'); break;
          default: result.append(title, start, end); break;
        }
      } else result.append(title, start, end);
    }
    return result.toString();
  }

  static boolean horizontalDrag(float dx, float dy, int threshold) {
    return Math.abs(dx) >= threshold && Math.abs(dx) > Math.abs(dy) * 1.4f;
  }
}
