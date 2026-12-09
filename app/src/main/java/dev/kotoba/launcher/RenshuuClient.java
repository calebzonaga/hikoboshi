package dev.kotoba.launcher;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;

/** Synchronous worker-only client. Uses no background polling, credential storage, or logs. */
final class RenshuuClient {
  enum ExportStatus { ADDED, ALREADY_PRESENT }

  enum Reason {
    AUTH, FORBIDDEN, NOT_FOUND, RATE_LIMITED, SEARCH_LIMIT, INVALID_RESPONSE,
    NETWORK, UNKNOWN_WRITE, SERVER
  }

  static final class Failure extends Exception {
    final Reason reason;
    final int status;

    Failure(Reason reason, int status) {
      // Never expose response bodies, request URLs, auth headers, or original exceptions.
      super(reason.name());
      this.reason = reason;
      this.status = status;
    }
  }

  static final class Choice {
    final RenshuuContract.Destination destination;
    final String title;

    Choice(RenshuuContract.Kind kind, long id, String title) {
      this.destination = new RenshuuContract.Destination(kind, id);
      this.title = title;
    }
  }

  interface ConnectionFactory {
    HttpURLConnection open(URI target) throws IOException;
  }

  private static final int CONNECT_MS = 3_000, READ_MS = 3_500;
  private static final int MAX_BYTES = 768 * 1024;
  static final int MAX_SEARCH_PAGES = 3;
  private static final int MAX_WORDS_PER_PAGE = 100;
  private final ConnectionFactory connections;

  RenshuuClient() {
    this(target -> (HttpURLConnection) target.toURL().openConnection());
  }

  RenshuuClient(ConnectionFactory connections) {
    this.connections = connections;
  }

  List<Choice> lists(String token) throws Failure {
    JSONObject json = read(RenshuuContract.listsUri(), token);
    LinkedHashMap<Long, Choice> choices = new LinkedHashMap<>();
    try {
      JSONArray types = json.getJSONArray("termtype_groups");
      for (int i = 0; i < types.length(); i++) {
        JSONObject type = types.getJSONObject(i);
        if (!"vocab".equals(type.optString("termtype"))) continue;
        JSONArray groups = type.getJSONArray("groups");
        for (int j = 0; j < groups.length(); j++) {
          JSONArray lists = groups.getJSONObject(j).getJSONArray("lists");
          for (int k = 0; k < lists.length(); k++) {
            JSONObject item = lists.getJSONObject(k);
            if (!"vocab".equals(item.optString("termtype", "vocab"))) continue;
            addChoice(choices, item, RenshuuContract.Kind.LIST, "list_id", "title");
          }
        }
      }
    } catch (JSONException invalid) {
      throw new Failure(Reason.INVALID_RESPONSE, 200);
    }
    return new ArrayList<>(choices.values());
  }

  List<Choice> schedules(String token) throws Failure {
    JSONObject json = read(RenshuuContract.schedulesUri(), token);
    LinkedHashMap<Long, Choice> choices = new LinkedHashMap<>();
    try {
      JSONArray schedules = json.getJSONArray("schedules");
      for (int i = 0; i < schedules.length(); i++) {
        JSONObject schedule = schedules.getJSONObject(i);
        if (!"vocab".equals(schedule.optString("booktype"))) continue;
        addChoice(choices, schedule, RenshuuContract.Kind.SCHEDULE, "id", "name");
      }
    } catch (JSONException invalid) {
      throw new Failure(Reason.INVALID_RESPONSE, 200);
    }
    return new ArrayList<>(choices.values());
  }

  private static void addChoice(LinkedHashMap<Long, Choice> choices, JSONObject item,
      RenshuuContract.Kind kind, String idField, String titleField) throws JSONException {
    long id = positiveId(item.get(idField));
    String title = AppNames.safeLabel(jsonText(item, titleField));
    if (title.isEmpty()) throw new JSONException("Missing title");
    if (!choices.containsKey(id)) choices.put(id, new Choice(kind, id, title));
  }

