package dev.kotoba.launcher;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.BooleanSupplier;
import org.json.JSONException;

/** Reads a complete preview without owning preferences, UI, or credentials. */
final class RenshuuImportPreview {
  private static final int MAX_PREVIEW_KEYS = 20_000;
  static final int MAX_PAGES = 200;

  interface Pages {
    String fetch(String token, int page, BooleanSupplier cancelled)
        throws RenshuuClient.Failure;
  }

  static Set<String> load(Pages pages, String token, int minimum, BooleanSupplier cancelled)
      throws RenshuuClient.Failure {
    if (minimum < 1 || minimum > 100) throw new IllegalArgumentException("Invalid mastery cutoff");
    Set<String> keys = new LinkedHashSet<>();
    int total = 1;
    for (int page = 1; page <= total; page++) {
      checkCancelled(cancelled);
      String body = pages.fetch(token, page, cancelled);
      checkCancelled(cancelled);
      RenshuuKnownPage result;
      try {
        result = RenshuuKnownPage.parse(body, page, MAX_PAGES, minimum);
      } catch (JSONException unusable) {
        throw new RenshuuClient.Failure(RenshuuClient.Reason.INVALID_RESPONSE, 200);
      }
      if (page == 1) total = result.totalPages;
      else if (result.totalPages != total)
        throw new RenshuuClient.Failure(RenshuuClient.Reason.INVALID_RESPONSE, 200);
      keys.addAll(result.keys);
      if (keys.size() > MAX_PREVIEW_KEYS)
        throw new RenshuuClient.Failure(RenshuuClient.Reason.SEARCH_LIMIT, 200);
    }
    checkCancelled(cancelled);
    return Collections.unmodifiableSet(keys);
  }

  private static void checkCancelled(BooleanSupplier cancelled) throws RenshuuClient.Failure {
    if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted())
      throw new RenshuuClient.Failure(RenshuuClient.Reason.NETWORK, 0);
  }
}
