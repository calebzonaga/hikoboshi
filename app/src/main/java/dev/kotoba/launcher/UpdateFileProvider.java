package dev.kotoba.launcher;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;
import java.util.List;

/** Grants the Android package installer read access to one checksummed cache file. */
public final class UpdateFileProvider extends ContentProvider {
  static final String MIME = "application/vnd.android.package-archive";

  @Override public boolean onCreate() { return true; }

  static File directory(Context context) {
    return new File(context.getCacheDir(), "official-update");
  }

  static File file(Context context, String hash) {
    if (!UpdatePolicy.hash(hash)) throw new IllegalArgumentException("Invalid update digest");
    return new File(directory(context), hash + ".apk");
  }

  static Uri uri(Context context, String hash) {
    if (!UpdatePolicy.hash(hash)) throw new IllegalArgumentException("Invalid update digest");
    return new Uri.Builder().scheme("content").authority(context.getPackageName() + ".updatefile")
        .appendPath("apk").appendPath(hash).build();
  }

  private File readFile(Uri uri) {
    Context context = getContext();
    List<String> path = uri.getPathSegments();
    if (context == null || !(context.getPackageName() + ".updatefile").equals(uri.getAuthority())
        || path.size() != 2 || !"apk".equals(path.get(0)) || !UpdatePolicy.hash(path.get(1))
        || uri.getQuery() != null || uri.getFragment() != null) return null;
    File value = file(context, path.get(1));
    return value.isFile() ? value : null;
  }

  @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
    File value = readFile(uri);
    if (!"r".equals(mode) || value == null) throw new FileNotFoundException("Update not present");
    return ParcelFileDescriptor.open(value, ParcelFileDescriptor.MODE_READ_ONLY);
  }

  @Override public String getType(Uri uri) { return readFile(uri) == null ? null : MIME; }

  @Override public Cursor query(Uri uri, String[] projection, String selection, String[] bind, String sort) {
    String[] requested = projection == null
        ? new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE} : projection;
    MatrixCursor cursor = new MatrixCursor(requested, 1);
    File value = readFile(uri);
    if (value != null) {
      MatrixCursor.RowBuilder row = cursor.newRow();
      for (String column : requested) {
        if (OpenableColumns.DISPLAY_NAME.equals(column)) row.add("Hikoboshi-update.apk");
        else if (OpenableColumns.SIZE.equals(column)) row.add(value.length());
        else row.add(null);
      }
    }
    return cursor;
  }

  @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
  @Override public int delete(Uri uri, String selection, String[] bind) { throw new UnsupportedOperationException(); }
  @Override public int update(Uri uri, ContentValues values, String selection, String[] bind) { throw new UnsupportedOperationException(); }
}