  /** A partial search must not look unique if another exact match could be on a later page. */
  List<RenshuuContract.Candidate> search(String token, String spelling) throws Failure {
    List<RenshuuContract.Candidate> candidates = new ArrayList<>();
    int expectedTotal = -1;
    for (int page = 1; page <= MAX_SEARCH_PAGES; page++) {
      JSONObject result = read(RenshuuContract.searchUri(spelling, page), token);
      try {
        int total = nonnegativeInt(result.get("total_pg"));
        if (total > MAX_SEARCH_PAGES) throw new Failure(Reason.SEARCH_LIMIT, 200);
        if ((expectedTotal >= 0 && expectedTotal != total)
            || (result.has("pg") && nonnegativeInt(result.get("pg")) != page))
          throw new JSONException("Inconsistent pagination");
        expectedTotal = total;
        JSONArray words = result.getJSONArray("words");
        if (words.length() > MAX_WORDS_PER_PAGE) throw new Failure(Reason.SEARCH_LIMIT, 200);
        if (total == 0 && words.length() != 0) throw new JSONException("Inconsistent page count");
        if (page < total && words.length() == 0) throw new JSONException("Missing intermediate results");
        for (int i = 0; i < words.length(); i++) candidates.add(parseWord(words.getJSONObject(i)));
        if (page >= total) return candidates;
      } catch (JSONException invalid) {
        throw new Failure(Reason.INVALID_RESPONSE, 200);
      }
    }
    throw new Failure(Reason.SEARCH_LIMIT, 200);
  }

  private static RenshuuContract.Candidate parseWord(JSONObject item) throws JSONException {
    long id = positiveId(item.get("id"));
    String spelling = jsonText(item, "kanji_full");
    String reading = jsonText(item, "hiragana_full");
    List<String> alternates = Collections.emptyList();
    if (item.has("aforms") && !item.isNull("aforms")) {
      JSONArray forms = item.getJSONArray("aforms");
      alternates = new ArrayList<>(forms.length());
      for (int i = 0; i < forms.length(); i++) {
        String alternate = jsonText(forms.getJSONObject(i), "term");
        if (!alternate.isEmpty()) alternates.add(alternate);
      }
    }
    if (spelling.isEmpty() && reading.isEmpty() && alternates.isEmpty())
      throw new JSONException("Word has no matchable text");
    return new RenshuuContract.Candidate(id, spelling, alternates, reading);
  }

  private static String jsonText(JSONObject item, String key) throws JSONException {
    if (item.isNull(key)) return "";
    Object value = item.get(key);
    if (!(value instanceof String)) throw new JSONException("Expected text");
    return (String) value;
  }

  private static long positiveId(Object value) throws JSONException {
    long id = decimal(value);
    if (id <= 0L) throw new JSONException("Expected positive identifier");
    return id;
  }

  private static int nonnegativeInt(Object value) throws JSONException {
    long number = decimal(value);
    if (number < 0 || number > Integer.MAX_VALUE) throw new JSONException("Invalid page");
    return (int) number;
  }

  private static long decimal(Object value) throws JSONException {
    if (!(value instanceof Long || value instanceof Integer || value instanceof String))
      throw new JSONException("Expected decimal integer");
    String text = value.toString();
    if (text.isEmpty() || text.length() > 19) throw new JSONException("Invalid integer length");
    for (int i = 0; i < text.length(); i++) {
      if (text.charAt(i) < '0' || text.charAt(i) > '9') throw new JSONException("Invalid integer");
    }
    try {
      return Long.parseLong(text);
    } catch (NumberFormatException invalid) {
      throw new JSONException("Invalid integer");
    }
  }

  ExportStatus export(String token, long wordId, RenshuuContract.Destination destination) throws Failure {
    URI uri = RenshuuContract.exportUri(wordId, destination);
    HttpURLConnection connection = null;
    boolean mayHaveSent = false;
    try {
      connection = open(uri, token, "PUT");
      // Streaming the zero-byte payload avoids transparent auth/redirect replay, and we do not retry.
      connection.setDoOutput(true);
      connection.setFixedLengthStreamingMode(0);
      mayHaveSent = true;
      try (OutputStream body = connection.getOutputStream()) { /* Empty by API contract. */ }
      int status = connection.getResponseCode();
      if (status == 200) return ExportStatus.ADDED;
      if (status == 409) return ExportStatus.ALREADY_PRESENT;
      throw httpFailure(status, true);
    } catch (IOException network) {
      throw new Failure(mayHaveSent ? Reason.UNKNOWN_WRITE : Reason.NETWORK, 0);
    } finally {
      if (connection != null) connection.disconnect();
    }
  }

