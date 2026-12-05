package dev.kotoba.launcher;

import android.content.SharedPreferences;
import java.util.*;
import org.json.*;

final class SavedWords {
  static final String STARS_PREF = "saved_word_stars";
  private final SharedPreferences prefs;

  SavedWords(SharedPreferences prefs) {
    this.prefs = prefs;
  }

  LinkedHashMap<String, Lexicon.Word> get() {
    LinkedHashMap<String, Lexicon.Word> out = new LinkedHashMap<>();
    try {
      JSONArray rows = new JSONArray(prefs.getString("saved_words_v2", "[]"));
      for (int i = 0; i < rows.length(); i++) {
        JSONArray r = rows.getJSONArray(i);
        Lexicon.Word w =
            new Lexicon.Word(
                r.getString(0), r.getString(1), r.getString(2), r.getString(3), r.getString(4));
        out.put(w.id, w);
      }
    } catch (JSONException | ClassCastException ignored) {
      // Retain readable entries from a partially imported payload.
    }
    try {
      Set<?> legacy = prefs.getStringSet("words", Collections.emptySet());
      for (Object item : legacy) {
        if (!(item instanceof String)) continue;
        Lexicon.Word w = Lexicon.get((String) item);
        if (w != null) out.putIfAbsent(w.id, w);
      }
    } catch (ClassCastException ignored) {
      // A preference with an obsolete type must not hide readable saved words.
    }
    return out;
  }

  boolean isSaved(Lexicon.Word word) {
    return SavedWordIndex.contains(get().values(), word);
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
    SharedPreferences.Editor edit = prefs.edit().remove("words").putString("saved_words_v2", rows.toString());
    // A removal clears the star; a newly saved word cannot inherit an orphaned imported star.
    Set<String> stars = stars();
    if (stars.remove(SavedWordIndex.starIdentity(w))) edit.putStringSet(STARS_PREF, stars);
    edit.apply();
    return true;
  }
}
