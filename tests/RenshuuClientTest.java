package dev.kotoba.launcher;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** All calls use fake connections. Never points a request at a live provider. */
final class RenshuuClientTest {
  private static final String FAKE_TOKEN = "synthetic-secret-token";
  private static final RenshuuContract.Destination LIST =
      new RenshuuContract.Destination(RenshuuContract.Kind.LIST, 123);

  public static void main(String[] args) throws Exception {
    FakeFactory stub = new FakeFactory();
    RenshuuClient client = new RenshuuClient(stub);
    stub.add(200, "{\"termtype_groups\":["
        + "{\"termtype\":\"kanji\",\"groups\":[{\"lists\":[{\"list_id\":8,\"title\":\"Kanji\"}]}]},"
        + "{\"termtype\":\"vocab\",\"groups\":[{\"lists\":[{\"list_id\":123,\"title\":\"My list\"},"
        + "{\"list_id\":123,\"title\":\"Duplicate\"}]}]}]}");
    List<RenshuuClient.Choice> lists = client.lists(FAKE_TOKEN);
    check(lists.size() == 1 && lists.get(0).destination.id == 123
        && lists.get(0).destination.kind == RenshuuContract.Kind.LIST
        && lists.get(0).title.equals("My list"), "vocabulary list grouping and dedup");
    stub.add(200, "{\"schedules\":[{\"id\":7,\"name\":\"Grammar\",\"booktype\":\"grammar\"},"
        + "{\"id\":42,\"name\":\"Words\",\"booktype\":\"vocab\"}]}");
    List<RenshuuClient.Choice> schedules = client.schedules(FAKE_TOKEN);
    check(schedules.size() == 1 && schedules.get(0).destination.id == 42
        && schedules.get(0).destination.kind == RenshuuContract.Kind.SCHEDULE, "vocab schedule only");
    stub.add(200, "{\"total_pg\":2,\"pg\":1,\"words\":[{\"id\":9,\"kanji_full\":\"食べる\","
        + "\"hiragana_full\":\"たべる\",\"aforms\":[{\"id\":434,\"term\":\"喰べる\"}]}]}");
    stub.add(200, "{\"total_pg\":2,\"pg\":2,\"words\":[{\"id\":10,\"hiragana_full\":\"かな\"}]}");
    List<RenshuuContract.Candidate> results = client.search(FAKE_TOKEN, "喰べる");
    check(results.size() == 2 && results.get(0).id == 9
        && results.get(0).alternates.equals(List.of("喰べる")), "pages and alternate forms");
    check(stub.urls.get(2).getQuery().equals("value=喰べる&pg=1")
        && stub.urls.get(3).getQuery().endsWith("pg=2"), "encoded search uses ordered pages");
    stub.add(200, "{\"total_pg\":4,\"words\":[]}");
    fail(() -> client.search(FAKE_TOKEN, "かな"), RenshuuClient.Reason.SEARCH_LIMIT);
    check(stub.urls.size() == 5, "escape if more pages would be needed for uniqueness");
    stub.add(200, "{\"total_pg\":0,\"words\":[]}");
    check(client.search(FAKE_TOKEN, "かな").isEmpty(), "empty complete search");
    stub.add(200, "{\"total_pg\":1,\"words\":[{\"id\":1.5,\"hiragana_full\":\"かな\"}]}");
    fail(() -> client.search(FAKE_TOKEN, "かな"), RenshuuClient.Reason.INVALID_RESPONSE);

    stub.add(200, "");
    check(client.export(FAKE_TOKEN, 9, LIST) == RenshuuClient.ExportStatus.ADDED, "200 written");
    stub.add(409, "");
    check(client.export(FAKE_TOKEN, 9, LIST) == RenshuuClient.ExportStatus.ALREADY_PRESENT, "409 duplicate");
    stub.add(404, "");
    fail(() -> client.export(FAKE_TOKEN, 9, LIST), RenshuuClient.Reason.NOT_FOUND);
    stub.add(401, "");
    fail(() -> client.schedules(FAKE_TOKEN), RenshuuClient.Reason.AUTH);
    stub.add(403, "");
    fail(() -> client.schedules(FAKE_TOKEN), RenshuuClient.Reason.FORBIDDEN);
    stub.add(429, "");
    fail(() -> client.schedules(FAKE_TOKEN), RenshuuClient.Reason.RATE_LIMITED);
    stub.add(307, "");
    fail(() -> client.schedules(FAKE_TOKEN), RenshuuClient.Reason.SERVER);
    stub.add(500, "");
    fail(() -> client.export(FAKE_TOKEN, 9, LIST), RenshuuClient.Reason.UNKNOWN_WRITE);
    int callsBeforeTimeout = stub.urls.size();
    stub.fixtures.add(new Fixture(-1, new byte[0]));
    fail(() -> client.export(FAKE_TOKEN, 9, LIST), RenshuuClient.Reason.UNKNOWN_WRITE);
    check(stub.urls.size() == callsBeforeTimeout + 1, "unknown write never retries");
    stub.fixtures.add(new Fixture(200, new byte[800 * 1024]));
    fail(() -> client.schedules(FAKE_TOKEN), RenshuuClient.Reason.INVALID_RESPONSE);
    int callsBeforeInvalidToken = stub.urls.size();
    fail(() -> client.schedules("one\r\nX-Injected: yes"), RenshuuClient.Reason.AUTH);
    check(stub.urls.size() == callsBeforeInvalidToken, "reject invalid header before opening the connection");

    int previewStart = stub.calls.size();
    String row = "{\"kanji_full\":\"生物\",\"hiragana_full\":\"せいぶつ\","
        + "\"user_data\":{\"mastery_avg_perc\":95}}";
    stub.add(200, "{\"contents\":{\"pg\":1,\"total_pg\":2,\"terms\":[" + row + "]}}");
    stub.add(200, "{\"contents\":{\"pg\":2,\"total_pg\":2,\"terms\":[" + row + "]}}");
    check(client.knownWordsPreview(FAKE_TOKEN, 90, () -> false).equals(java.util.Set.of("生物|せいぶつ")),
        "verified all pages before giving a deduplicated preview");
    check(stub.calls.size() == previewStart + 2
        && stub.calls.subList(previewStart, previewStart + 2).stream()
            .allMatch(call -> call.getRequestMethod().equals("GET") && !call.getDoOutput()),
        "preview is read-only");
    for (int i = 0; i < 2; i++) {
      URI page = stub.urls.get(previewStart + i);
      check(page.getPath().equals("/v1/list/all/vocab")
          && page.getQuery().equals("history=no&pg=" + (i + 1)), "fixed vocabulary paging");
    }
    fail(() -> client.knownWordsPreview(FAKE_TOKEN, 90, () -> true), RenshuuClient.Reason.NETWORK);
    check(stub.calls.size() == previewStart + 2, "cancelled preview never opens a connection");

    for (int i = 0; i < stub.calls.size(); i++) {
      FakeConnection call = stub.calls.get(i);
      URI uri = stub.urls.get(i);
      check(uri.toString().startsWith("https://api.renshuu.org/v1/") && !uri.toString().contains(FAKE_TOKEN),
          "never send credentials in URL");
      check(("Bearer " + FAKE_TOKEN).equals(call.getRequestProperty("Authorization"))
          && !call.getInstanceFollowRedirects() && !call.getUseCaches() && call.closed,
          "credentials only in Bearer header; bounded and disconnected requests");
      check(call.getConnectTimeout() <= 5_000 && call.getReadTimeout() <= 5_000, "short timeouts");
      if (call.getRequestMethod().equals("PUT"))
        check(call.body.size() == 0 && call.getDoOutput()
            && "list_id=123".equals(uri.getQuery()), "empty targeted write");
    }
    check(stub.fixtures.isEmpty(), "each expected call consumed exactly one fixture");
    System.out.println("RenshuuClientTest passed (mock transport only).");
  }

