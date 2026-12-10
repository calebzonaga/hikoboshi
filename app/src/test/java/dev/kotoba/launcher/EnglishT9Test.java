package dev.kotoba.launcher;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class EnglishT9Test {
  public static void main(String[] args) {
    EnglishT9 index = new EnglishT9(Arrays.asList(
        "goodbye", "Good", "HOME", "good", "gone", "hood", null, "go od", "góod", "", "z"));
    eq(index.predict("4663", 8), "good", "home", "gone", "hood", "goodbye");
    eq(index.predict("466", 2), "goodbye", "good");
    eq(index.predict("4663", 1), "good");
    eq(index.predict("9", 8), "z");
    eq(index.predict("46632", 8), "goodbye");
    eq(index.predict("46639", 8));
    eq(index.predict("4x63", 8));
    eq(index.predict("４６６３", 8));
    eq(index.predict("10", 8));
    eq(index.predict("", 8));
    eq(index.predict(null, 8));
    eq(index.predict("4663", 0));
    eq(new EnglishT9(Collections.emptyList()).predict("2", 2));

    EnglishT9 cap = new EnglishT9(Arrays.asList("ad", "ae", "af", "bd", "be", "bf", "cd", "ce", "cf"));
    eq(cap.predict("23", Integer.MAX_VALUE), "ad", "ae", "af", "bd", "be", "bf", "cd", "ce");
    try {
      cap.predict("23", 1).add("cf");
      throw new AssertionError("prediction unexpectedly mutable");
    } catch (UnsupportedOperationException expected) {
      // No client can change the index's predictions.
    }
    System.out.println("EnglishT9Test passed");
  }

  private static void eq(List<String> result, String... expected) {
    if (!result.equals(Arrays.asList(expected)))
      throw new AssertionError(result + " != " + Arrays.toString(expected));
  }
}
