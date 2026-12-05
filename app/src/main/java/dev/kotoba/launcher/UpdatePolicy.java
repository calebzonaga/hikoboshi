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
  static final String RELEASES = "https://github.com/" + REPOSITORY + "/releases";
  static final long MAX_APK = 120_000_000L;
  static final long DAY_MS = 86_400_000L;
  static final long RETRY_MS = 3_600_000L;
  private static final Pattern VERSION = Pattern.compile(
      "(0|[1-9][0-9]{0,8})\\.(0|[1-9][0-9]{0,8})\\.(0|[1-9][0-9]{0,8})");
  private static final Pattern HEX = Pattern.compile("[0-9a-f]{64}");

  private UpdatePolicy() {}

  static boolean checkDue(long now, long lastAttempt, long lastSuccess) {
    return elapsed(now, lastAttempt, RETRY_MS) && elapsed(now, lastSuccess, DAY_MS);
  }

  private static boolean elapsed(long now, long previous, long interval) {
    return previous <= 0 || previous > now || now - previous >= interval;
  }

  static boolean version(String value) { return value != null && VERSION.matcher(value).matches(); }

  static boolean newer(String installed, String candidate) {
    if (!version(installed) || !version(candidate)) return false;
    Matcher current = VERSION.matcher(installed), next = VERSION.matcher(candidate);
    current.matches();
    next.matches();
    for (int i = 1; i <= 3; i++) {
      int order = Integer.compare(Integer.parseInt(next.group(i)), Integer.parseInt(current.group(i)));
      if (order != 0) return order > 0;
    }
    return false;
  }

  static String fileName(String version) { return "Hikoboshi-" + version + "-standalone.apk"; }

  static boolean hash(String value) { return value != null && HEX.matcher(value).matches(); }

  static boolean assetUri(URI uri, String version, String name) {
    return version(version) && secure(uri) && "github.com".equalsIgnoreCase(uri.getHost())
        && uri.getRawQuery() == null
        && ("/" + REPOSITORY + "/releases/download/v" + version + "/" + name)
            .equals(uri.getRawPath())
        && (fileName(version).equals(name) || "SHA256SUMS".equals(name));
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
