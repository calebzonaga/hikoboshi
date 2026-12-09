package dev.kotoba.launcher;

import android.content.SharedPreferences;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.*;
import org.json.*;

final class LocalBackup {
  static final int MAX_BYTES = 2_000_000;
  private static final int MAX_SAVED_WORDS = 4000;
  static final int MAX_SET_ENTRIES = 5000;
  private static final String PIN_LABEL_PREFIX = "homePinLabel:";
  private static final Set<String> STRINGS =
      stringSet(
          "mode",
          "layout",
          "appLayout",
          "language",
          "name",
          MemoTimeline.LEGACY_NOTE,
          MemoTimeline.PREF,
          HomeWeather.City.HOME_PREF,
          TrainRoster.PREF,
          SerialStory.BOOKMARK,
          "saved_words_v2",
          "favoriteOrder");
  private static final Set<String> FLAGS =
      stringSet("tokyo", "seasonColor", "sounds", "launcherHaptics", "motion", "simpleGreeting", "drawerRailOnRight",
          "crtFilter", "pixelTypeface", "homeWeather", "mediaWave", "trainStatic", "mediaVisualizer", "mediaPixelArt", BatteryDisplayScale.PREF, AppearanceMode.OLED_PREF,
          SerialStory.READINGS);
  private static final Set<String> INTS = stringSet("theme", "volume", "hapticStrength");
  private static final Set<String> SETS = stringSet("favorites", "known", "words", SavedWords.STARS_PREF);

  private static Set<String> stringSet(String... words) {
    return Collections.unmodifiableSet(new HashSet<>(Arrays.asList(words)));
  }

