package dev.kotoba.launcher;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.util.function.ToLongFunction;
import java.util.regex.Pattern;

/** Ownership and retention rules for the integrated updater's private cache. */
final class UpdateCache {
  private static final Pattern PARTIAL = Pattern.compile("download--?[0-9]+\\.partial");

  private UpdateCache() {}

  static void prune(File directory, long installedCode, ToLongFunction<File> archiveCode) {
    if (!Files.isDirectory(directory.toPath(), LinkOption.NOFOLLOW_LINKS)) return;
    File[] files = directory.listFiles();
    if (files == null) return;
    for (File file : files) {
      String name = file.getName();
      boolean partial = PARTIAL.matcher(name).matches();
      if (!partial && !ownedApk(name)) continue;
      try {
        if (!Files.isRegularFile(file.toPath(), LinkOption.NOFOLLOW_LINKS)) continue;
        if (partial) {
          file.delete();
        } else if (installedCode > 0) {
          long version = archiveCode.applyAsLong(file);
          // A future archive might still be waiting at Android's installer, including after
          // process death. Preserve it as well as unparseable files (a parser can fail transiently).
          if (version > 0 && version <= installedCode) file.delete();
        }
      } catch (RuntimeException unavailable) {
        // One bad entry must not prevent cleaning other entries or block the updater.
      }
    }
  }

  static boolean stillVerified(File directory, String verifiedHash, String feedHash, long feedSize) {
    if (!UpdatePolicy.hash(verifiedHash) || !verifiedHash.equals(feedHash)
        || feedSize <= 0 || feedSize > UpdatePolicy.MAX_APK) return false;
    File file = new File(directory, verifiedHash + ".apk");
    try {
      return Files.isRegularFile(file.toPath(), LinkOption.NOFOLLOW_LINKS) && file.length() == feedSize;
    } catch (RuntimeException unavailable) {
      return false;
    }
  }

  private static boolean ownedApk(String name) {
    return name.length() == 68 && name.endsWith(".apk") && UpdatePolicy.hash(name.substring(0, 64));
  }
}
