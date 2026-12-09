package dev.kotoba.launcher;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

/** Decodes one documented /v1/list/all/vocab page; never retains Renshuu payloads. */
final class RenshuuKnownPage {
  // Transport should also check bytes while streaming, before decoding to a string.
  static final int MAX_BODY_CHARS = 2 * 1024 * 1024;
  private static final int MAX_PAGE_TERMS = 1000;

  final int page;
  final int totalPages;
  final Set<String> keys;

  private RenshuuKnownPage(int page, int totalPages, Set<String> keys) {
    this.page = page;
    this.totalPages = totalPages;
    this.keys = Collections.unmodifiableSet(keys);
  }

  static RenshuuKnownPage parse(String body, int requestedPage, int maxPages, int minimum)
      throws JSONException {
    if (requestedPage < 1 || maxPages < requestedPage || minimum < 1 || minimum > 100)
      throw new IllegalArgumentException("Invalid Renshuu import bounds");
    if (body == null || body.length() > MAX_BODY_CHARS)
      throw invalidPage();
    try {
      JSONTokener tokens = new JSONTokener(body);
      Object root = tokens.nextValue();
      if (!(root instanceof JSONObject) || tokens.nextClean() != '\0') throw invalidPage();
      JSONObject contents = ((JSONObject) root).getJSONObject("contents");
      Integer page = integer(contents.opt("pg"));
      Integer total = integer(contents.opt("total_pg"));
      JSONArray terms = contents.getJSONArray("terms");
      if (page == null || page != requestedPage || total == null || total < 0
          || total > maxPages || terms.length() > MAX_PAGE_TERMS
          || (total == 0 ? page != 1 || terms.length() != 0 : page > total))
        throw invalidPage();

      Set<String> keys = new LinkedHashSet<>();
      for (int i = 0; i < terms.length(); i++) {
        JSONObject word = terms.getJSONObject(i);
        JSONObject userData = word.optJSONObject("user_data");
        if (userData == null) continue;
        Integer mastery = integer(userData.opt("mastery_avg_perc"));
        Object writing = word.opt("kanji_full");
        Object reading = word.opt("hiragana_full");
        if (!(reading instanceof String)
            || (writing != null && writing != JSONObject.NULL && !(writing instanceof String)))
          continue;
        String key = RenshuuKnownWords.keyAtMastery(
            writing instanceof String ? (String) writing : null, (String) reading, mastery, minimum);
        if (key != null) keys.add(key);
      }
      return new RenshuuKnownPage(page, total, keys);
    } catch (JSONException malformed) {
      // Platform JSON exceptions can contain payload fragments; never propagate them to logs/UI.
      throw invalidPage();
    }
  }

  private static JSONException invalidPage() {
    return new JSONException("Invalid Renshuu vocabulary page");
  }

  private static Integer integer(Object value) {
    if (value instanceof Integer) return (Integer) value;
    if (!(value instanceof Long)) return null;
    long number = (Long) value;
    return number >= Integer.MIN_VALUE && number <= Integer.MAX_VALUE ? (int) number : null;
  }
}