  static Map<String, Object> backupSnapshot(SharedPreferences prefs) {
    Map<String, Object> snapshot = new LinkedHashMap<>();
    synchronized (MemoTimeline.LOCK) {
      for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
        String key = entry.getKey();
        if (!isText(key) && !FLAGS.contains(key) && !INTS.contains(key) && !SETS.contains(key)) continue;
        Object value = entry.getValue();
        if (value instanceof Set<?>) value = Collections.unmodifiableSet(new HashSet<>((Set<?>) value));
        snapshot.put(key, value);
      }
    }
    return Collections.unmodifiableMap(snapshot);
  }

  static byte[] encodeUtf8(SharedPreferences prefs) throws JSONException {
    return encodeSnapshot(backupSnapshot(prefs), Instant.now());
  }

  static void validateKnownReplacement(Map<String, ?> snapshot, Set<String> known, Instant createdAt)
      throws JSONException {
    Map<String, Object> candidate = new LinkedHashMap<>(snapshot);
    candidate.put("known", new HashSet<>(known));
    encodeSnapshot(candidate, createdAt);
  }

  static byte[] encodeSnapshot(Map<String, ?> snapshot, Instant createdAt) throws JSONException {
    JSONObject entries = new JSONObject();
    for (Map.Entry<String, ?> e : snapshot.entrySet()) {
      String k = e.getKey();
      Object v = e.getValue();
      if (v instanceof String && isText(k)) entries.put(k, v);
      else if (v instanceof Boolean && FLAGS.contains(k)) entries.put(k, v);
      else if (v instanceof Integer && INTS.contains(k)) entries.put(k, v);
      else if (v instanceof Set<?> && SETS.contains(k)) entries.put(k, new JSONArray((Set<?>) v));
    }
    // Include each slot, including defaults, so restoring a new backup reproduces its layout.
    for (HomeQuickActions.Slot slot : HomeQuickActions.Slot.values())
      entries.put(slot.preference, HomeQuickActions.read(slot, entries.optString(slot.preference, null)).encode());
    entries.put(TrainRoster.PREF, TrainRoster.read(entries.optString(TrainRoster.PREF, null)).stored);
    MemoTimeline.Record timeline;
    try {
      timeline = MemoTimeline.backupRecord(MemoTimeline.fromPreferences(snapshot));
    } catch (IllegalStateException invalid) {
      throw new JSONException("Invalid memo timeline");
    }
    entries.put(MemoTimeline.PREF, timeline.timeline);
    if (timeline.note == null) entries.remove(MemoTimeline.LEGACY_NOTE);
    else entries.put(MemoTimeline.LEGACY_NOTE, timeline.note);
    validateKnownEntries(entries);
    byte[] payload = new JSONObject()
        .put("format", "kotoba-backup")
        .put("version", 1)
        .put("created_at", createdAt.toString())
        .put("preferences", entries)
        .toString(2).getBytes(StandardCharsets.UTF_8);
    requireSize(payload.length);
    return payload;
  }

  static final class TooLarge extends JSONException {
    TooLarge() { super("Backup exceeds size limit"); }
  }

  static void requireSize(int bytes) throws JSONException {
    if (bytes > MAX_BYTES) throw new TooLarge();
  }

  static final class Preview {
    private final JSONObject entries;
    final Instant createdAt;
    final int savedWordCount, starCount, homePinCount, memoPostCount;
    final boolean hasNote, includesMemoTimeline;

    private Preview(JSONObject entries, Instant createdAt) throws JSONException {
      this.entries = entries;
      this.createdAt = createdAt;
      Map<String, Lexicon.Word> words = new LinkedHashMap<>();
      JSONArray rows = new JSONArray(entries.optString("saved_words_v2", "[]"));
      for (int i = 0; i < rows.length(); i++) {
        JSONArray row = rows.getJSONArray(i);
        Lexicon.Word word = new Lexicon.Word(row.getString(0), row.getString(1),
            row.getString(2), row.getString(3), row.getString(4));
        words.put(word.id, word);
      }
      for (String legacy : stringEntries(entries.optJSONArray("words"))) {
        Lexicon.Word word = Lexicon.get(legacy);
        if (word != null) words.putIfAbsent(word.id, word);
      }
      savedWordCount = words.size();
      Set<String> starred = stringEntries(entries.optJSONArray(SavedWords.STARS_PREF));
      int count = 0;
      for (Lexicon.Word word : words.values())
        if (starred.contains(SavedWordIndex.starIdentity(word))) count++;
      starCount = count;
      homePinCount = stringEntries(entries.optJSONArray("favorites")).size();
      memoPostCount = countMemoPosts(memoRecord(entries));
      includesMemoTimeline = entries.has(MemoTimeline.PREF);
      hasNote = memoPostCount != 0;
    }
  }

  private static Set<String> stringEntries(JSONArray values) throws JSONException {
    Set<String> set = new HashSet<>();
    if (values != null)
      for (int i = 0; i < values.length(); i++) set.add(values.getString(i));
    return set;
  }

  static Preview previewUtf8(byte[] payload) throws JSONException {
    requireSize(payload.length);
    String text;
    try {
      text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(payload)).toString();
    } catch (CharacterCodingException invalid) {
      throw new JSONException("Backup is not valid UTF-8");
    }
    requireBoundedJson(text);
    JSONTokener tokenizer = new JSONTokener(text);
    Object parsed = tokenizer.nextValue();
    if (!(parsed instanceof JSONObject) || tokenizer.nextClean() != 0)
      throw new JSONException("Backup is not one JSON object");
    JSONObject backup = (JSONObject) parsed;
    if (!"kotoba-backup".equals(backup.opt("format"))
        || !Integer.valueOf(1).equals(backup.opt("version")))
      throw new JSONException("Backup format not supported");
    JSONObject entries = backup.getJSONObject("preferences");
    validateKnownEntries(entries);
    Instant createdAt = null;
    Object stamp = backup.opt("created_at");
    if (stamp instanceof String) {
      try {
        createdAt = Instant.parse((String) stamp);
      } catch (DateTimeParseException ignored) {
        // Optional metadata is not part of v1's restore contract.
      }
    }
    return new Preview(entries, createdAt);
  }

  static boolean restore(SharedPreferences prefs, Preview preview) throws JSONException {
    synchronized (MemoTimeline.LOCK) {
      return restoreLocked(prefs, preview.entries);
    }
  }

  private static boolean restoreLocked(SharedPreferences prefs, JSONObject entries)
      throws JSONException {
    SharedPreferences.Editor out = prefs.edit();
    for (String key : prefs.getAll().keySet()) {
      if (isMemoPreference(key)) continue;
      // Older backups cannot reset preferences they didn't yet support.
      if ((HomeWeather.City.HOME_PREF.equals(key) || TrainRoster.PREF.equals(key)
          || HomeQuickActions.isPreference(key)) && !entries.has(key)) continue;
      if (isText(key) || FLAGS.contains(key) || INTS.contains(key) || SETS.contains(key))
        out.remove(key);
    }
    for (Iterator<String> keys = entries.keys(); keys.hasNext(); ) {
      String key = keys.next();
      if (isMemoPreference(key)) continue;
      Object value = entries.get(key);
      if (isText(key)) {
        String v = (String) value;
        // Names and readings are stored as authored. Truncating during restore both breaks
        // round trips and can slice a supplementary character in half.
        if (key.startsWith("glyph:") && !v.isEmpty())
          v = v.substring(0, v.offsetByCodePoints(0, 1));
        if (TrainRoster.PREF.equals(key)) v = TrainRoster.read(v).stored;
        out.putString(key, v);
      } else if (FLAGS.contains(key))
        out.putBoolean(key, (Boolean) value);
      else if (INTS.contains(key)) {
        int n = (Integer) value;
        int max = key.equals("theme") ? 3 : key.equals("hapticStrength") ? 2 : 100;
        out.putInt(key, Math.max(0, Math.min(n, max)));
      } else if (SETS.contains(key)) {
        out.putStringSet(key, stringEntries((JSONArray) value));
      }
    }
    if (AppearanceMode.isLegacyOled(entries.optString("mode", ""))) {
      out.putString("mode", AppearanceMode.DARK);
      out.putBoolean(AppearanceMode.OLED_PREF, true);
    }
    MemoTimeline.Record incoming = memoRecord(entries);
    try {
      if (incoming.timeline != null) MemoTimeline.put(out, MemoTimeline.backupRecord(incoming));
      else if (entries.has(MemoTimeline.LEGACY_NOTE)) {
        MemoTimeline.Record current = MemoTimeline.fromPreferences(prefs.getAll());
        MemoTimeline.put(out, MemoTimeline.restoreRecord(current, incoming, true));
      }
    } catch (IllegalStateException invalid) {
      throw new JSONException("Invalid memo timeline");
    }
    // Called on the IO worker. Do not report success before Android confirms the write.
    return out.commit();
  }

  private static void validateKnownEntries(JSONObject entries) throws JSONException {
    for (Iterator<String> keys = entries.keys(); keys.hasNext(); ) {
      String key = keys.next();
      Object value = entries.get(key);
      if (isText(key)) {
        if (!(value instanceof String)) throw invalidType(key);
        if ("saved_words_v2".equals(key)) {
          requireBoundedJson((String) value);
          JSONArray words = new JSONArray((String) value);
          if (words.length() > MAX_SAVED_WORDS) throw new JSONException("Too many saved words");
          for (int i = 0; i < words.length(); i++) {
            JSONArray row = words.getJSONArray(i);
            if (row.length() != 5) throw new JSONException("Invalid saved word");
            for (int j = 0; j < 5; j++)
              if (!(row.get(j) instanceof String)) throw invalidType(key);
          }
        }
      } else if (FLAGS.contains(key)) {
        if (!(value instanceof Boolean)) throw invalidType(key);
      } else if (INTS.contains(key)) {
        if (!(value instanceof Integer)) throw invalidType(key);
      } else if (SETS.contains(key)) {
        if (!(value instanceof JSONArray)) throw invalidType(key);
        JSONArray values = (JSONArray) value;
        int max = SavedWords.STARS_PREF.equals(key) ? MAX_SAVED_WORDS : MAX_SET_ENTRIES;
        if (values.length() > max) throw new JSONException("Too many list entries");
        for (int i = 0; i < values.length(); i++)
          if (!(values.get(i) instanceof String)) throw invalidType(key);
      }
    }
    countMemoPosts(memoRecord(entries));
  }

  private static boolean isMemoPreference(String key) {
    return MemoTimeline.PREF.equals(key) || MemoTimeline.LEGACY_NOTE.equals(key);
  }

  private static MemoTimeline.Record memoRecord(JSONObject entries) throws JSONException {
    return new MemoTimeline.Record(entries.has(MemoTimeline.PREF) ? entries.getString(MemoTimeline.PREF) : null,
        entries.has(MemoTimeline.LEGACY_NOTE) ? entries.getString(MemoTimeline.LEGACY_NOTE) : null);
  }

  private static int countMemoPosts(MemoTimeline.Record timeline) throws JSONException {
    try {
      return MemoTimeline.postCount(timeline);
    } catch (IllegalStateException invalid) {
      throw new JSONException("Invalid memo timeline");
    }
  }

  private static void requireBoundedJson(String text) throws JSONException {
    if (!BackupJsonDepth.bounded(text)) throw new JSONException("Invalid backup nesting");
  }

  private static JSONException invalidType(String key) {
    return new JSONException("Invalid backup value type for " + key);
  }

  private static boolean isText(String key) {
    return STRINGS.contains(key) || HomeQuickActions.isPreference(key)
        || key.startsWith("name:") || key.startsWith("glyph:")
        || key.startsWith("reading:") || key.startsWith(PIN_LABEL_PREFIX);
  }
}
