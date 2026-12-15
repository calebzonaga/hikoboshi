package dev.kotoba.launcher;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.net.Uri;
import android.os.CancellationSignal;
import java.util.ArrayList;
import java.util.List;

/** Launch-on-demand catalog; only the serial player library worker may use it. */
final class BetaAudioStore extends SQLiteOpenHelper {
  static final int MAX_TRACKS = 65_536;
  BetaAudioStore(Context context) { super(context, "mp3-library-v1.db", null, 1); }

  @Override public void onCreate(SQLiteDatabase db) {
    db.execSQL("CREATE TABLE tracks (id INTEGER PRIMARY KEY, uri TEXT NOT NULL UNIQUE,"
        + " title TEXT NOT NULL, artist TEXT NOT NULL, album TEXT NOT NULL)");
  }
  @Override public void onUpgrade(SQLiteDatabase db, int before, int after) {
    throw new IllegalStateException("Unsupported MP3 catalog migration");
  }

  void addAll(List<BetaAudioScan.Track> rows, CancellationSignal stop) {
    if (rows.isEmpty()) return;
    SQLiteDatabase db = getWritableDatabase();
    db.beginTransaction();
    try {
      int count;
      try (Cursor c = db.rawQuery("SELECT COUNT(*) FROM tracks", null, stop)) {
        if (!c.moveToFirst()) throw new IllegalStateException("Can't read music library");
        count = c.getInt(0);
      }
      ContentValues fields = new ContentValues(4);
      for (BetaAudioScan.Track track : rows) {
        stop.throwIfCanceled();
        if (!"content".equals(track.uri.getScheme())) continue;
        fields.put("uri", track.uri.toString());
        fields.put("title", track.title);
        fields.put("artist", track.artist);
        fields.put("album", track.album);
        // A repeat scan leaves the existing position unchanged, including playlist playback order.
        long id = db.insertWithOnConflict("tracks", null, fields, SQLiteDatabase.CONFLICT_IGNORE);
        if (id > 0 && ++count > MAX_TRACKS)
          throw new IllegalStateException("Music library limit reached");
      }
      stop.throwIfCanceled();
      db.setTransactionSuccessful();
    } finally {
      db.endTransaction();
    }
  }

  List<BetaAudioScan.Track> tracks(CancellationSignal stop) {
    ArrayList<BetaAudioScan.Track> result = new ArrayList<>();
    try (Cursor c = getReadableDatabase().rawQuery(
        "SELECT uri,title,artist,album FROM tracks ORDER BY id LIMIT " + MAX_TRACKS, null, stop)) {
      while (c.moveToNext()) {
        stop.throwIfCanceled();
        result.add(new BetaAudioScan.Track(Uri.parse(c.getString(0)), c.getString(1),
            c.getString(2), c.getString(3)));
      }
    }
    stop.throwIfCanceled();
    return result;
  }
}
