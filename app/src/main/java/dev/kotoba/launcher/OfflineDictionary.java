package dev.kotoba.launcher;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;
import android.os.CancellationSignal;
import java.io.*;
import java.util.*;

final class OfflineDictionary implements Closeable {
  private static final String ASSET = "jmdict-v1.db";
  // Rank lightweight index rows first; only fetch at most 55 large gloss records.
  private static final String PREFIX_QUERY = """
      SELECT e.id,e.writing,e.reading,e.gloss
      FROM (SELECT id,priority,key,length(key) AS key_length
            FROM lookup WHERE key>? AND key<?
            ORDER BY priority DESC,key_length,key,id LIMIT 55) pick
      JOIN entries e ON e.id=pick.id
      ORDER BY pick.priority DESC,pick.key_length,pick.key,pick.id
      """;
  private static final Object INSTALL_LOCK = new Object();
  private final Context context;
  private SQLiteDatabase db;
  private DailyWordIndex dailyIndex;
  private boolean spellingVocabularyOpen;

  OfflineDictionary(Context context) {
    this.context = context.getApplicationContext();
  }

  private SQLiteDatabase database() throws IOException {
    return database(null);
  }

  private SQLiteDatabase database(CancellationSignal signal) throws IOException {
    Runnable checkCanceled = signal == null ? () -> {} : signal::throwIfCanceled;
    checkCanceled.run();
    if (db != null) return db;
    File target = new File(context.getNoBackupFilesDir(), ASSET);
    if (!target.isFile()) {
      // A recreated Activity can overlap the first copy. Never publish partial bytes.
      synchronized (INSTALL_LOCK) {
        DictionaryAssetInstall.install(target, () -> context.getAssets().open(ASSET), checkCanceled);
      }
    }
    checkCanceled.run();
    db = SQLiteDatabase.openDatabase(target.getPath(), null, SQLiteDatabase.OPEN_READONLY);
    return db;
  }

  static String normalize(String text) {
    return DictionarySpelling.normalize(text);
  }

  synchronized List<Lexicon.Word> search(String raw, CancellationSignal signal) throws IOException {
    signal.throwIfCanceled();
    String q = normalize(raw);
    if (q.isEmpty()) return Collections.emptyList();
    SQLiteDatabase sql = database();
    signal.throwIfCanceled();
    LinkedHashMap<String, Lexicon.Word> items = new LinkedHashMap<>();
    String fields = "e.id,e.writing,e.reading,e.gloss";
    String join = " FROM lookup l JOIN entries e ON l.id=e.id";
    if (q.codePoints().anyMatch(c -> c >= 0x3000)) {
      read(
          items,
          sql.rawQuery(
              "SELECT " + fields + join + " WHERE l.key=? ORDER BY l.priority DESC,e.id LIMIT 40",
              new String[] {q}, signal));
      if (items.size() < 25) {
        read(
            items,
            sql.rawQuery(
                PREFIX_QUERY, new String[] {q, q + "\uffff"}, signal));
      }
    } else {
      StringJoiner terms = new StringJoiner(" ");
      for (String token : q.replaceAll("[^a-z0-9 '-]", " ").split("[^a-z0-9]+")) {
        if (!token.isEmpty()) terms.add("\"" + token + "*\"");
      }
      if (terms.length() > 0) {
        read(
            items,
            sql.rawQuery(
                "SELECT "
                    + fields
                    + " FROM english JOIN entries e ON english.docid=e.id WHERE english MATCH ?"
                    + " ORDER BY e.priority DESC,CASE WHEN lower(e.gloss)=? THEN 0 WHEN"
                    + " lower(e.gloss) LIKE ? THEN 1 ELSE 2 END,length(e.gloss),e.id LIMIT 40",
                new String[] {terms.toString(), q, q + "%"}, signal));
      }
    }
    signal.throwIfCanceled();
    return new ArrayList<>(items.values());
  }

  static final class SearchResult {
    final List<Lexicon.Word> words;
    final List<String> suggestions;

    SearchResult(List<Lexicon.Word> words, List<String> suggestions) {
      this.words = words;
      this.suggestions = suggestions;
    }
  }

  /** Run ordinary ranked search unchanged. Guess spellings only when it returns nothing. */
  synchronized SearchResult searchWithSuggestions(String raw, CancellationSignal signal)
      throws IOException {
    List<Lexicon.Word> words = search(raw, signal);
    if (!words.isEmpty()) return new SearchResult(words, Collections.emptyList());
    String query = normalize(raw).trim();
    if (!DictionarySpelling.shouldCheck(true, query))
      return new SearchResult(words, Collections.emptyList());
    signal.throwIfCanceled();
    try {
      return new SearchResult(words, suggestSpellings(query, signal));
    } catch (SQLiteException optionalIndexUnavailable) {
      // Missing optional vocabulary support must not mark a healthy dictionary as unavailable.
      signal.throwIfCanceled();
      return new SearchResult(words, Collections.emptyList());
    }
  }

