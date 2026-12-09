package dev.kotoba.launcher;

import org.json.JSONException;
import java.util.Set;

public final class RenshuuKnownPageTest {
  public static void main(String[] args) throws Exception {
    String exact = row("生物", "せいぶつ", "95");
    String other = row("生物", "なまもの", "89");
    RenshuuKnownPage first = RenshuuKnownPage.parse(page(1, 2, exact + "," + exact + "," + other
        + "," + row("猫", "ねこ", "null") + "," + row("犬", "いぬ", "\"100\"")
        + "," + row("魚", "さかな", "95.5")
        + ",{\"hiragana_full\":\"ありがとう\",\"user_data\":{\"mastery_avg_perc\":100}}"), 1, 30, 90);
    if (first.page != 1 || first.totalPages != 2
        || !first.keys.equals(Set.of("生物|せいぶつ", "ありがとう|ありがとう")))
      throw new AssertionError("Exact real-schema known keys");
    if (!RenshuuKnownPage.parse(page(2, 2, ""), 2, 30, 90).keys.isEmpty()
        || RenshuuKnownPage.parse(page(1, 0, ""), 1, 30, 90).totalPages != 0)
      throw new AssertionError("Empty page handling");
    invalid(page(1, 2, exact), 2);
    invalid(page(2, 1, exact), 2);
    invalid(page(1, 0, exact), 1);
    invalid(page(1, 31, exact), 1);
    invalid(page(1, 1, "42"), 1);
    invalid("{\"contents\":{\"pg\":\"1\",\"total_pg\":1,\"terms\":[]}}", 1);
    invalid("{\"contents\":{\"pg\":1,\"total_pg\":1,\"private_fixture\":\"redact me\"}}", 1);
    invalid(page(1, 1, exact) + " extra", 1);
    invalid("<html>private fixture</html>", 1);
    System.out.println("RenshuuKnownPageTest passed");
  }

  private static String row(String writing, String reading, String mastery) {
    return "{\"kanji_full\":\"" + writing + "\",\"hiragana_full\":\"" + reading
        + "\",\"user_data\":{\"mastery_avg_perc\":" + mastery + "}}";
  }

  private static String page(int page, int total, String terms) {
    return "{\"contents\":{\"pg\":" + page + ",\"total_pg\":" + total + ",\"terms\":[" + terms + "]}}";
  }

  private static void invalid(String body, int requestedPage) throws Exception {
    try {
      RenshuuKnownPage.parse(body, requestedPage, 30, 90);
      throw new AssertionError("Expected malformed page rejection");
    } catch (JSONException expected) {
      if (!"Invalid Renshuu vocabulary page".equals(expected.getMessage()) || expected.getCause() != null)
        throw new AssertionError("Response fragments must not escape JSON parsing");
    }
  }
}
