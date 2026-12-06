package dev.kotoba.launcher;

import android.content.Context;
import java.io.File;

/** Android adapter. Imported book text stays in the app's private, no-backup directory. */
final class EpubLibrary extends EpubLibraryData {
  EpubLibrary(Context context) {
    super(new File(context.getNoBackupFilesDir(), "epub-library-v1"));
  }
}
