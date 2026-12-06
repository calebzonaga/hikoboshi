package dev.kotoba.launcher;

import java.util.ArrayList;
import java.util.List;

/** Readings for the short, authored Settings captions and status labels. */
final class SettingsCaption {
  private static final String[][] READINGS = {
    {"最新版", "さいしんばん"},
    {"未設定", "みせってい"}, {"未許可", "みきょか"}, {"使用中", "しようちゅう"},
    {"許可済", "きょかず"}, {"操作音", "そうさおん"}, {"画面", "がめん"}, {"季節", "きせつ"},
    {"名前", "なまえ"}, {"音量", "おんりょう"}, {"振動", "しんどう"}, {"再生", "さいせい"}, {"通知", "つうち"},
    {"位置", "いち"}, {"表示", "ひょうじ"}, {"書体", "しょたい"}, {"既定", "きてい"},
    {"効果", "こうか"}, {"連携", "れんけい"}, {"言葉", "ことば"},
    {"一覧", "いちらん"}, {"任意", "にんい"}, {"確認", "かくにん"},
    {"明", "あか"}, {"色", "いろ"}, {"並", "なら"}, {"方", "かた"}, {"動", "うご"},
    {"読", "よ"}, {"使", "つか"}, {"側", "がわ"}, {"選", "えら"},
    {"書", "か"}, {"出", "だ"}, {"時", "じ"}, {"未", "み"}
  };

  static final class Part {
    final String text, reading;
    Part(String text, String reading) { this.text = text; this.reading = reading; }
  }

  private SettingsCaption() {}

  static List<Part> parts(String sentence) {
    List<Part> result = new ArrayList<>();
    int start = 0, i = 0;
    while (i < sentence.length()) {
      String[] found = null;
      for (String[] word : READINGS) {
        if (sentence.startsWith(word[0], i)) { found = word; break; }
      }
      if (found == null) {
        i += Character.charCount(sentence.codePointAt(i));
        continue;
      }
      if (start < i) result.add(new Part(sentence.substring(start, i), ""));
      result.add(new Part(found[0], found[1]));
      i += found[0].length();
      start = i;
    }
    if (start < i) result.add(new Part(sentence.substring(start), ""));
    return result;
  }

  static String reading(List<Part> parts) {
    StringBuilder result = new StringBuilder();
    for (Part part : parts) result.append(part.reading.isEmpty() ? part.text : part.reading);
    return result.toString();
  }
}
