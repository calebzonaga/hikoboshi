package dev.kotoba.launcher;

import java.net.URI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class RenshuuContractTest {
  public static void main(String[] args) {
    exactMatches();
    distinctIds();
    conservativeReading();
    defensiveInputs();
    endpoints();
    System.out.println("Renshuu contract: exact orthography, kana equivalence, ambiguity, defensive IDs and HTTPS paths passed.");
  }

  private static void exactMatches() {
    RenshuuContract.Candidate candidate = candidate(42, "曇る", "くもる", "曇゙る", "くもる");
    expect(RenshuuContract.Status.UNIQUE, 42, "曇る", "クモル", candidate);
    expect(RenshuuContract.Status.UNIQUE, 42, "くもる", "くもる", candidate);
    expect(RenshuuContract.Status.NOT_FOUND, 0, "曇", "くもる", candidate);
    expect(RenshuuContract.Status.NOT_FOUND, 0, "曇る ", "くもる", candidate);
    expect(RenshuuContract.Status.NOT_FOUND, 0, "曇る", "くもり", candidate);
    expect(RenshuuContract.Status.UNIQUE, 7, "ガラス", "がらす", candidate(7, "カ\u3099ラス", "がらす"));
    expect(RenshuuContract.Status.NOT_FOUND, 0, "ｶﾞﾗｽ", "がらす", candidate(7, "ガラス", "がらす"));
    expect(RenshuuContract.Status.NOT_FOUND, 0, "Ａ", "あ", candidate(7, "A", "あ"));
    expect(RenshuuContract.Status.NOT_FOUND, 0, "a", "あ", candidate(7, "A", "あ"));
    expect(RenshuuContract.Status.NOT_FOUND, 0, "櫻", "さくら", candidate(7, "桜", "さくら"));
    expect(RenshuuContract.Status.UNIQUE, 7, "𠮟る", "しかる", candidate(7, "𠮟る", "しかる"));
  }

  private static void distinctIds() {
    RenshuuContract.Candidate exact = candidate(50, "林檎", "りんご");
    expect(RenshuuContract.Status.UNIQUE, 50, "林檎", "りんご", exact, exact, exact);
    expect(RenshuuContract.Status.UNIQUE, 50, "林檎", "りんご",
        candidate(51, "林檎", "りんこ"), exact, candidate(50, "リンゴ", "リンゴ", "林檎"));
    expect(RenshuuContract.Status.AMBIGUOUS, 0, "林檎", "りんご",
        exact, candidate(51, "リンゴ", "リンゴ", "林檎"));
    expect(RenshuuContract.Status.AMBIGUOUS, 0, "林檎", "りんご",
        candidate(51, "リンゴ", "リンゴ", "林檎"), exact);
  }

  private static void conservativeReading() {
    RenshuuContract.Candidate kana = candidate(12, "急行", "きゅうこう");
    expect(RenshuuContract.Status.UNIQUE, 12, "急行", "ｷｭｳｺｳ", kana);
    expect(RenshuuContract.Status.NOT_FOUND, 0, "急行", "きゆうこう", kana);
    expect(RenshuuContract.Status.NOT_FOUND, 0, "急行", "きゅうこー", kana);
    expect(RenshuuContract.Status.NOT_FOUND, 0, "急行", "きゅう こう", kana);
    expect(RenshuuContract.Status.NOT_FOUND, 0, "急行", "きゅう\u3000こう", kana);
    expect(RenshuuContract.Status.NOT_FOUND, 0, "急行", "きゅこう", kana);
    expect(RenshuuContract.Status.NOT_FOUND, 0, "急行", "きゅうこう。", kana);
    expect(RenshuuContract.Status.UNIQUE, 18, "学校", "ｶﾞｯｺｳ", candidate(18, "学校", "カ\u3099ッコウ"));
    expect(RenshuuContract.Status.NOT_FOUND, 0, "学校", "かっこう", candidate(18, "学校", "がっこう"));
    expect(RenshuuContract.Status.NOT_FOUND, 0, "ひらがな", "hiragana", candidate(18, "ひらがな", "hiragana"));
  }

  private static void defensiveInputs() {
    RenshuuContract.Candidate valid = candidate(1, "雪", "ゆき");
    expect(RenshuuContract.Status.NOT_FOUND, 0, "雪", null, valid);
    expect(RenshuuContract.Status.NOT_FOUND, 0, "雪", "", valid);
    expect(RenshuuContract.Status.NOT_FOUND, 0, null, "ゆき", valid);
    expect(RenshuuContract.Status.NOT_FOUND, 0, "雪", "ゆき", candidate(0, "雪", "ゆき"),
        candidate(-1, "雪", "ゆき"), candidate(3, "雪", null), null);
    expect(RenshuuContract.Status.UNIQUE, 1, "雪", "ゆき", candidate(4, null, "ゆき", ""), null, valid);
    expect(RenshuuContract.Status.NOT_FOUND, 0, "雪\r\n", "ゆき", valid);
    expect(RenshuuContract.Status.NOT_FOUND, 0, "雪", "ゆき", candidate(1, "雪\uD800", "ゆき"));
    ArrayList<String> alternate = new ArrayList<>(List.of("雪"));
    RenshuuContract.Candidate stable = new RenshuuContract.Candidate(6, null, alternate, "ゆき");
    alternate.clear();
    expect(RenshuuContract.Status.UNIQUE, 6, "雪", "ゆき", stable);
  }

  private static void endpoints() {
    fixed(RenshuuContract.listsUri(), "/v1/lists", null);
    fixed(RenshuuContract.schedulesUri(), "/v1/schedule", null);
    fixed(RenshuuContract.searchUri("カ\u3099 &x=+#/*?", 2), "/v1/word/search",
        "value=%E3%82%AC%20%26x%3D%2B%23%2F%2A%3F&pg=2");
    fixed(RenshuuContract.searchUri("𠮟る", 1), "/v1/word/search", "value=%F0%A0%AE%9F%E3%82%8B&pg=1");
    using(RenshuuContract.Kind.LIST, "list_id");
    using(RenshuuContract.Kind.SCHEDULE, "sched_id");
    rejects(() -> RenshuuContract.searchUri("水", 0));
    rejects(() -> RenshuuContract.searchUri("水", -1));
    rejects(() -> RenshuuContract.searchUri("\u3000", 1));
    rejects(() -> RenshuuContract.searchUri("\uD800", 1));
    rejects(() -> RenshuuContract.searchUri("水\n木", 1));
    rejects(() -> RenshuuContract.searchUri(null, 1));
    rejects(() -> new RenshuuContract.Destination(RenshuuContract.Kind.LIST, 0));
    rejects(() -> new RenshuuContract.Destination(RenshuuContract.Kind.SCHEDULE, -1));
    rejects(() -> RenshuuContract.exportUri(-5, new RenshuuContract.Destination(RenshuuContract.Kind.LIST, 1)));
  }

  private static void using(RenshuuContract.Kind kind, String param) {
    fixed(RenshuuContract.exportUri(Long.MAX_VALUE, new RenshuuContract.Destination(kind, 47)),
        "/v1/word/9223372036854775807", param + "=47");
  }

  private static RenshuuContract.Candidate candidate(long id, String spelling, String reading,
      String... alternate) {
    return new RenshuuContract.Candidate(id, spelling, Arrays.asList(alternate), reading);
  }

  private static void expect(RenshuuContract.Status status, long id, String spelling, String reading,
      RenshuuContract.Candidate... candidates) {
    RenshuuContract.Match m = RenshuuContract.match(spelling, reading, Arrays.asList(candidates));
    if (m.status != status || m.wordId != id)
      throw new AssertionError("Expected " + status + "/" + id + " for " + spelling + "/" + reading
          + " but got " + m.status + "/" + m.wordId);
  }

  private static void fixed(URI uri, String expectedPath, String expectedQuery) {
    if (!"https".equals(uri.getScheme()) || !"api.renshuu.org".equals(uri.getHost())
        || uri.getPort() != -1 || uri.getUserInfo() != null || uri.getFragment() != null
        || !expectedPath.equals(uri.getRawPath()) || !java.util.Objects.equals(expectedQuery, uri.getRawQuery()))
      throw new AssertionError("Unexpected URL for " + expectedPath + ": " + uri);
  }

  private static void rejects(Runnable action) {
    try {
      action.run();
      throw new AssertionError("Expected rejection");
    } catch (IllegalArgumentException expected) {
      // Good.
    }
  }
}
