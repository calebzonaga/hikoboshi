package dev.kotoba.launcher;

public class HomePinPolicyTest {
  public static void main(String[] args) {
    for (String pkg : new String[] {
        "com.ichi2.anki", "com.renshuu.renshuu_org", "com.spotify.music", "com.android.chrome"}) {
      check(HomePinPolicy.isDefaultPackage(pkg), "known default: " + pkg);
    }
    for (String pkg : new String[] {
        "com.example.banking", "com.example.renshuuclone", "com.ichi2.anki.clone",
        "com.spotify.music.beta", "com.chrome.beta", "", null}) {
      check(!HomePinPolicy.isDefaultPackage(pkg), "not a known default: " + pkg);
    }
    check(!HomePinPolicy.shouldWriteEdit(false, false, false), "unrelated edit while unpinned");
    check(!HomePinPolicy.shouldWriteEdit(true, true, true), "unrelated edit or toggled back");
    check(!HomePinPolicy.shouldWriteEdit(true, true, false), "live removal after opening editor");
    check(!HomePinPolicy.shouldWriteEdit(false, false, true), "live addition after opening editor");
    check(HomePinPolicy.shouldWriteEdit(false, true, false), "deliberate pin");
    check(HomePinPolicy.shouldWriteEdit(true, false, true), "deliberate unpin");
    check(!HomePinPolicy.shouldWriteEdit(false, true, true), "already pinned live");
    check(!HomePinPolicy.shouldWriteEdit(true, false, false), "already unpinned live");
    System.out.println("HomePinPolicyTest: passed");
  }

  private static void check(boolean condition, String label) {
    if (!condition) throw new AssertionError(label);
  }
}
