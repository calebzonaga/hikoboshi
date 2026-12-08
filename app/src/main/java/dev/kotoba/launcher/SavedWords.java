package dev.kotoba.launcher;

import android.content.SharedPreferences;
import java.util.*;
import org.json.*;

final class SavedWords {
  static final String STARS_PREF = "saved_word_stars";
  private static final String ROWS_PREF = "saved_words_v2";
  private static final String LEGACY_PREF = "words";
  private final SharedPreferences prefs;
  // This projection is read and retired only on the Activity thread.
  private final SavedWordIndex.IdentityCache identityCache = new SavedWordIndex.IdentityCache();
  private boolean keepIdentities = true;
  private String displayRows;
  private Set<?> displayLegacy;
  private List<Lexicon.Word> displayWords;
  private Map<String, List<Lexicon.Word>> displayKanaGroups;

  SavedWords(SharedPreferences prefs) {
    this.prefs = prefs;
  }

  LinkedHashMap<String, Lexicon.Word> get() {
    LinkedHashMap<String, Lexicon.Word> out = new LinkedHashMap<>();
    addRows(out, rawRows());
    addLegacy(out, legacyWords());
    return out;
  }

  // Activity-thread render projection only. Mutations and export keep their existing paths.
  List<Lexicon.Word> wordsForDisplay() {
    Map<String, ?> snapshot = prefs.getAll();
    Object rows = snapshot.get(ROWS_PREF);
    Object words = snapshot.get(LEGACY_PREF);
    String raw = rows instanceof String ? (String) rows : "[]";
    Set<?> legacy = words instanceof Set ? (Set<?>) words : Collections.emptySet();
    if (keepIdentities && displayWords != null
        && Objects.equals(displayRows, raw) && displayLegacy.equals(legacy)) return displayWords;
    LinkedHashMap<String, Lexicon.Word> decoded = new LinkedHashMap<>();
    addRows(decoded, raw);
    addLegacy(decoded, legacy);
    List<Lexicon.Word> projection =
        Collections.unmodifiableList(SavedWordIndex.uniqueWords(decoded.values()));
    if (keepIdentities) {
      displayRows = raw;
      displayLegacy = new HashSet<>(legacy);
      displayKanaGroups = null;
      displayWords = projection;
    }
    return projection;
  }

  // Only the current All snapshot can share groups with another view.
  Map<String, List<Lexicon.Word>> kanaGroupsForDisplay(List<Lexicon.Word> words) {
    if (!keepIdentities || words != displayWords) return SavedWordIndex.group(words);
    if (displayKanaGroups == null) {
      Map<String, List<Lexicon.Word>> groups = SavedWordIndex.group(words);
      groups.replaceAll((section, entries) -> Collections.unmodifiableList(entries));
      displayKanaGroups = Collections.unmodifiableMap(groups);
    }
    return displayKanaGroups;
  }

  private String rawRows() {
    try {
      return prefs.getString(ROWS_PREF, "[]");
    } catch (ClassCastException obsolete) {
      return "[]";
    }
  }

  private Set<?> legacyWords() {
    try {
      return prefs.getStringSet(LEGACY_PREF, Collections.emptySet());
    } catch (ClassCastException obsolete) {
      return Collections.emptySet();
    }
  }

  private static void addRows(Map<String, Lexicon.Word> out, String raw) {
    try {
      JSONArray rows = new JSONArray(raw);
      for (int i = 0; i < rows.length(); i++) {
        JSONArray r = rows.getJSONArray(i);
        Lexicon.Word w =
            new Lexicon.Word(
                r.getString(0), r.getString(1), r.getString(2), r.getString(3), r.getString(4));
        out.put(w.id, w);
      }
    } catch (JSONException malformed) {
      // Retain readable entries from a partially imported payload.
    }
  }

  private static void addLegacy(Map<String, Lexicon.Word> out, Set<?> legacy) {
    for (Object item : legacy) {
      if (!(item instanceof String)) continue;
      Lexicon.Word w = Lexicon.get((String) item);
      if (w != null) out.putIfAbsent(w.id, w);
    }
  }

  boolean isSaved(Lexicon.Word word) {
    return identities().contains(SavedWordIndex.identity(word));
  }

  Set<String> identities() {
    if (keepIdentities) {
      String raw = rawRows();
      Set<String> cached = identityCache.lookup(raw, legacyWords());
      // LocalBackup can replace both preferences atomically on its IO worker.
      if (cached != null && Objects.equals(raw, rawRows())) return cached;
    }
    // Take both source values in one read on a miss, never after parsing one of them.
    Map<String, ?> snapshot = prefs.getAll();
    Object rows = snapshot.get(ROWS_PREF);
    Object words = snapshot.get(LEGACY_PREF);
    String raw = rows instanceof String ? (String) rows : "[]";
    Set<?> legacy = words instanceof Set ? (Set<?>) words : Collections.emptySet();
    // SharedPreferences values are read-only. remember() copies the legacy key before retaining it.
    LinkedHashMap<String, Lexicon.Word> decoded = new LinkedHashMap<>();
    addRows(decoded, raw);
    addLegacy(decoded, legacy);
    Set<String> keys = Collections.unmodifiableSet(SavedWordIndex.identities(decoded.values()));
    if (keepIdentities) identityCache.remember(raw, legacy, keys);
    return keys;
  }

  void retainIdentities(boolean retain) {
    keepIdentities = retain;
    if (!retain) clearIdentityCache();
  }

  void clearIdentityCache() {
    identityCache.clear();
    displayRows = null;
    displayLegacy = null;
    displayWords = null;
    displayKanaGroups = null;
  }

  Set<String> stars() {
    try {
      return new HashSet<>(prefs.getStringSet(STARS_PREF, Collections.emptySet()));
    } catch (ClassCastException ignored) {
      return new HashSet<>();
    }
  }

  boolean setStarred(Lexicon.Word word, boolean starred) {
    Set<String> stars = stars();
    if (!SavedWordIndex.updateStar(stars, get().values(), word, starred)) return false;
    prefs.edit().putStringSet(STARS_PREF, stars).apply();
    return true;
  }

  boolean set(Lexicon.Word w, boolean save) {
    LinkedHashMap<String, Lexicon.Word> current = get();
    if (!SavedWordIndex.update(current, w, save)) return false;
    JSONArray rows = new JSONArray();
    for (Lexicon.Word item : current.values()) {
      rows.put(
          new JSONArray(Arrays.asList(item.id, item.kanji, item.kana, item.meaning, item.example)));
    }
    SharedPreferences.Editor edit = prefs.edit().remove(LEGACY_PREF).putString(ROWS_PREF, rows.toString());
    // A removal clears the star; a newly saved word cannot inherit an orphaned imported star.
    Set<String> stars = stars();
    if (stars.remove(SavedWordIndex.starIdentity(w))) edit.putStringSet(STARS_PREF, stars);
    edit.apply();
    return true;
  }
}
