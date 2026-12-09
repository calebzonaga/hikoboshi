package dev.kotoba.launcher;

import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

public final class RenshuuImportPreviewTest {
  static final String KEY = "fixture-key";
  static final String FIRST = row("生物", "せいぶつ", 95);
  static final String OTHER = row("生物", "なまもの", 91);

  public static void main(String[] args) throws Exception {
    AtomicInteger count = new AtomicInteger();
    Set<String> words = RenshuuImportPreview.load((key, page, cancelled) -> {
      if (!KEY.equals(key) || page != count.incrementAndGet()) throw new AssertionError("request order");
      return data(page, 2, page == 1 ? FIRST : FIRST + "," + OTHER);
    }, KEY, 90, () -> false);
    if (count.get() != 2 || !words.equals(Set.of("生物|せいぶつ", "生物|なまもの")))
      throw new AssertionError("complete duplicate-safe preview");
    if (!RenshuuImportPreview.load((k,p,c) -> data(1, 0, ""), KEY, 90, () -> false).isEmpty())
      throw new AssertionError("empty import");
    fail((k,p,c) -> data(1, 2, FIRST), RenshuuClient.Reason.INVALID_RESPONSE);
    fail((k,p,c) -> data(p, p == 1 ? 2 : 3, FIRST), RenshuuClient.Reason.INVALID_RESPONSE);
    fail((k,p,c) -> p == 1 ? data(1,2,FIRST) : "<not JSON>",
        RenshuuClient.Reason.INVALID_RESPONSE);
    fail((k,p,c) -> {
      if (p == 1) return data(1,2,FIRST);
      throw new RenshuuClient.Failure(RenshuuClient.Reason.RATE_LIMITED, 429);
    }, RenshuuClient.Reason.RATE_LIMITED);
    try {
      RenshuuImportPreview.load((k,p,c) -> { throw new AssertionError("cancel fetched"); },
          KEY,90,() -> true);
      throw new AssertionError("cancel returned preview");
    } catch (RenshuuClient.Failure e) {
      if (e.reason != RenshuuClient.Reason.NETWORK) throw e;
    }
    System.out.println("RenshuuImportPreviewTest passed");
  }

  private static void fail(RenshuuImportPreview.Pages pages, RenshuuClient.Reason problem)
      throws Exception {
    try {
      RenshuuImportPreview.load(pages, KEY, 90, () -> false);
      throw new AssertionError("no full response expected");
    } catch (RenshuuClient.Failure e) {
      if (e.reason != problem) throw e;
    }
  }

  static String row(String writing, String reading, int value) {
    return "{\"kanji_full\":\"" + writing + "\",\"hiragana_full\":\"" + reading
        + "\",\"user_data\":{\"mastery_avg_perc\":" + value + "}}";
  }

  static String data(int p, int t, String rows) {
    return ("{\"contents\":{\"pg\":" + p + ",\"total_pg\":" + t + ",\"terms\":[" + rows + "]}}")
        ;
  }
}
