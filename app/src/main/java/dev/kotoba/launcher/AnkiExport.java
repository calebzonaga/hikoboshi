package dev.kotoba.launcher;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.text.TextUtils;
import java.util.*;

final class AnkiExport {
  private static final String PKG = "com.ichi2.anki";
  private static final String DECK = "Kotoba";
  private static final String MODEL = "Kotoba Japanese";
  private static final String SEP = "\u001f";
  private static final String FIELDS =
      String.join(SEP, "Japanese", "Reading", "Meaning", "Example");
  private static final String TAG = "kotoba";

  static boolean available(Context c) {
    return c.getPackageManager().resolveContentProvider(PKG + ".flashcards", 0) != null;
  }

  static String permission(Context ignored) {
    return PKG + ".permission.READ_WRITE_DATABASE";
  }

  private static Uri uri(String path) {
    return Uri.parse("content://" + PKG + ".flashcards/" + path);
  }

  private static long id(ContentResolver cr, Uri uri, ContentValues values) {
    Uri inserted = cr.insert(uri, values);
    if (inserted == null) throw new IllegalStateException("Provider rejected insert");
    return ContentUris.parseId(inserted);
  }

  private static long deck(ContentResolver cr) {
    try (Cursor cur = cr.query(uri("decks"), null, null, null, null)) {
      if (cur == null) throw new IllegalStateException("Decks unavailable");
      int name = cur.getColumnIndexOrThrow("deck_name"), id = cur.getColumnIndexOrThrow("deck_id");
      while (cur.moveToNext()) if (DECK.equals(cur.getString(name))) return cur.getLong(id);
    }
    ContentValues v = new ContentValues();
    v.put("deck_name", DECK);
    return id(cr, uri("decks"), v);
  }

  private static long model(ContentResolver cr, long deck) {
    try (Cursor cur = cr.query(uri("models"), null, null, null, null)) {
      if (cur == null) throw new IllegalStateException("Note types unavailable");
      int name = cur.getColumnIndexOrThrow("name"), id = cur.getColumnIndexOrThrow("_id");
      int fields = cur.getColumnIndexOrThrow("field_names");
      while (cur.moveToNext()) {
        if (MODEL.equals(cur.getString(name))) {
          if (!FIELDS.equals(cur.getString(fields)))
            throw new IllegalStateException("Kotoba note type has been altered");
          return cur.getLong(id);
        }
      }
    }
    ContentValues v = new ContentValues();
    v.put("name", MODEL);
    v.put("field_names", FIELDS);
    v.put("num_cards", 1);
    v.put("deck_id", deck);
    v.put(
        "css",
        ".card{font-family:sans-serif;font-size:24px;text-align:center;padding:12px}"
            + ".word{font-size:38px}.reading,.example{opacity:.8}");
    long m = id(cr, uri("models"), v);
    ContentValues template = new ContentValues();
    template.put("card_template_name", "Japanese → Meaning");
    template.put("question_format", "<div class='word' lang='ja'>{{Japanese}}</div>");
    template.put(
        "answer_format",
        "{{FrontSide}}<hr id=answer><p class='reading'"
            + " lang='ja'>{{Reading}}</p><p>{{Meaning}}</p>{{#Example}}<p class='example'"
            + " lang='ja'>{{Example}}</p>{{/Example}}");
    if (cr.update(uri("models/" + m + "/templates/0"), template, null, null) < 1)
      throw new IllegalStateException("Template unavailable");
    return m;
  }

  static final class Result {
    int added, skipped, failed;
  }

  static Result add(Context c, List<Lexicon.Word> words) {
    ContentResolver cr = c.getContentResolver();
    long deck = deck(cr), model = model(cr, deck);
    Set<String> existing = new HashSet<>();
    try (Cursor cur =
        cr.query(uri("notes"), new String[] {"mid", "flds"}, "tag:" + TAG, null, null)) {
      if (cur == null) throw new IllegalStateException("Notes unavailable");
      int mid = cur.getColumnIndexOrThrow("mid"), fields = cur.getColumnIndexOrThrow("flds");
      while (cur.moveToNext())
        if (cur.getLong(mid) == model) {
          String[] parts = cur.getString(fields).split(SEP, -1);
          if (parts.length >= 2) existing.add(parts[0] + SEP + parts[1]);
        }
    }
    Result result = new Result();
    ArrayList<ContentValues> batch = new ArrayList<>();
    for (Lexicon.Word w : words) {
      String writing = html(w.kanji), reading = html(w.kana);
      if (!existing.add(writing + SEP + reading)) {
        result.skipped++;
        continue;
      }
      ContentValues v = new ContentValues();
      v.put("mid", model);
      v.put("flds", String.join(SEP, writing, reading, html(w.meaning), html(w.example)));
      v.put("tags", " " + TAG + " ");
      batch.add(v);
    }
    Uri destination =
        uri("notes").buildUpon().appendQueryParameter("deckId", Long.toString(deck)).build();
    for (int i = 0; i < batch.size(); i += 50) {
      ContentValues[] block =
          batch.subList(i, Math.min(i + 50, batch.size())).toArray(new ContentValues[0]);
      try {
        int count = Math.max(0, cr.bulkInsert(destination, block));
        result.added += Math.min(block.length, count);
        result.failed += Math.max(0, block.length - count);
      } catch (RuntimeException e) {
        result.failed += block.length;
      }
    }
    return result;
  }

  static String tsv(List<Lexicon.Word> words) {
    StringBuilder out = new StringBuilder();
    for (Lexicon.Word w : words) {
      out.append(plain(w.kanji))
          .append('\t')
          .append(plain(w.kana))
          .append('\t')
          .append(plain(w.meaning))
          .append('\t')
          .append(plain(w.example))
          .append('\n');
    }
    return out.toString();
  }

  private static String plain(String s) {
    return s.replaceAll("[\\t\\r\\n\\x1f]", " ");
  }

  private static String html(String s) {
    return TextUtils.htmlEncode(plain(s));
  }
}
