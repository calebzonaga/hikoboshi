package dev.kotoba.launcher;

import java.util.List;

final class HorizontalDrawerSelectionTest {
  public static void main(String[] args) {
    var projection = DrawerCatalogProjection.build(List.of("★ One", "★ Two", "か One", "さ One"),
        s -> s.substring(0, 1), s -> s, s -> s);
    check(HorizontalDrawerSelection.step(0, -1, 4) == 0, "left edge does not wrap");
    check(HorizontalDrawerSelection.step(3, 1, 4) == 3, "right edge does not wrap");
    check(HorizontalDrawerSelection.step(0, 1, 0) == -1, "empty catalog");
    check(HorizontalDrawerSelection.step(1, 1, 4) == 2, "move to next group");
    check(HorizontalDrawerSelection.neighbor(projection, 0, 1) == 1, "same group neighbor");
    check(HorizontalDrawerSelection.neighbor(projection, 1, 1) == -1, "star stays isolated");
    check(HorizontalDrawerSelection.neighbor(projection, 2, -1) == -1, "star not shown under kana");
    check(HorizontalDrawerSelection.section(projection, 2) == AppDrawerIndex.SECTION_ORDER.indexOf("か"),
        "empty groups skipped");
    check(HorizontalDrawerSelection.section(projection, -1) == -1, "invalid offset");
    check(!HorizontalDrawerSelection.horizontalDrag(5, 0, 10)
        && !HorizontalDrawerSelection.horizontalDrag(14, 12, 10)
        && HorizontalDrawerSelection.horizontalDrag(-20, 3, 10), "directional slop");
    check(HorizontalDrawerSelection.previewDepth(287) == 1
        && HorizontalDrawerSelection.reelWidth(1) == 200
        && HorizontalDrawerSelection.previewDepth(288) == 2
        && HorizontalDrawerSelection.reelWidth(2) == 320, "slim centered reel at both widths");
    check(HorizontalDrawerSelection.neighbor(projection, 0, 2) == -1,
        "second preview cannot leak out of its group");
    check(HorizontalDrawerSelection.verticalLabel("カメラ", 7).equals("カ\nメ\nラ"),
        "Japanese text actually runs top to bottom");
    check(HorizontalDrawerSelection.verticalLabel("「ゲーム」", 7).equals("﹁\nゲ\n︱\nム\n﹂"),
        "vertical punctuation and prolonged sound mark");
    check(HorizontalDrawerSelection.verticalLabel("カ\u3099イド", 2).equals("カ\u3099\n︙"),
        "keep the voiced grapheme together and truncate at a safe row boundary");
    check(HorizontalDrawerSelection.verticalLabel("　 A B  ", 2).equals("A\nB"),
        "spaces do not consume an already narrow sign");
    System.out.println("HorizontalDrawerSelectionTest passed");
  }

  private static void check(boolean passed, String message) {
    if (!passed) throw new AssertionError(message);
  }
}
