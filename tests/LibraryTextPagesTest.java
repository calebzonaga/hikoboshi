package dev.kotoba.launcher;

import java.util.List;

public final class LibraryTextPagesTest {
  public static void main(String[] args) {
    int limit = LibraryTextPages.LIMIT;
    check(LibraryTextPages.offsets("").equals(List.of(0)), "empty source");
    check(LibraryTextPages.offsets("どんぐり").equals(List.of(0, 4)), "small reading stays on a single page");
    String paragraph = "山".repeat(limit - 90) + "\n" + "森".repeat(limit * 2);
    check(LibraryTextPages.offsets(paragraph).get(1) == limit - 89, "prefer a near-end paragraph seam");
    String supplementary = "山".repeat(limit - 1) + "𠮷" + "川".repeat(limit);
    check(LibraryTextPages.offsets(supplementary).get(1) == limit - 1, "do not split a Japanese astral character");
    for (String text : List.of(paragraph, supplementary)) {
      List<Integer> cuts = LibraryTextPages.offsets(text);
      StringBuilder joined = new StringBuilder();
      for (int i = 1; i < cuts.size(); i++) {
        int size = cuts.get(i) - cuts.get(i - 1);
        check(size > 0 && size <= limit, "bounded visible page");
        joined.append(text, cuts.get(i - 1), cuts.get(i));
      }
      check(joined.toString().equals(text), "no source characters lost");
    }
    System.out.println("EPUB reading pages preserve Japanese characters and paragraph boundaries.");
  }

  private static void check(boolean value, String label) {
    if (!value) throw new AssertionError(label);
  }
}