  @FunctionalInterface private interface Action { void run() throws RenshuuClient.Failure; }

  private static void fail(Action action, RenshuuClient.Reason reason) throws Exception {
    try {
      action.run();
      throw new AssertionError("Expected " + reason);
    } catch (RenshuuClient.Failure actual) {
      check(actual.reason == reason && !actual.getMessage().contains(FAKE_TOKEN), "typed, redacted failure");
    }
  }

  private static void check(boolean ok, String label) {
    if (!ok) throw new AssertionError(label);
  }

  private record Fixture(int status, byte[] data) {}

  private static final class FakeFactory implements RenshuuClient.ConnectionFactory {
    final ArrayDeque<Fixture> fixtures = new ArrayDeque<>();
    final List<URI> urls = new ArrayList<>();
    final List<FakeConnection> calls = new ArrayList<>();

    void add(int status, String body) {
      fixtures.add(new Fixture(status, body.getBytes(StandardCharsets.UTF_8)));
    }

    @Override public HttpURLConnection open(URI target) throws IOException {
      urls.add(target);
      FakeConnection connection = new FakeConnection(target, fixtures.remove());
      calls.add(connection);
      return connection;
    }
  }

  private static final class FakeConnection extends HttpURLConnection {
    final Fixture fixture;
    final ByteArrayOutputStream body = new ByteArrayOutputStream();
    boolean closed;

    FakeConnection(URI target, Fixture fixture) throws IOException {
      super(target.toURL());
      this.fixture = fixture;
    }

    @Override public int getResponseCode() throws IOException {
      if (fixture.status < 0) throw new IOException(FAKE_TOKEN); // Deliberate secret in source error.
      return fixture.status;
    }

    @Override public long getContentLengthLong() { return -1; }
    @Override public InputStream getInputStream() { return new ByteArrayInputStream(fixture.data); }
    @Override public OutputStream getOutputStream() { return body; }
    @Override public void connect() {}
    @Override public boolean usingProxy() { return false; }
    @Override public void disconnect() { closed = true; }
  }
}
