package dev.kotoba.launcher;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;

public final class DictionarySpellingTest {
  private static final Runnable RUN = () -> {};

  public static void main(String[] args) {
    if (args.length == 2 && args[0].equals("--variants")) {
      edits(DictionarySpelling.normalize(args[1]).trim()).forEach(
          (variant, cost) -> System.out.println(variant + "\t" + cost));
      return;
    }
    equal("\"resume*\"", DictionarySpelling.englishFtsTerms(DictionarySpelling.normalize("résumé")), "English FTS accent and ASCII control");
    equal("\"resume*\"", DictionarySpelling.englishFtsTerms(DictionarySpelling.normalize("resume")), "English FTS accent and ASCII control");
    equal("\"jalapeno*\"", DictionarySpelling.englishFtsTerms(DictionarySpelling.normalize("jalapeño")), "English FTS accent and ASCII control");
    equal("\"cafe*\" \"au*\" \"lait*\"", DictionarySpelling.englishFtsTerms(DictionarySpelling.normalize("café au lait")), "English FTS accent and ASCII control");
    equal("\"cafe*\" \"au*\" \"lait*\"", DictionarySpelling.englishFtsTerms(DictionarySpelling.normalize("café au lait")), "English FTS accent and ASCII control");
    equal("\"c*\" \"17*\"", DictionarySpelling.englishFtsTerms(DictionarySpelling.normalize("C++17")), "English FTS accent and ASCII control");
    equal("\"e*\" \"mail*\"", DictionarySpelling.englishFtsTerms(DictionarySpelling.normalize("e-mail")), "English FTS accent and ASCII control");
    equal("", DictionarySpelling.englishFtsTerms(DictionarySpelling.normalize("")), "English FTS accent and ASCII control");
    equal(0, edits("dicitonary").get("dictionary"), "adjacent swap");
    equal(2, edits("dictionay").get("dictionary"), "insert missing letter");
    equal(1, edits("rrestaurant").get("restaurant"), "remove accidental repeat");
    equal(2, edits("housr").get("house"), "substitute final letter");
    equal(2, edits("xouse").get("house"), "substitute first letter");
    equal(2, edits("ousr").get("ouser"), "edit can occur near either end");
    equal(1, edits("りんんご").get("りんご"), "kana repeated insertion");
    equal(2, edits("ひらがあ").get("ひらがな"), "kana substitution");
    equal(0, edits("こにんちは").get("こんにちは"), "kana swap");
    equal("しんかんんせん", DictionarySpelling.normalize("ｼﾝｶﾝﾝｾﾝ"), "kana width and script normalization");
    equal("いすゞ", DictionarySpelling.normalize("イスヾ"), "voiced Katakana iteration");
    equal("いすゝ", DictionarySpelling.normalize("イスヽ"), "unvoiced Katakana iteration");
    equal("こゝろ", DictionarySpelling.normalize("コヽロ"), "iteration within a word");
    equal("いすゞ", DictionarySpelling.normalize("いすゞ"), "Hiragana form unchanged");
    for (String mark : List.of("ヽ", "ヾ", "ゝ", "ゞ"))
      equal(mark, DictionarySpelling.normalize(mark), "Standalone symbol identity");
    equal("コヽロ", DictionarySpelling.display("ココロ", "こゝろ"),
        "Katakana spelling display preserves script for the mark");
    equal("dicitonary", DictionarySpelling.normalize("　Ｄｉｃｉｔｏｎａｒｙ　").trim(),
        "English width normalization with full-width spacing");
    equal("シンカンセン", DictionarySpelling.display("ｼﾝｶﾝﾝｾﾝ", "しんかんせん"),
        "Katakana input keeps Katakana suggestion display");
    equal("しんかんせん", DictionarySpelling.display("しんかんんせん", "しんかんせん"),
        "Hiragana input keeps Hiragana display");
    for (String unsupported : List.of("ねこ", "cat", "hhhh", "っっっっ", "dog cat", "dictionary？",
        "漢字がまじる", "aかなかな", "keyboard-and-mouse", "aaaaaaaaaaaaaaaaa"))
      check(edits(unsupported).isEmpty(), "Refuse out-of-scope miss: " + unsupported);

    List<DictionarySpelling.Hit> hits = new ArrayList<>();
    hits.add(new DictionarySpelling.Hit("house", 0, 120));
    hits.add(new DictionarySpelling.Hit("house", 0, 2));
    hits.add(new DictionarySpelling.Hit("housr", 0, 1000)); // original is not a correction
    hits.add(new DictionarySpelling.Hit("cat", 0, 1000)); // not one edit
    hits.add(new DictionarySpelling.Hit("hous", 0, 0)); // no indexed entry
    hits.add(new DictionarySpelling.Hit("houser", 0, 58));
    hits.add(new DictionarySpelling.Hit("houso", 0, 45));
    hits.add(new DictionarySpelling.Hit("housa", 0, 20));
    equal(List.of("house", "houser", "houso"), DictionarySpelling.rank(edits("housr"), hits),
        "Only actual hits, stable ordering, capped at three, deduplicated");
    check(!DictionarySpelling.shouldCheck(false, "housr"), "Ordinary results always win");
    check(DictionarySpelling.shouldCheck(true, "housr"), "Try only eligible misses");
    check(edits("dicitonary").size() < 600 && edits("しんかんんせん").size() < 1400,
        "Bounded single-edit enumerations");
    check(DictionarySpelling.canPublish(8, 8, true, "word", " word "), "Publish the current result");
    check(!DictionarySpelling.canPublish(8, 9, true, "word", "word"), "Superseded generation");
    check(!DictionarySpelling.canPublish(8, 8, false, "word", "word"), "Detached results");
    check(!DictionarySpelling.canPublish(8, 8, true, "word", "work"), "Edited query");
    int[] progress = {0};
    try {
      DictionarySpelling.candidates("dicitonary", () -> {
        if (++progress[0] == 2) throw new CancellationException();
      });
      throw new AssertionError("Cancellation did not stop candidate construction");
    } catch (CancellationException expected) {
      check(progress[0] == 2, "Cancel before probe batches begin");
    }
    System.out.println("Dictionary spelling: one-edit operations, script gating, ranking and stale/cancelled results passed");
  }

  private static Map<String, Integer> edits(String input) { return DictionarySpelling.candidates(input, RUN); }

  private static void equal(Object expected, Object actual, String label) {
    check(expected.equals(actual), label + " (expected " + expected + ", got " + actual + ")");
  }

  private static void check(boolean result, String label) {
    if (!result) throw new AssertionError(label);
  }
}
