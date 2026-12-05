package dev.kotoba.launcher;

import java.net.URI;

public final class UpdatePolicyTest {
  public static void main(String[] args) {
    assertTrue(UpdatePolicy.newer("0.2.24", "0.2.25"));
    assertTrue(UpdatePolicy.newer("0.2.9", "0.2.10"));
    assertTrue(UpdatePolicy.newer("0.9.99", "1.0.0"));
    assertFalse(UpdatePolicy.newer("0.2.25", "0.2.25"));
    assertFalse(UpdatePolicy.newer("0.2.25", "0.2.24"));
    assertFalse(UpdatePolicy.newer("0.2.25", "0.2.26-beta"));
    assertFalse(UpdatePolicy.newer("0.2.25", "0.02.26"));
    assertFalse(UpdatePolicy.newer("0.2.25", "0.2.2147483647"));
    assertFalse(UpdatePolicy.newer(null, "0.2.26"));

    String version = "0.2.26";
    String name = UpdatePolicy.fileName(version);
    String path = "/calebzonaga/hikoboshi/releases/download/v" + version + "/" + name;
    assertTrue(UpdatePolicy.assetUri(URI.create("https://github.com" + path), version, name));
    assertFalse(UpdatePolicy.assetUri(URI.create("https://github.com" + path + "?x=1"), version, name));
    assertFalse(UpdatePolicy.assetUri(URI.create("https://github.com:444" + path), version, name));
    assertFalse(UpdatePolicy.assetUri(URI.create("https://evil.example" + path), version, name));
    assertFalse(UpdatePolicy.assetUri(URI.create("http://github.com" + path), version, name));
    assertFalse(UpdatePolicy.assetUri(URI.create("https://github.com" + path.replace("/hikoboshi/", "/other/")),
        version, name));
    assertFalse(UpdatePolicy.assetUri(URI.create("https://github.com" + path.replace("0.2.26/", "0.2.27/")),
        version, name));
    assertTrue(UpdatePolicy.cdnUri(URI.create("https://release-assets.githubusercontent.com/path?auth=opaque")));
    assertFalse(UpdatePolicy.cdnUri(URI.create("https://release-assets.githubusercontent.com.evil.tld/a")));
    assertFalse(UpdatePolicy.cdnUri(URI.create("https://user@release-assets.githubusercontent.com/a")));
    assertFalse(UpdatePolicy.cdnUri(URI.create("https://raw.githubusercontent.com/a")));
    assertFalse(UpdatePolicy.cdnUri(URI.create("file:///tmp/a.apk")));
    assertTrue(UpdatePolicy.hash("0".repeat(64)));
    assertFalse(UpdatePolicy.hash("../" + "0".repeat(64)));

    long now = 200_000_000L;
    assertTrue(UpdatePolicy.checkDue(now, 0, 0));
    assertFalse(UpdatePolicy.checkDue(now, now - 1, 0));
    assertFalse(UpdatePolicy.checkDue(now, 0, now - UpdatePolicy.DAY_MS + 1));
    assertTrue(UpdatePolicy.checkDue(now, now - UpdatePolicy.RETRY_MS, now - UpdatePolicy.DAY_MS));
    assertTrue(UpdatePolicy.checkDue(now, now + 100, now + 100));
    System.out.println("Update policy: version ordering, release URLs, HTTPS redirects and foreground cadence passed");
  }

  private static void assertTrue(boolean value) {
    if (!value) throw new AssertionError();
  }

  private static void assertFalse(boolean value) { assertTrue(!value); }
}
