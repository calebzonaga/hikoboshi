package dev.kotoba.launcher;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.function.ToLongFunction;
import java.util.stream.Stream;

final class UpdateCacheTest {
  public static void main(String[] args) throws Exception {
    Path root = Files.createTempDirectory("hikoboshi-update-cache-test-");
    try {
      verifyCleanup(root);
    } finally {
      try (Stream<Path> files = Files.walk(root)) {
        for (Path file : (Iterable<Path>) files.sorted(Comparator.reverseOrder())::iterator) {
          Files.delete(file);
        }
      }
    }
    System.out.println("Updater cache keeps pending APKs, cleans obsolete copies, and respects boundaries.");
  }

  private static void verifyCleanup(Path root) throws Exception {
    Path downloads = Files.createDirectory(root.resolve("downloads"));
    Path cache = Files.createDirectory(root.resolve("official-update"));
    Path old = create(cache, hash('a') + ".apk");
    Path justInstalled = create(cache, hash('b') + ".apk");
    Path pending = create(cache, hash('c') + ".apk");
    Path unrecognized = create(cache, hash('d') + ".apk");
    Path parserFailure = create(cache, hash('e') + ".apk");
    Path ownPartial = create(cache, "download-123456789.partial");
    Path unrelatedPartial = create(cache, "unrelated.partial");
    Path unrelatedApk = create(cache, "manual.apk");
    Path publicDownload = create(downloads, hash('a') + ".apk");
    Path protectedDir = Files.createDirectory(cache.resolve(hash('f') + ".apk"));
    Path symlink = Files.createSymbolicLink(cache.resolve(hash('1') + ".apk"), publicDownload);
    Map<File, Long> versions = new HashMap<>();
    versions.put(old.toFile(), 28L);
    versions.put(justInstalled.toFile(), 30L);
    versions.put(pending.toFile(), 31L);
    ToLongFunction<File> parser = path -> {
      if (path.equals(parserFailure.toFile())) throw new IllegalStateException("Transient archive parser failure");
      if (path.equals(symlink.toFile()) || path.equals(protectedDir.toFile())
          || path.equals(publicDownload.toFile()) || path.equals(unrelatedApk.toFile()))
        throw new AssertionError("Non-owned cache entry reached the parser: " + path);
      return versions.getOrDefault(path, 0L);
    };

    UpdateCache.prune(cache.toFile(), 0, parser);
    check(Files.exists(old) && Files.exists(justInstalled), "Unknown installed version cannot purge APKs");
    check(!Files.exists(ownPartial), "Interrupted updater-owned transfer removed");
    UpdateCache.prune(cache.toFile(), 30, parser);
    check(!Files.exists(old) && !Files.exists(justInstalled), "Remove old and just-installed copies");
    check(Files.exists(pending), "Preserve next APK, even across failed/cancelled replacement");
    check(Files.exists(unrecognized) && Files.exists(parserFailure), "Unknown or unreadable APK left alone");
    check(Files.exists(unrelatedApk) && Files.exists(unrelatedPartial), "Unrelated cache files left alone");
    check(Files.exists(publicDownload) && Files.isSymbolicLink(symlink) && Files.isDirectory(protectedDir),
        "Do not follow links, touch directories, or touch downloads");

    check(UpdateCache.stillVerified(cache.toFile(), hash('c'), hash('c'), 1), "Current verified file remains installable");
    check(!UpdateCache.stillVerified(cache.toFile(), hash('c'), hash('d'), 1), "Changed feed digest invalidates readiness");
    check(!UpdateCache.stillVerified(cache.toFile(), hash('c'), null, 1), "Missing digest must be checked again");
    check(!UpdateCache.stillVerified(cache.toFile(), hash('c'), hash('c'), 2), "Wrong file size invalidates readiness");
    check(!UpdateCache.stillVerified(cache.toFile(), hash('b'), hash('b'), 1), "Deleted file isn't considered ready");
    check(!UpdateCache.stillVerified(cache.toFile(), hash('1'), hash('1'), 1), "Link isn't considered ready");

    UpdateCache.prune(cache.toFile(), 31, parser);
    check(!Files.exists(pending), "Clean pending archive after it becomes the installed version");
  }

  private static Path create(Path directory, String name) throws IOException {
    return Files.write(directory.resolve(name), new byte[]{1});
  }

  private static String hash(char digit) {
    return String.valueOf(digit).repeat(64);
  }

  private static void check(boolean good, String message) {
    if (!good) throw new AssertionError(message);
  }
}