  private List<String> suggestSpellings(String query, CancellationSignal signal) throws IOException {
    Map<String, Integer> edits = DictionarySpelling.candidates(query, signal::throwIfCanceled);
    boolean english = DictionarySpelling.script(query) == DictionarySpelling.Script.ENGLISH;
    SQLiteDatabase sql = database(signal);
    if (english && !spellingVocabularyOpen) {
      // fts4aux seeks whole terms in the existing FTS index, without creating a second lexicon.
      // The temp table belongs to the same read-only-main, single-connection database.
      sql.execSQL("CREATE VIRTUAL TABLE IF NOT EXISTS temp.spelling_terms USING fts4aux(main,english)");
      spellingVocabularyOpen = true;
    }
    List<DictionarySpelling.Hit> matches = new ArrayList<>();
    String[] keys = edits.keySet().toArray(new String[0]);
    for (int start = 0; start < keys.length; start += DictionarySpelling.BATCH) {
      signal.throwIfCanceled();
      int end = Math.min(keys.length, start + DictionarySpelling.BATCH);
      String[] args = Arrays.copyOfRange(keys, start, end);
      String bounds = "(" + String.join(",", Collections.nCopies(args.length, "?")) + ")";
      String sqlQuery = english
          ? "SELECT term,0,documents FROM temp.spelling_terms WHERE term IN " + bounds + " AND col='*'"
          : "SELECT key,max(priority),count(*) FROM lookup WHERE key IN " + bounds + " GROUP BY key";
      try (Cursor cursor = sql.rawQuery(sqlQuery, args, signal)) {
        while (cursor.moveToNext())
          matches.add(new DictionarySpelling.Hit(cursor.getString(0), cursor.getInt(1), cursor.getInt(2)));
      }
    }
    signal.throwIfCanceled();
    return DictionarySpelling.rank(edits, matches);
  }

  /** Reader lookup must not accidentally define a longer word that merely shares a prefix. */
  synchronized List<Lexicon.Word> readerExact(String raw, CancellationSignal signal) throws IOException {
    signal.throwIfCanceled();
    String q = normalize(raw);
    if (q.isEmpty()) return Collections.emptyList();
    SQLiteDatabase sql = database();
    signal.throwIfCanceled();
    LinkedHashMap<String, Lexicon.Word> items = new LinkedHashMap<>();
    read(items, sql.rawQuery("SELECT e.id,e.writing,e.reading,e.gloss FROM lookup l"
        + " JOIN entries e ON l.id=e.id WHERE l.key=? ORDER BY l.priority DESC,e.id LIMIT 20",
        new String[] {q}, signal));
    signal.throwIfCanceled();
    return new ArrayList<>(items.values());
  }

  // A lookup key can be a written alias, not just a reading. Filter the representative
  // reading in KanaConversion and don't load glosses, FTS, or suggestion indexes.
  private static final String KANA_CONVERSION_QUERY = """
      SELECT e.writing,e.reading
      FROM (SELECT id,priority FROM lookup WHERE key=?
            ORDER BY priority DESC,id LIMIT ?) ranked
      JOIN entries e ON e.id=ranked.id
      ORDER BY ranked.priority DESC,ranked.id
      """;

  synchronized List<String> convertKana(String raw, CancellationSignal signal) throws IOException {
    signal.throwIfCanceled();
    String reading = KanaConversion.readingKey(raw);
    if (reading.isEmpty()) return Collections.emptyList();
    KanaConversion conversion = new KanaConversion(raw, reading);
    try (Cursor c = database(signal).rawQuery(KANA_CONVERSION_QUERY,
        new String[] {reading, Integer.toString(KanaConversion.MAX_ALIASES)}, signal)) {
      while (c.moveToNext()) {
        signal.throwIfCanceled();
        if (!conversion.offer(c.getString(0), c.getString(1))) break;
      }
    }
    signal.throwIfCanceled();
    return conversion.finish();
  }

  synchronized Lexicon.Word dailyWord(long day, int advance, CancellationSignal signal)
      throws IOException {
    signal.throwIfCanceled();
    if (dailyIndex == null)
      dailyIndex = DailyWordIndex.read(context.getAssets().open("daily-word-index.bin"));
    int ordinal = DailyWordIndex.ordinal(day, advance, dailyIndex.count);
    SQLiteDatabase sql = database(signal);
    signal.throwIfCanceled();
    try (Cursor c = sql.rawQuery(
        "SELECT id,writing,reading,gloss FROM entries WHERE id>=? AND id<? AND id<>9999999"
            + " ORDER BY id LIMIT 1 OFFSET ?",
        new String[] {Integer.toString(dailyIndex.start(ordinal)), Integer.toString(dailyIndex.end(ordinal)),
            Integer.toString(dailyIndex.skip(ordinal))}, signal)) {
      return c.moveToFirst() ? word(c) : null;
    }
  }

  private void read(Map<String, Lexicon.Word> result, Cursor cursor) {
    try (Cursor c = cursor) {
      while (c.moveToNext()) {
        Lexicon.Word w = word(c);
        result.putIfAbsent(w.id, w);
      }
    }
  }

  private static Lexicon.Word word(Cursor c) {
    return new Lexicon.Word(
        "j:" + c.getLong(0), c.getString(1), c.getString(2), c.getString(3), "");
  }

  @Override
  public synchronized void close() {
    if (db != null) {
      db.close();
      db = null;
    }
    spellingVocabularyOpen = false;
  }
}
