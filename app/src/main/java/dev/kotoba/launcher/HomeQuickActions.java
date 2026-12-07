package dev.kotoba.launcher;

import java.util.regex.Pattern;

/** Stable preference keys and serialization for Home's four independently assigned tiles. */
final class HomeQuickActions {
  private static final Pattern NAME = Pattern.compile(
      "[\\p{L}_$][\\p{L}\\p{N}_$]*(?:\\.[\\p{L}_$][\\p{L}\\p{N}_$]*)*");

  enum BuiltIn {
    STORY("story", "読む", "よむ", "本", "Book library. Hold to examine or look up words in pasted text."),
    DICTIONARY("dictionary", "辞書", "じしょ", "字", "Dictionary"),
    STUDY("study", "学ぶ", "まなぶ", "学", "Study apps"),
    NOTES("notes", "メモ", "", "記", "Notes");

    final String id, title, reading, glyph, english;
    final Target target;
    BuiltIn(String id, String title, String reading, String glyph, String english) {
      this.id = id;
      this.title = title;
      this.reading = reading;
      this.glyph = glyph;
      this.english = english;
      this.target = new Target(this, null);
    }
  }

  enum Slot {
    ONE("one", BuiltIn.STORY),
    TWO("two", BuiltIn.DICTIONARY),
    THREE("three", BuiltIn.STUDY),
    FOUR("four", BuiltIn.NOTES);

    final String preference;
    final BuiltIn original;
    Slot(String id, BuiltIn original) {
      this.preference = "homeQuickAction." + id;
      this.original = original;
    }
  }

  static final class Target {
    final BuiltIn builtIn;
    final String component;
    private Target(BuiltIn builtIn, String component) {
      this.builtIn = builtIn;
      this.component = component;
    }

    String encode() { return builtIn != null ? "builtin:" + builtIn.id : "app:" + component; }
    String packageName() {
      return component == null ? "" : component.substring(0, component.indexOf('/'));
    }
  }

  static Target read(Slot slot, String stored) {
    Target target = parse(stored);
    return target == null ? builtIn(slot.original) : target;
  }

  static Target builtIn(BuiltIn action) { return action.target; }

  static Target installed(String component) {
    if (component == null || component.length() > 512) return null;
    int slash = component.indexOf('/');
    if (slash <= 0 || slash == component.length() - 1) return null;
    String pkg = component.substring(0, slash), cls = component.substring(slash + 1);
    if (cls.startsWith(".")) cls = pkg + cls;
    return pkg.length() + cls.length() < 512
        && NAME.matcher(pkg).matches() && NAME.matcher(cls).matches()
        ? new Target(null, pkg + "/" + cls) : null;
  }

  static Target parse(String stored) {
    if (stored == null || stored.length() > 516) return null;
    if (stored.startsWith("app:")) return installed(stored.substring(4));
    if (stored.startsWith("builtin:"))
      for (BuiltIn action : BuiltIn.values())
        if (stored.substring(8).equals(action.id)) return builtIn(action);
    return null;
  }

  static boolean isPreference(String key) {
    for (Slot slot : Slot.values()) if (slot.preference.equals(key)) return true;
    return false;
  }

  private HomeQuickActions() {}
}
