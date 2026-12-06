package dev.kotoba.launcher;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class OfficialUpdates {
  private static final int SIGNING = PackageManager.GET_SIGNING_CERTIFICATES;
  private static final int META_MAX = 384 * 1024;
  private static final int SUM_MAX = 24 * 1024;
  // Activities can be replaced while a worker is stopping. Serialize across their executors
  // so a new startup sweep never unlinks the previous worker's in-flight partial.
  private static final Object CACHE_LOCK = new Object();

  static final class FeedUnavailable extends IOException { }
  static final class InvalidPackage extends IOException { }

  static final class Release {
    final UpdatePolicy.ReleaseTag tag;
    final String version;
    final URI apk, checksums;
    final long size;
    final String sha256;
    Release(UpdatePolicy.ReleaseTag tag, URI apk, long size, String sha256, URI checksums) {
      this.tag = tag;
      this.version = tag.version;
      this.apk = apk;
      this.size = size;
      this.sha256 = sha256;
      this.checksums = checksums;
    }

    String label() { return tag.label(); }
  }

  private OfficialUpdates() {}

  static PackageInfo installed(Context context) throws PackageManager.NameNotFoundException {
    return context.getPackageManager().getPackageInfo(context.getPackageName(), SIGNING);
  }

  static boolean isOfficial(PackageInfo info) {
    if (info == null || !UpdatePolicy.PACKAGE.equals(info.packageName) || info.signingInfo == null)
      return false;
    Signature[] signers = info.signingInfo.getApkContentsSigners();
    return signers != null && signers.length == 1 &&
        UpdatePolicy.CERT.equals(hex(digest().digest(signers[0].toByteArray())));
  }

  static Release check(String installedVersion, UpdatePolicy.Track track, BooleanSupplier cancelled)
      throws IOException {
    Release stable = null;
    try {
      stable = parse(new JSONObject(small(URI.create(UpdatePolicy.FEED), true, META_MAX, cancelled)),
          installedVersion, UpdatePolicy.Track.STABLE);
    } catch (FeedUnavailable unavailable) {
      if (track == UpdatePolicy.Track.STABLE) throw unavailable;
    } catch (JSONException | IllegalArgumentException invalid) {
      throw new IOException("Invalid official release response", invalid);
    }
    if (track == UpdatePolicy.Track.STABLE) return stable;

    try {
      JSONArray recent = new JSONArray(small(URI.create(UpdatePolicy.PREVIEW_FEED), true,
          META_MAX, cancelled));
      return parseRecent(recent, installedVersion, stable, cancelled);
    } catch (JSONException | IllegalArgumentException invalid) {
      throw new IOException("Invalid official preview response", invalid);
    }
  }

  static Release parseRecent(JSONArray recent, String installedVersion, Release stable,
      BooleanSupplier cancelled) throws IOException {
    Release best = stable;
    for (int index = 0; index < Math.min(recent.length(), UpdatePolicy.PREVIEW_SCAN_LIMIT); index++) {
      cancellation(cancelled);
      try {
        Release candidate = parse(recent.getJSONObject(index), installedVersion, UpdatePolicy.Track.BETA);
        if (candidate != null && UpdatePolicy.outranks(candidate.tag, best == null ? null : best.tag))
          best = candidate;
      } catch (IOException | JSONException | IllegalArgumentException invalidEntry) {
        // Ignore unrelated, malformed or incomplete releases, not the rest of the public list.
      }
    }
    return best;
  }

  static Release parse(JSONObject release, String installedVersion, UpdatePolicy.Track track)
      throws JSONException, IOException {
    if (!Boolean.FALSE.equals(release.opt("draft"))
        || !(release.opt("prerelease") instanceof Boolean)) return null;
    boolean prerelease = release.getBoolean("prerelease");
    if (prerelease && track == UpdatePolicy.Track.STABLE) return null;
    UpdatePolicy.ReleaseTag tag = UpdatePolicy.tag(release.getString("tag_name"), prerelease);
    if (tag == null) throw new IOException("Invalid release tag");
    if (!UpdatePolicy.offers(track, installedVersion, tag)) return null;
    JSONArray assets = release.getJSONArray("assets");
    if (assets.length() > 64) throw new IOException("Too many release assets");
    URI apk = null, sums = null;
    long size = 0;
    String sha = null;
    String name = UpdatePolicy.fileName(tag.version);
    for (int i = 0; i < assets.length(); i++) {
      JSONObject asset = assets.getJSONObject(i);
      String assetName = asset.optString("name");
      if (!name.equals(assetName) && !"SHA256SUMS".equals(assetName)) continue;
      if (!"uploaded".equals(asset.optString("state"))) throw new IOException("Release asset not ready");
      URI url = URI.create(asset.getString("browser_download_url"));
      if (!UpdatePolicy.assetUriForTag(url, tag, assetName)) throw new IOException("Invalid asset URL");
      if (name.equals(assetName)) {
        if (apk != null) throw new IOException("Duplicate APK asset");
        apk = url;
        size = asset.getLong("size");
        if (size <= 0 || size > UpdatePolicy.MAX_APK) throw new IOException("Invalid APK size");
        String digest = asset.isNull("digest") ? "" : asset.getString("digest");
        if (!digest.isEmpty()) {
          if (!digest.startsWith("sha256:") || !UpdatePolicy.hash(digest.substring(7)))
            throw new IOException("Invalid release digest");
          sha = digest.substring(7);
        }
      } else {
        if (sums != null) throw new IOException("Duplicate checksum asset");
        sums = url;
      }
    }
    if (apk == null || (sha == null && sums == null)) throw new IOException("Release assets unavailable");
    return new Release(tag, apk, size, sha, sums);
  }

  static String checksum(String document, String version) throws IOException {
    Pattern match = Pattern.compile("^([0-9a-f]{64})[ \\t]+\\*?" +
        Pattern.quote(UpdatePolicy.fileName(version)) + "$");
    String result = null;
    for (String line : document.split("\\r?\\n")) {
      Matcher item = match.matcher(line);
      if (!item.matches()) continue;
      if (result != null) throw new IOException("Ambiguous release checksum");
      result = item.group(1);
    }
    if (result == null) throw new IOException("Missing release checksum");
    return result;
  }

  static void cleanCache(Context context) {
    synchronized (CACHE_LOCK) {
      cleanCacheLocked(context);
    }
  }

  private static void cleanCacheLocked(Context context) {
    try {
      PackageManager packages = context.getPackageManager();
      long installedCode = 0L;
      try {
        installedCode = packages.getPackageInfo(context.getPackageName(), 0).getLongVersionCode();
      } catch (PackageManager.NameNotFoundException unavailable) {
        // The version is unknown; only our abandoned transfers are eligible.
      }
      UpdateCache.prune(UpdateFileProvider.directory(context), installedCode, file -> {
        // Cleanup needs only the archive package and version; it does not trust or
        // expose a file. Downloads still verify SHA-256 and signer independently.
        PackageInfo archive = packages.getPackageArchiveInfo(file.getPath(), 0);
        return archive != null && UpdatePolicy.PACKAGE.equals(archive.packageName)
            ? archive.getLongVersionCode() : 0L;
      });
    } catch (RuntimeException unavailable) {
      // Cleanup is best-effort. Unknown versions and failed deletes never block updates.
    }
  }

  static String download(Context context, Release release, BooleanSupplier cancelled) throws IOException {
    synchronized (CACHE_LOCK) {
      cancellation(cancelled);
      cleanCacheLocked(context);
      return downloadLocked(context, release, cancelled);
    }
  }

  private static String downloadLocked(Context context, Release release, BooleanSupplier cancelled)
      throws IOException {
    String sha = releaseDigest(release, cancelled);
    File target = UpdateFileProvider.file(context, sha);
    File directory = target.getParentFile();
    if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Update storage unavailable");
    if (target.isFile() && target.length() == release.size && sha.equals(hashFile(target, cancelled))) {
      verifyArchive(context, target, release.version);
      cancellation(cancelled);
      return sha;
    }
    if (directory.getUsableSpace() < release.size + 8L * 1024 * 1024)
      throw new IOException("Insufficient space for update");
    File temp = File.createTempFile("download-", ".partial", directory);
    try {
      MessageDigest digest = digest();
      try (FileOutputStream stream = new FileOutputStream(temp)) {
        if (fetch(release.apk, false, release.size, cancelled, stream, digest) != release.size)
          throw new InvalidPackage();
        stream.getFD().sync();
      }
      cancellation(cancelled);
      if (!sha.equals(hex(digest.digest()))) throw new InvalidPackage();
      // Use an APK suffix for Android's package parser. Never grant a URI before the checks pass.
      if (!temp.renameTo(target)) throw new IOException("Could not stage update");
      try {
        verifyArchive(context, target, release.version);
        cancellation(cancelled);
        return sha;
      } catch (IOException | RuntimeException unsafe) {
        target.delete();
        throw unsafe;
      }
    } finally {
      temp.delete();
    }
  }

  static String releaseDigest(Release release, BooleanSupplier cancelled) throws IOException {
    return release.sha256 != null ? release.sha256
        : checksum(small(release.checksums, false, SUM_MAX, cancelled), release.version);
  }

  static boolean reverify(Context context, VerifiedUpdateTicket ticket, BooleanSupplier cancelled)
      throws IOException {
    synchronized (CACHE_LOCK) {
      cancellation(cancelled);
      boolean valid = ticket.verify(UpdateFileProvider.file(context, ticket.digest),
          file -> hashFile(file, cancelled), file -> verifyArchive(context, file, ticket.tag.version));
      cancellation(cancelled);
      return valid;
    }
  }

  static boolean archiveMatches(PackageInfo current, PackageInfo archive, String version) {
    return isOfficial(current) && isOfficial(archive) && version.equals(archive.versionName)
        && UpdatePolicy.newerArchive(current.versionName, current.getLongVersionCode(),
            archive.versionName, archive.getLongVersionCode());
  }

  private static void verifyArchive(Context context, File file, String version) throws IOException {
    PackageInfo current;
    try {
      current = installed(context);
    } catch (PackageManager.NameNotFoundException unavailable) {
      throw new InvalidPackage();
    }
    PackageInfo archive = archiveInfo(context, file);
    if (!archiveMatches(current, archive, version)) throw new InvalidPackage();
  }

  static PackageInfo archiveInfo(Context context, File file) {
    // Android 10's archive parser collects and verifies certificates only with GET_SIGNATURES.
    // Request both flags, but read only SigningInfo's current signers for the comparison.
    return context.getPackageManager().getPackageArchiveInfo(file.getPath(),
        SIGNING | PackageManager.GET_SIGNATURES);
  }

  private static String small(URI uri, boolean feed, int max, BooleanSupplier cancelled) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    fetch(uri, feed, max, cancelled, out, null);
    return out.toString(StandardCharsets.UTF_8.name());
  }

  private static long fetch(URI source, boolean feed, long max, BooleanSupplier cancelled,
      OutputStream out, MessageDigest digest) throws IOException {
    URI next = source;
    long startNanos = System.nanoTime();
    long budgetNanos = (feed || max <= SUM_MAX ? 20L : 300L) * 1_000_000_000L;
    BooleanSupplier bounded = () -> cancelled.getAsBoolean()
        || System.nanoTime() - startNanos >= budgetNanos;
    for (int redirect = 0; redirect <= 3; redirect++) {
      cancellation(bounded);
      HttpURLConnection connection = (HttpURLConnection) next.toURL().openConnection();
      try {
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(6500);
        connection.setReadTimeout(10000);
        connection.setRequestProperty("User-Agent", "Hikoboshi-Android-Updater");
        connection.setRequestProperty("Accept", feed ? "application/vnd.github+json" : "application/octet-stream");
        if (feed) connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
        int status = connection.getResponseCode();
        if (!feed && (status == 301 || status == 302 || status == 303 || status == 307 || status == 308)) {
          String location = connection.getHeaderField("Location");
          if (location == null) throw new IOException("Missing release redirect");
          next = next.resolve(location);
          if (!UpdatePolicy.cdnUri(next)) throw new IOException("Unexpected release redirect");
          continue;
        }
        if (feed && status == 404) throw new FeedUnavailable();
        if (status != HttpURLConnection.HTTP_OK || connection.getContentLengthLong() > max)
          throw new IOException("Release request failed");
        try (InputStream stream = connection.getInputStream()) {
          return copy(stream, max, bounded, out, digest);
        }
      } finally {
        connection.disconnect();
      }
    }
    throw new IOException("Too many release redirects");
  }

  static long copy(InputStream stream, long max, BooleanSupplier cancelled, OutputStream out,
      MessageDigest digest) throws IOException {
    byte[] buffer = new byte[32 * 1024];
    long total = 0;
    while (true) {
      cancellation(cancelled);
      int n = stream.read(buffer);
      if (n == -1) return total;
      total += n;
      if (total > max) throw new IOException("Response too large");
      out.write(buffer, 0, n);
      if (digest != null) digest.update(buffer, 0, n);
    }
  }

  private static void cancellation(BooleanSupplier cancelled) throws IOException {
    if (Thread.currentThread().isInterrupted() || cancelled.getAsBoolean())
      throw new InterruptedIOException("Update cancelled");
  }

  private static String hashFile(File file, BooleanSupplier cancelled) throws IOException {
    MessageDigest digest = digest();
    try (InputStream input = new java.io.FileInputStream(file)) {
      copy(input, UpdatePolicy.MAX_APK, cancelled, new OutputStream() {
        @Override public void write(int ignored) {}
        @Override public void write(byte[] bytes, int offset, int length) {}
      }, digest);
    }
    return hex(digest.digest());
  }

  private static MessageDigest digest() {
    try {
      return MessageDigest.getInstance("SHA-256");
    } catch (NoSuchAlgorithmException impossible) {
      throw new AssertionError(impossible);
    }
  }

  private static String hex(byte[] data) {
    StringBuilder result = new StringBuilder(data.length * 2);
    for (byte item : data) result.append(String.format(Locale.ROOT, "%02x", item & 0xff));
    return result.toString();
  }
}
