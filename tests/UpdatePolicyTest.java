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
    assertTrue(UpdatePolicy.newerArchive("0.2.32", 34, "0.2.33", 35));
    assertFalse(UpdatePolicy.newerArchive("0.2.32", 35, "0.2.33", 35));
    assertFalse(UpdatePolicy.newerArchive("0.2.32", 36, "0.2.33", 35));
    assertFalse(UpdatePolicy.newerArchive("0.2.33", 35, "0.2.32", 36));
    assertFalse(UpdatePolicy.newerArchive("0.2.33", 35, "0.2.33", 36));

    // A Beta metadata check can issue a second request after the stable one returns.
    // It cannot do so if the display sleeps while the Activity is still foregrounded.
    assertFalse(UpdatePolicy.metadataCancelled(3, 3, true, true, false, true));
    assertTrue(UpdatePolicy.metadataCancelled(3, 3, true, false, false, true));
    assertTrue(UpdatePolicy.metadataCancelled(3, 3, true, false, true, true));
    assertTrue(UpdatePolicy.metadataCancelled(3, 3, false, true, true, true));
    assertTrue(UpdatePolicy.metadataCancelled(3, 5, true, true, true, true));
    assertTrue(UpdatePolicy.metadataCancelled(3, 3, true, true, false, false));
    assertFalse(UpdatePolicy.metadataCancelled(3, 3, true, true, true, false));

    // Stable → Beta → Stable: discard the old worker without throttling the new check.
    long startedAt = 7_200_500L;
    assertFalse(UpdatePolicy.checkDue(startedAt + 1, startedAt, 0));
    long restored = UpdatePolicy.attemptAfterCancelledSwitch(startedAt, startedAt, 0);
    assertTrue(UpdatePolicy.checkDue(startedAt + 1, restored, 0));
    assertTrue(UpdatePolicy.attemptAfterCancelledSwitch(startedAt + 1, startedAt, 50) == startedAt + 1);
    assertTrue(UpdatePolicy.attemptAfterCancelledSwitch(startedAt, startedAt, 50) == 50);
    assertFalse(UpdatePolicy.checkDue(startedAt + 1, restored, startedAt - 5));

    UpdatePolicy.Track stable = UpdatePolicy.Track.STABLE, beta = UpdatePolicy.Track.BETA;
    assertTrue(UpdatePolicy.Track.fromPreference(null) == stable);
    assertTrue(UpdatePolicy.Track.fromPreference("unknown") == stable);
    assertTrue(UpdatePolicy.Track.fromPreference("beta") == beta);
    assertTrue("attempt".equals(stable.preferenceKey("attempt")));
    assertTrue("beta_attempt".equals(beta.preferenceKey("attempt")));
    UpdatePolicy.ReleaseTag preview = UpdatePolicy.tag("v0.2.33-beta.1", true);
    UpdatePolicy.ReleaseTag newerPreview = UpdatePolicy.tag("v0.2.33-beta.10", true);
    UpdatePolicy.ReleaseTag sameStable = UpdatePolicy.tag("v0.2.33", false);
    UpdatePolicy.ReleaseTag oldStable = UpdatePolicy.tag("v0.2.32", false);
    assertTrue(preview != null && preview.preview() && preview.version.equals("0.2.33")
        && preview.label().equals("0.2.33-beta.1"));
    assertTrue(UpdatePolicy.offers(beta, "0.2.32", preview));
    assertFalse(UpdatePolicy.offers(stable, "0.2.32", preview));
    assertTrue(UpdatePolicy.offers(stable, "0.2.32", sameStable));
    assertFalse(UpdatePolicy.offers(beta, "0.2.33", newerPreview));
    assertFalse(UpdatePolicy.offers(stable, "0.2.33", oldStable));
    assertFalse(UpdatePolicy.offers(beta, "0.2.33", sameStable));
    assertFalse(UpdatePolicy.offers(beta, "0.2.32", null));
    assertTrue(UpdatePolicy.outranks(preview, oldStable));
    assertTrue(UpdatePolicy.outranks(sameStable, newerPreview));
    assertTrue(UpdatePolicy.outranks(newerPreview, preview));
    assertFalse(UpdatePolicy.outranks(preview, newerPreview));
    assertFalse(UpdatePolicy.outranks(newerPreview, sameStable));
    assertFalse(UpdatePolicy.outranks(newerPreview, newerPreview));
    assertTrue(UpdatePolicy.tag("v0.2.33-beta.1", false) == null);
    assertTrue(UpdatePolicy.tag("v0.2.33", true) == null);
    assertTrue(UpdatePolicy.tag("v0.2.33-beta", true) == null);
    assertTrue(UpdatePolicy.tag("v0.2.33-beta.0", true) == null);
    assertTrue(UpdatePolicy.tag("v0.2.33-beta.02", true) == null);
    assertTrue(UpdatePolicy.tag("v0.2.33-beta.1/extra", true) == null);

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
    String previewName = UpdatePolicy.fileName(preview.version);
    URI previewRoot = URI.create("https://github.com/calebzonaga/hikoboshi/releases/download/v0.2.33-beta.1/");
    assertTrue(UpdatePolicy.assetUriForTag(previewRoot.resolve(previewName), preview, previewName));
    assertTrue(UpdatePolicy.assetUriForTag(previewRoot.resolve("SHA256SUMS"), preview, "SHA256SUMS"));
    assertFalse(UpdatePolicy.assetUriForTag(previewRoot.resolve(previewName), sameStable, previewName));
    assertFalse(UpdatePolicy.assetUriForTag(previewRoot.resolve(previewName), newerPreview, previewName));
    assertFalse(UpdatePolicy.assetUriForTag(previewRoot.resolve("Hikoboshi-0.2.33-beta.1-standalone.apk"),
        preview, "Hikoboshi-0.2.33-beta.1-standalone.apk"));
    assertFalse(UpdatePolicy.assetUriForTag(URI.create(previewRoot + previewName + "?x=1"),
        preview, previewName));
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
    System.out.println("Update policy: Stable/Beta isolation, version/code ordering, official assets, HTTPS and cadence passed");
  }

  private static void assertTrue(boolean value) {
    if (!value) throw new AssertionError();
  }

  private static void assertFalse(boolean value) { assertTrue(!value); }
}