  java.util.Set<String> knownWordsPreview(String token, int minimum,
      java.util.function.BooleanSupplier cancelled) throws Failure {
    return RenshuuImportPreview.load(
        (key, page, stop) -> readBody(RenshuuContract.knownVocabularyPageUri(page), key, stop),
        token, minimum, cancelled);
  }

  private JSONObject read(URI uri, String token) throws Failure {
    try {
      return new JSONObject(readBody(uri, token, () -> false));
    } catch (JSONException invalid) {
      throw new Failure(Reason.INVALID_RESPONSE, 200);
    }
  }

  private String readBody(URI uri, String token, java.util.function.BooleanSupplier stopped)
      throws Failure {
    HttpURLConnection connection = null;
    try {
      if (stopped.getAsBoolean()) throw new Failure(Reason.NETWORK, 0);
      connection = open(uri, token, "GET");
      int status = connection.getResponseCode();
      if (stopped.getAsBoolean()) throw new Failure(Reason.NETWORK, 0);
      if (status != 200) throw httpFailure(status, false);
      if (connection.getContentLengthLong() > MAX_BYTES) throw new Failure(Reason.INVALID_RESPONSE, 200);
      // Read the body once with a byte cap even when the server omits Content-Length.
      long end = System.nanoTime() + READ_MS * 1_000_000L;
      ByteArrayOutputStream output = new ByteArrayOutputStream(8192);
      try (InputStream stream = connection.getInputStream()) {
        byte[] chunk = new byte[8192];
        while (true) {
          if (stopped.getAsBoolean() || Thread.currentThread().isInterrupted() || System.nanoTime() - end >= 0)
            throw new Failure(Reason.NETWORK, 0);
          int size = stream.read(chunk);
          if (size < 0) break;
          if (size > MAX_BYTES - output.size()) throw new Failure(Reason.INVALID_RESPONSE, 200);
          output.write(chunk, 0, size);
        }
      }
      if (stopped.getAsBoolean()) throw new Failure(Reason.NETWORK, 0);
      return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(output.toByteArray())).toString();
    } catch (java.nio.charset.CharacterCodingException invalid) {
      throw new Failure(Reason.INVALID_RESPONSE, 200);
    } catch (IOException network) {
      throw new Failure(Reason.NETWORK, 0);
    } finally {
      if (connection != null) connection.disconnect();
    }
  }

  private HttpURLConnection open(URI uri, String token, String method) throws IOException, Failure {
    if (!"https".equals(uri.getScheme()) || !"api.renshuu.org".equals(uri.getRawAuthority())
        || uri.getFragment() != null || !uri.getPath().startsWith("/v1/"))
      throw new Failure(Reason.INVALID_RESPONSE, 0);
    if (token == null || token.isEmpty() || token.length() > 1024)
      throw new Failure(Reason.AUTH, 0);
    for (int i = 0; i < token.length(); i++) {
      char c = token.charAt(i);
      if (c < 33 || c > 126) throw new Failure(Reason.AUTH, 0);
    }
    HttpURLConnection connection = connections.open(uri);
    try {
      connection.setConnectTimeout(CONNECT_MS);
      connection.setReadTimeout(READ_MS);
      connection.setInstanceFollowRedirects(false);
      connection.setUseCaches(false);
      connection.setRequestMethod(method);
      connection.setRequestProperty("Accept", "application/json");
      connection.setRequestProperty("Authorization", "Bearer " + token);
      return connection;
    } catch (IOException | RuntimeException failure) {
      connection.disconnect();
      throw failure;
    }
  }

  private static Failure httpFailure(int status, boolean write) {
    if (status == 401) return new Failure(Reason.AUTH, status);
    if (status == 403) return new Failure(Reason.FORBIDDEN, status);
    if (status == 404) return new Failure(Reason.NOT_FOUND, status);
    if (status == 429) return new Failure(Reason.RATE_LIMITED, status);
    if (write) return new Failure(Reason.UNKNOWN_WRITE, status);
    return new Failure(Reason.SERVER, status);
  }
}
