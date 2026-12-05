package dev.kotoba.launcher;

/** Meanings for Kotoba-owned menu actions rather than arbitrary on-screen text. */
final class MenuOptionGlossary {
  static final class Entry {
    final String reading, english;
    Entry(String reading, String english) { this.reading = reading; this.english = english; }
  }

  private static final Entry CLOSE = new Entry("とじる", "Close this menu.");
  private static final Entry BACK = new Entry("もどる", "Go back without applying changes.");
  private static final Entry SAVE = new Entry("ほぞん", "Save the current item or changes.");
  private static final Entry SAVED = new Entry("ほぞんずみ", "Already saved. Tap to remove this word from Saved Words.");
  private static final Entry REMOVE_WORD = new Entry("ほぞんをかいじょ", "Remove this word from Saved Words.");
  private static final Entry RESET = new Entry("", "Restore this app’s display name, reading, and Home icon to their defaults.");
  private static final Entry RESTORE = new Entry("ふくげん", "Restore Kotoba’s settings, saved words, and notes from the selected backup.");
  private static final Entry SHOW_READING = new Entry("よみをひょうじ", "Show the reading for this word again.");
  private static final Entry READABLE = new Entry("よめる", "Mark the word as readable and hide its furigana.");
  private static final Entry DICTIONARY = new Entry("じしょ", "Look up this word in the offline dictionary.");
  private static final Entry EDIT = new Entry("へんしゅう", "Edit this app’s Home shortcut.");
  private static final Entry UPDATE_DOWNLOAD = new Entry("", "Download and verify the official update.");
  private static final Entry UPDATE_LATER = new Entry("あとで", "Return without installing right now.");
  private static final Entry UPDATE_PERMISSION = new Entry("けんげんをひらく", "Open Android’s permission for installing updates.");
  private static final Entry OK = new Entry("", "Close this message.");

  private MenuOptionGlossary() {}

  static Entry lookup(CharSequence label) {
    if (label == null) return null;
    switch (label.toString()) {
      case "閉じる": return CLOSE;
      case "戻る": return BACK;
      case "保存": return SAVE;
      case "保存済み": return SAVED;
      case "保存を解除": return REMOVE_WORD;
      case "リセット": return RESET;
      case "復元": return RESTORE;
      case "読みを表示": return SHOW_READING;
      case "読める": return READABLE;
      case "辞書": return DICTIONARY;
      case "編集": return EDIT;
      case "ダウンロード": return UPDATE_DOWNLOAD;
      case "後で": return UPDATE_LATER;
      case "権限を開く": return UPDATE_PERMISSION;
      case "OK": return OK;
      default: return null;
    }
  }
}
