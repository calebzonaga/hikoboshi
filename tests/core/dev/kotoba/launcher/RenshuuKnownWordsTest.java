package dev.kotoba.launcher;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

public final class RenshuuKnownWordsTest {
  public static void main(String[] args) {
    equal(RenshuuKnownWords.keyAtMastery("生物", "せいぶつ", 95, 90), "生物|せいぶつ");
    equal(RenshuuKnownWords.keyAtMastery("生物", "なまもの", 100, 90), "生物|なまもの");
    equal(RenshuuKnownWords.keyAtMastery("生物", "なまもの", 89, 90), null);
    equal(RenshuuKnownWords.keyAtMastery("", "ありがとう", 90, 90), "ありがとう|ありがとう");
    equal(RenshuuKnownWords.keyAtMastery(null, "ゲーム", 90, 90), "ゲーム|ゲーム");
    equal(RenshuuKnownWords.keyAtMastery("学校", "がっこう", null, 90), null);
    equal(RenshuuKnownWords.keyAtMastery("学|校", "がっこう", 100, 90), null);
    equal(RenshuuKnownWords.keyAtMastery("学校", "", 100, 90), null);
    equal(RenshuuKnownWords.keyAtMastery("学校", "がっこう", 101, 90), null);
    Set<String> before = new LinkedHashSet<>(Collections.singleton("学校|がっこう"));
    Set<String> preview = new LinkedHashSet<>();
    preview.add("学校|がっこう");
    preview.add("生物|せいぶつ");
    Set<String> merged = RenshuuKnownWords.merge(before, preview);
    if (merged.size() != 2 || before.size() != 1 || !merged.contains("生物|せいぶつ"))
      throw new AssertionError("Additive merge contract");
    if (RenshuuKnownWords.mergeWithinLimit(before, preview, 1) != null
        || !RenshuuKnownWords.mergeWithinLimit(before, preview, 2).equals(merged)
        || !RenshuuKnownWords.mergeWithinLimit(before, before, 1).equals(before))
      throw new AssertionError("Capacity must reject the entire over-limit union");
    Set<String> exampleInput = new LinkedHashSet<>(java.util.Arrays.asList(
        "学校|がっこう", "生物|せいぶつ", "生物|なまもの", "読\u202eむ|よむ",
        "荒い|あらい\u2028", "青|あお", "花|はな"));
    equal(RenshuuKnownWords.newExamples(java.util.Set.of("学校|がっこう"), exampleInput),
        java.util.List.of("生物（せいぶつ）", "生物（なまもの）", "青（あお）"));
    equal(RenshuuKnownWords.newExamples(exampleInput, exampleInput), java.util.List.of());
    equal(RenshuuKnownWords.newExamples(java.util.Set.of(), java.util.Set.of(
        "あ".repeat(25) + "|あ")), java.util.List.of());
    System.out.println("RenshuuKnownWordsTest passed");
  }

  private static void equal(Object actual, Object expected) {
    if (!java.util.Objects.equals(actual, expected))
      throw new AssertionError("Expected " + expected + ", got " + actual);
  }
}
