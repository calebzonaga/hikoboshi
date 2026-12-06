package dev.kotoba.launcher;

import java.net.URI;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Validation for the official standalone feed; independent of Android and network I/O. */
final class UpdatePolicy {
  static final String REPOSITORY = "calebzonaga/hikoboshi";
  static final String PACKAGE = "dev.kotoba.launcher.next";
  static final String CERT = "7586f198afc85144eadfa121d24da8ac31b5cf2d01aca6ec5db872391f4532cd";
  static final String FEED = "https://api.github.com/repos/" + REPOSITORY + "/releases/latest";
  static final int PREVIEW_SCAN_LIMIT = 12;
  static final String PREVIEW_FEED = "https://api.github.com/repos/" + REPOSITORY
      + "/releases?per_page=" + PREVIEW_SCAN_LIMIT;
  static final String RELEASES = "https://github.com/" + REPOSITORY + "/releases";
  static final long MAX_APK = 120_000_000L;
  static final long DAY_MS = 86_400_000L;
  static final long RETRY_MS = 3_600_000L;
  private static final Pattern VERSION = Pattern.compile(
      "(0|[1-9][0-9]{0,8})\\.(0|[1-9][0-9]{0,8})\\.(0|[1-9][0-9]{0,8})");
  private static final Pattern PREVIEW_TAG = Pattern.compile("v(" + VERSION.pattern()
      + ")-beta\\.([1-9][0-9]{0,8})");
  private static final Pattern HEX = Pattern.compile("[0-9a-f]{64}");

  private UpdatePolicy() {}

  enum Track {
    STABLE("stable"), BETA("beta");

    final String value;
    Track(String value) { this.value = value; }
    static Track fromPreference(String value) { return BETA.value.equals(value) ? BETA : STABLE; }
    // Keep the existing Stable deadlines and announcements for upgrading installs.
    String preferenceKey(String key) { return this == BETA ? "beta_" + key : key; }
    boolean permits(ReleaseTag tag) { return tag != null && (this == BETA || !tag.preview()); }
  }

  static final class ReleaseTag {
    final String tag, version;
    private final int betaNumber;

    private ReleaseTag(String tag, String version, int betaNumber) {
      this.tag = tag;
      this.version = version;
      this.betaNumber = betaNumber;
    }

    boolean preview() { return betaNumber > 0; }
    String label() { return tag.substring(1); }
  }

  static ReleaseTag tag(String value, boolean prerelease) {
    if (value == null || !value.startsWith("v")) return null;
    if (!prerelease) {
      String normal = value.substring(1);
      return version(normal) ? new ReleaseTag(value, normal, 0) : null;
    }
    Matcher beta = PREVIEW_TAG.matcher(value);
    return beta.matches() ? new ReleaseTag(value, beta.group(1), Integer.parseInt(beta.group(5))) : null;
  }

  static boolean offers(Track track, String installed, ReleaseTag candidate) {
    // The installed manifest does not identify a beta ordinal. A repeat preview or a
    // stable build of the same numeric version cannot be offered reliably before download.
    return track.permits(candidate) && newer(installed, candidate.version);
  }

  static boolean outranks(ReleaseTag candidate, ReleaseTag current) {
    if (current == null) return true;
    int order = compareVersions(candidate.version, current.version);
    if (order != 0) return order > 0;
    if (candidate.preview() != current.preview()) return !candidate.preview();
    return candidate.betaNumber > current.betaNumber;
  }

  static boolean metadataCancelled(long epoch, long currentEpoch, boolean foreground,
      boolean interactive, boolean manual, boolean automatic) {
    return epoch != currentEpoch || !foreground || !interactive || (!manual && !automatic);
  }

  static long attemptAfterCancelledSwitch(long recorded, long started, long previous) {
    // A canceled worker can undo only the attempt marker it wrote itself.
    return recorded == started ? previous : recorded;
  }

  static boolean checkDue(long now, long lastAttempt, long lastSuccess) {
    return elapsed(now, lastAttempt, RETRY_MS) && elapsed(now, lastSuccess, DAY_MS);
  }

  private static boolean elapsed(long now, long previous, long interval) {
    return previous <= 0 || previous > now || now - previous >= interval;
  }

  static boolean version(String value) { return value != null && VERSION.matcher(value).matches(); }

  static boolean newer(String installed, String candidate) {
    return version(installed) && version(candidate) && compareVersions(candidate, installed) > 0;
  }

  static boolean newerArchive(String installed, long installedCode, String candidate, long candidateCode) {
    return candidateCode > installedCode && newer(installed, candidate);
  }

  private static int compareVersions(String candidate, String installed) {
    Matcher current = VERSION.matcher(installed), next = VERSION.matcher(candidate);
    current.matches();
    next.matches();
    for (int i = 1; i <= 3; i++) {
      int order = Integer.compare(Integer.parseInt(next.group(i)), Integer.parseInt(current.group(i)));
      if (order != 0) return order;
    }
    return 0;
  }

  static String fileName(String version) { return "Hikoboshi-" + version + "-standalone.apk"; }

  static boolean hash(String value) { return value != null && HEX.matcher(value).matches(); }

  static boolean assetUri(URI uri, String version, String name) {
    return assetUriForTag(uri, tag("v" + version, false), name);
  }

  static boolean assetUriForTag(URI uri, ReleaseTag tag, String name) {
    return tag != null && secure(uri) && "github.com".equalsIgnoreCase(uri.getHost())
        && uri.getRawQuery() == null
        && ("/" + REPOSITORY + "/releases/download/" + tag.tag + "/" + name)
            .equals(uri.getRawPath())
        && (fileName(tag.version).equals(name) || "SHA256SUMS".equals(name));
  }

  static boolean cdnUri(URI uri) {
    return secure(uri) && ("release-assets.githubusercontent.com".equalsIgnoreCase(uri.getHost())
        || "objects.githubusercontent.com".equalsIgnoreCase(uri.getHost()));
  }

  private static boolean secure(URI uri) {
    return uri != null && "https".equalsIgnoreCase(uri.getScheme())
        && uri.getHost() != null && uri.getRawUserInfo() == null && uri.getRawFragment() == null
        && (uri.getPort() == -1 || uri.getPort() == 443);
  }
}
