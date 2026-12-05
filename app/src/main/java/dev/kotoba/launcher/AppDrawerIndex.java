package dev.kotoba.launcher;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Stable sections for the Japanese drawer, independent of labels and visible icons. */
final class AppDrawerIndex {
  static final String IMPORTANT = "★";
  static final String OTHER = "その他";
  static final List<String> SECTION_ORDER = Collections.unmodifiableList(Arrays.asList(
      IMPORTANT, "あ", "か", "さ", "た", "な", "は", "ま", "や", "ら", "わ", OTHER));

  // Match component-owner package IDs, not labels ("Phone" could be any app).
  private static final Set<String> IMPORTANT_PACKAGES = new HashSet<>(Arrays.asList(
      "com.android.dialer", "com.google.android.dialer", "com.samsung.android.dialer",
      "com.android.messaging", "com.google.android.apps.messaging", "com.samsung.android.messaging",
      "com.android.contacts", "com.google.android.contacts", "com.samsung.android.app.contacts",
      "com.android.camera", "com.android.camera2", "com.google.android.GoogleCamera",
      "com.sec.android.app.camera",
      "com.android.gallery3d", "com.google.android.apps.photos", "com.sec.android.gallery3d",
      "com.sec.android.app.gallery3d",
      "com.android.calendar", "com.google.android.calendar", "com.samsung.android.calendar",
      "com.android.deskclock", "com.google.android.deskclock", "com.sec.android.app.clockpackage",
      "com.android.documentsui", "com.google.android.documentsui", "com.sec.android.app.myfiles",
      "com.google.android.apps.nbu.files", "com.android.settings",
      "com.android.calculator2", "com.google.android.calculator", "com.sec.android.app.popupcalculator",
      "com.android.browser", "com.android.chrome", "com.sec.android.app.sbrowser"));

  private static final String[][] ROWS = {
      {"あ", "あいうえおぁぃぅぇぉ"}, {"か", "かきくけこゕゖ"}, {"さ", "さしすせそ"},
      {"た", "たちつてとっ"}, {"な", "なにぬねの"}, {"は", "はひふへほ"},
      {"ま", "まみむめも"}, {"や", "やゆよゃゅょ"}, {"ら", "らりるれろ"}, {"わ", "わゐゑをんゎ"}
  };

  private AppDrawerIndex() {}

  static boolean isImportant(String packageName) {
    return IMPORTANT_PACKAGES.contains(packageName);
  }

  static String sectionFor(String packageName, String... readingsInPriorityOrder) {
    return isImportant(packageName) ? IMPORTANT : kanaRow(readingsInPriorityOrder);
  }

  /**
   * Return the row of the first usable reading. A candidate starting with kanji, Latin or a
   * digit isn't itself a reading: don't jump forward to a kana later in the title.
   */
  static String kanaRow(String... readingsInPriorityOrder) {
    if (readingsInPriorityOrder != null) {
      for (String candidate : readingsInPriorityOrder) {
        int kana = leadingKana(candidate);
        if (kana == -1) continue;
        for (String[] row : ROWS)
          if (row[1].indexOf(kana) >= 0) return row[0];
      }
    }
    return OTHER;
  }

  private static int leadingKana(String candidate) {
    if (candidate == null || candidate.isEmpty()) return -1;
    // Fold halfwidth kana and dakuten/handakuten without modifying the displayed title.
    String folded = Normalizer.normalize(
        Normalizer.normalize(candidate, Normalizer.Form.NFKC), Normalizer.Form.NFD);
    for (int at = 0; at < folded.length();) {
      int c = folded.codePointAt(at);
      at += Character.charCount(c);
      if (c >= 0x30a1 && c <= 0x30f6) return c - 0x60;
      if (c >= 0x3041 && c <= 0x3096) return c;
      if (c >= 0x31f0 && c <= 0x31ff) return "くしすとぬはひふへほむらりるれろ".charAt(c - 0x31f0);
      // Unicode kana extensions also encode a few small historic kana.
      if (c == 0x1b132 || c == 0x1b155) return 'こ';
      if (c >= 0x1b150 && c <= 0x1b152) return "ゐゑを".charAt(c - 0x1b150);
      if (c >= 0x1b164 && c <= 0x1b167) return "ゐゑをん".charAt(c - 0x1b164);
      if (c == 'ー' || c == 'ゝ' || c == 'ヽ') continue;
      if (Character.isLetterOrDigit(c)) return -1;
    }
    return -1;
  }
}
