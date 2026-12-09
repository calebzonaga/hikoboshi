package dev.kotoba.launcher;

import android.content.SharedPreferences;
import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.json.JSONException;

public final class RenshuuBackupCapacityTest {
  public static void main(String[] args) throws Exception {
    Instant stamp = Instant.parse("2026-12-08T20:44:50.123456789Z");
    Map<String, Object> prefs = new LinkedHashMap<>();
    Set<String> mark = Set.of("生物|せいぶつ");
    Set<String> existing = new HashSet<>(Set.of("学校|がっこう"));
    prefs.put("known", existing);
    prefs.put("name", "猫🐈\n\"\\");
    prefs.put("updatePolicySecret", "not in backup");
    SharedPreferences shared = (SharedPreferences) Proxy.newProxyInstance(
        RenshuuBackupCapacityTest.class.getClassLoader(), new Class<?>[] {SharedPreferences.class},
        (proxy, method, actual) -> {
          if (!method.getName().equals("getAll")) throw new AssertionError("Unexpected preference call");
          return prefs;
        });
    Map<String, Object> snapshot = LocalBackup.backupSnapshot(shared);
    prefs.put("updatePolicySecret", "changed; still not in backup");
    if (!snapshot.equals(LocalBackup.backupSnapshot(shared)) || snapshot.containsKey("updatePolicySecret"))
      throw new AssertionError("Non-backup preference invalidated the backup snapshot");
    existing.add("生物|なまもの");
    if (snapshot.equals(LocalBackup.backupSnapshot(shared))
        || !snapshot.get("known").equals(Set.of("学校|がっこう"))) {
      throw new AssertionError("Known set change not detected or aliased the snapshot");
    }
    existing.remove("生物|なまもの");

    Map<String, Object> candidate = new LinkedHashMap<>(snapshot);
    candidate.put("known", mark);
    int filler = LocalBackup.MAX_BYTES - LocalBackup.encodeSnapshot(candidate, stamp).length;
    candidate.put("name", candidate.get("name") + "x".repeat(filler));
    if (LocalBackup.encodeSnapshot(candidate, stamp).length != LocalBackup.MAX_BYTES)
      throw new AssertionError("Encoded escaped UTF-8 boundary");
    candidate.put("known", existing);
    LocalBackup.validateKnownReplacement(candidate, mark, stamp);
    if (!candidate.get("known").equals(existing))
      throw new AssertionError("Replacement mutated caller's snapshot");
    candidate.put("name", candidate.get("name") + "x");
    try {
      LocalBackup.validateKnownReplacement(candidate, mark, stamp);
      throw new AssertionError("Oversized full backup unexpectedly accepted");
    } catch (LocalBackup.TooLarge expected) {
      // One actual encoded byte over the real backup envelope.
    }

    Set<String> max = new HashSet<>();
    for (int i = 0; i < LocalBackup.MAX_SET_ENTRIES; i++) max.add("字" + i + "|じ");
    LocalBackup.validateKnownReplacement(snapshot, max, stamp);
    max.add("別|べつ");
    try {
      LocalBackup.validateKnownReplacement(snapshot, max, stamp);
      throw new AssertionError("Over-cap known set unexpectedly accepted");
    } catch (LocalBackup.TooLarge wrongGuard) {
      throw new AssertionError("Expected independent known-count guard", wrongGuard);
    } catch (JSONException expected) {
      // Term count and encoded byte limit are independent.
    }
    System.out.println("Renshuu exact backup bytes, 5000 known keys, and snapshot isolation passed");
  }
}
