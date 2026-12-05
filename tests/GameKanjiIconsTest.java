package dev.kotoba.launcher;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;

public final class GameKanjiIconsTest {
  public static void main(String[] args) {
    check(GameKanjiIcons.assign(Collections.emptyList()).isEmpty(), "no games");
    check(GameKanjiIcons.assign(Arrays.asList(null, "")).isEmpty(), "no malformed packages");
    String first = "dev.fixture.an", second = "dev.fixture.c0";
    check(first.hashCode() == second.hashCode(), "collision fixture");
    Map<String, String> collision = GameKanjiIcons.assign(List.of(second, first, first, second));
    check(collision.size() == 2, "multiple launcher activities share one package assignment");
    check(collision.equals(GameKanjiIcons.assign(List.of(first, second))), "collision independent of order");
    check(!collision.get(first).equals(collision.get(second)), "distinct packages with same hash");
    check(!collision.containsKey("dev.fixture.nongame"), "no icon for unlisted package");
    check("別".equals(AppNames.favoriteGlyph("別", "ゲーム", "ゲ")), "existing Home override");

    List<String> games = new ArrayList<>();
    for (int i = 0; i < 350; i++) games.add("dev.fixture.game" + i);
    Map<String, String> original = GameKanjiIcons.assign(games);
    check(original.keySet().equals(new HashSet<>(games)), "large inventory covered");
    check(new HashSet<>(original.values()).size() == games.size(), "large inventory stays distinct");
    for (String glyph : original.values()) {
      check(glyph.codePointCount(0, glyph.length()) == 1
          && Character.UnicodeScript.of(glyph.codePointAt(0)) == Character.UnicodeScript.HAN,
          "one Han character per package");
    }
    for (int i = 0; i < 12; i++) {
      Collections.shuffle(games, new Random(i));
      check(original.equals(GameKanjiIcons.assign(games)), "deterministic scan " + i);
    }

    System.out.println("Game kanji icons: encounter-order independence, duplicate components, hash collisions, 350 distinct glyphs and Home override passed.");
  }

  private static void check(boolean condition, String label) {
    if (!condition) throw new AssertionError(label);
  }
}
