package dev.kotoba.launcher;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.database.Cursor;
import android.net.Uri;
import android.os.CancellationSignal;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

/** Enumerates accessible device audio on a worker. Does not open audio or persist grants. */
final class BetaAudioScan {
  private static final int BATCH = 64;

  static final class Track {
    final Uri uri;
    final String title, artist, album;

    Track(Uri uri, String title) { this(uri, title, "", ""); }

    Track(Uri uri, String title, String artist, String album) {
      this.uri = uri;
      this.title = title;
      this.artist = artist;
      this.album = album;
    }
  }

  private BetaAudioScan() {}

  // The caller owns runtime audio permission and must distinguish denied/provider error from empty.
  static void mediaStore(ContentResolver resolver, CancellationSignal stop,
      Consumer<List<Track>> output) {
    Uri collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
    ArrayList<Track> batch = new ArrayList<>(BATCH);
    stop.throwIfCanceled();
    try (Cursor c = resolver.query(collection,
        new String[] {MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.VOLUME_NAME},
        "LOWER(" + MediaStore.Audio.Media.MIME_TYPE + ") IN (?,?) OR LOWER("
            + MediaStore.Audio.Media.DISPLAY_NAME + ") LIKE ?",
        new String[] {"audio/mpeg","audio/mp3","%.mp3"}, MediaStore.Audio.Media._ID + " ASC", stop)) {
      if (c == null) throw new IllegalStateException("Audio library unavailable");
      while (c.moveToNext()) {
        stop.throwIfCanceled();
        if (!c.isNull(0)) {
          String volume = c.getString(5);
          Uri source = volume == null || volume.isEmpty() ? collection
              : MediaStore.Audio.Media.getContentUri(volume);
          String trackTitle = clean(c.getString(2));
          add(batch, new Track(ContentUris.withAppendedId(source,c.getLong(0)),
              trackTitle.isEmpty() ? title(c.getString(1)) : trackTitle,
              clean(c.getString(3)), clean(c.getString(4))), stop, output);
        }
      }
    }
    flush(batch, stop, output);
  }

  // Only the user-selected tree: never enumerate roots or construct raw filesystem paths.
  static void pickedTree(ContentResolver resolver, Uri tree, CancellationSignal stop,
      Consumer<List<Track>> output) {
    if (tree == null || !"content".equals(tree.getScheme()) || !DocumentsContract.isTreeUri(tree))
      throw new IllegalArgumentException("A document tree is required");
    ArrayDeque<String> pending = new ArrayDeque<>();
    Set<String> seen = new HashSet<>();
    String root = DocumentsContract.getTreeDocumentId(tree);
    pending.add(root);
    seen.add(root);
    ArrayList<Track> batch = new ArrayList<>(BATCH);
    while (!pending.isEmpty()) {
      stop.throwIfCanceled();
      Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, pending.removeFirst());
      try (Cursor c = resolver.query(children, new String[] {
          DocumentsContract.Document.COLUMN_DOCUMENT_ID,
          DocumentsContract.Document.COLUMN_DISPLAY_NAME,
          DocumentsContract.Document.COLUMN_MIME_TYPE,
          DocumentsContract.Document.COLUMN_FLAGS
      }, null, null, null, stop)) {
        if (c == null) throw new IllegalStateException("Folder unavailable");
        while (c.moveToNext()) {
          stop.throwIfCanceled();
          String id = c.getString(0);
          if (id == null || id.isEmpty() || !seen.add(id)) continue;
          String name = c.getString(1), mime = c.getString(2);
          if (DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)) pending.addLast(id);
          else if ((c.getInt(3) & DocumentsContract.Document.FLAG_VIRTUAL_DOCUMENT) == 0
              && audio(name, mime)) {
            Uri item = DocumentsContract.buildDocumentUriUsingTree(tree, id);
            add(batch, documentMetadata(resolver, item, title(name), stop), stop, output);
          }
        }
      }
    }
    flush(batch, stop, output);
  }

  /** Folder and explicit file picks lack MediaStore metadata. Use seekable descriptors only. */
  static Track documentMetadata(ContentResolver resolver, Uri uri, String fallback, CancellationSignal stop) {
    stop.throwIfCanceled();
    try (android.content.res.AssetFileDescriptor fd = resolver.openAssetFileDescriptor(uri, "r", stop)) {
      if (fd == null || fd.getLength() <= 0) return new Track(uri, fallback);
      android.media.MediaMetadataRetriever retriever = new android.media.MediaMetadataRetriever();
      try {
        retriever.setDataSource(fd.getFileDescriptor(), fd.getStartOffset(), fd.getLength());
        String name = clean(retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_TITLE));
        String artist = clean(retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_ARTIST));
        String album = clean(retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_ALBUM));
        stop.throwIfCanceled();
        return new Track(uri, name.isEmpty() ? fallback : name, artist, album);
      } finally {
        retriever.release();
      }
    } catch (java.io.IOException | RuntimeException unavailable) {
      stop.throwIfCanceled();
      return new Track(uri, fallback);
    }
  }

  private static void add(ArrayList<Track> batch, Track track, CancellationSignal stop,
      Consumer<List<Track>> output) {
    batch.add(track);
    if (batch.size() >= BATCH) flush(batch, stop, output);
  }

  private static void flush(ArrayList<Track> batch, CancellationSignal stop,
      Consumer<List<Track>> output) {
    stop.throwIfCanceled();
    if (!batch.isEmpty()) {
      output.accept(java.util.Collections.unmodifiableList(new ArrayList<>(batch)));
      batch.clear();
    }
  }

  private static boolean audio(String name, String mime) {
    return mime != null && ("audio/mpeg".equalsIgnoreCase(mime) || "audio/mp3".equalsIgnoreCase(mime))
        || name != null && name.toLowerCase(Locale.ROOT).endsWith(".mp3");
  }

  private static String title(String name) {
    String cleaned = clean(name);
    return cleaned.isEmpty() ? "Local audio" : cleaned;
  }

  private static String clean(String name) {
    if (name == null || "<unknown>".equalsIgnoreCase(name)) return "";
    String cleaned = name.replaceAll("[\\p{Cntrl}\\p{Cf}]", " ").trim();
    if (cleaned.length() > 100) cleaned = cleaned.substring(0,
        Character.isHighSurrogate(cleaned.charAt(99)) ? 99 : 100).trim();
    return cleaned;
  }
}
