package dev.kotoba.launcher;

import android.content.SharedPreferences;
import java.util.Map;

/** Android preference adapter. Call all storage methods on an IO worker. */
final class MemoTimeline extends MemoTimelineData {
  MemoTimeline(SharedPreferences prefs) {
    super(new Persistence() {
      @Override public Record load() {
        return fromPreferences(prefs.getAll());
      }

      @Override public boolean save(Record record) {
        SharedPreferences.Editor editor = prefs.edit();
        put(editor, record);
        return editor.commit();
      }
    });
  }

  static Record fromPreferences(Map<String, ?> entries) {
    return new Record(preferenceString(entries, PREF), preferenceString(entries, LEGACY_NOTE));
  }

  private static String preferenceString(Map<String, ?> entries, String key) {
    Object value = entries.get(key);
    if (value == null || value instanceof String) return (String) value;
    throw new IllegalStateException("Invalid timeline preference type");
  }

  static void put(SharedPreferences.Editor editor, Record record) {
    if (record.timeline == null) editor.remove(PREF);
    else editor.putString(PREF, record.timeline);
    if (record.note == null) editor.remove(LEGACY_NOTE);
    else editor.putString(LEGACY_NOTE, record.note);
  }
}
