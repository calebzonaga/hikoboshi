package dev.kotoba.launcher;

import java.util.HashMap;
import java.util.Map;

public final class HomeQuickActionsTest {
  public static void main(String[] args) {
    HomeQuickActions.Slot[] slots = HomeQuickActions.Slot.values();
    if (slots.length != 4) throw new AssertionError("Expected four slots");
    String[] defaults = {"story", "dictionary", "study", "notes"};
    Map<String, String> saved = new HashMap<>();
    for (int i = 0; i < slots.length; i++) {
      HomeQuickActions.Slot slot = slots[i];
      assertEquals("builtin:" + defaults[i], HomeQuickActions.read(slot, null).encode());
      assertEquals("builtin:notes", HomeQuickActions.read(slot, "builtin:notes").encode());
      assertEquals("builtin:" + defaults[i], HomeQuickActions.read(slot, "builtin:bogus").encode());
      assertEquals("builtin:" + defaults[i], HomeQuickActions.read(slot, "app:bad value").encode());
      if (!HomeQuickActions.isPreference(slot.preference) || saved.containsKey(slot.preference))
        throw new AssertionError("Slot preference key must be valid and unique");
      saved.put(slot.preference, HomeQuickActions.installed("dev.example.app/.Main$Alias").encode());
    }
    if (HomeQuickActions.isPreference("homeQuickAction.five")) throw new AssertionError("Unknown slot key");
    for (String invalid : new String[] {"app://dev.example/.Main", "app:dev.example/", "app:dev.example/.Main/Other",
        "app:dev.example/..Main", "app:dev.example/.Main?payload", "app:dev.example/.Main\nother",
        "builtin:NOTES", "builtin:notes "}) {
      if (HomeQuickActions.parse(invalid) != null) throw new AssertionError("Accepted " + invalid);
    }
    if (HomeQuickActions.installed("x".repeat(513) + "/.Main") != null)
      throw new AssertionError("Accepted oversized component");
    saved.remove(slots[1].preference);
    assertEquals("builtin:dictionary", HomeQuickActions.read(slots[1], saved.get(slots[1].preference)).encode());
    for (HomeQuickActions.Slot slot : slots) {
      if (slot == slots[1]) continue;
      HomeQuickActions.Target target = HomeQuickActions.read(slot, saved.get(slot.preference));
      assertEquals("app:dev.example.app/dev.example.app.Main$Alias", target.encode());
      assertEquals("dev.example.app", target.packageName());
    }
    // App package and activity namespace are allowed to differ.
    assertEquals("app:dev.example.app/other.example.起動", HomeQuickActions
        .installed("dev.example.app/other.example.起動").encode());
    System.out.println("Home quick-action defaults, serialization, and isolated resets passed");
  }

  private static void assertEquals(String expected, String actual) {
    if (!expected.equals(actual)) throw new AssertionError("Expected " + expected + ", got " + actual);
  }
}
