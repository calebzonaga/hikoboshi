package dev.kotoba.launcher;

import java.util.*;

final class Lexicon {
  static final class Word {
    final String id, kanji, kana, meaning, example;

    Word(String k, String r, String m, String e) {
      this(k, k, r, m, e);
    }

    Word(String id, String k, String r, String m, String e) {
      this.id = id;
      kanji = k;
      kana = r;
      meaning = m;
      example = e;
    }
  }

  static final Word[] WORDS = {
    new Word("穏やか", "おだやか", "Calm; peaceful", "穏やかな一日だった。"),
    new Word("習慣", "しゅうかん", "Habit; custom", "読書は毎日の習慣です。"),
    new Word("景色", "けしき", "Scenery; view", "窓から景色を見る。"),
    new Word("少し", "すこし", "A little; a bit", "少し休もう。"),
    new Word("今日", "きょう", "Today", "今日はいい天気だ。"),
    new Word("明日", "あした", "Tomorrow", "明日も会おう。"),
    new Word("読書", "どくしょ", "Reading books", "読書が好きです。"),
    new Word("学習", "がくしゅう", "Learning; study", "日本語を学習する。"),
    new Word("辞書", "じしょ", "Dictionary", "辞書で調べる。"),
    new Word("保存", "ほぞん", "Save; preserve", "言葉を保存する。"),
    new Word("設定", "せってい", "Settings; configuration", "設定を開く。"),
    new Word("再生", "さいせい", "Playback", "音楽を再生する。"),
    new Word("検索", "けんさく", "Search", "言葉を検索する。"),
    new Word("春", "はる", "Spring", "春が来た。"),
    new Word("夏", "なつ", "Summer", "夏は暑い。"),
    new Word("秋", "あき", "Autumn", "秋の風が涼しい。"),
    new Word("冬", "ふゆ", "Winter", "冬は寒い。"),
    new Word("感謝", "かんしゃ", "Gratitude", "感謝の気持ちを伝える。"),
    new Word("休日", "きゅうじつ", "Day off; holiday", "休日は本を読む。"),
    new Word("言葉", "ことば", "Word; language", "新しい言葉を覚える。"),
    new Word("音楽", "おんがく", "Music", "音楽を聞く。"),
    new Word("外観", "がいかん", "Appearance", "外観を変える。"),
    new Word("配色", "はいしょく", "Color scheme", "配色を選ぶ。"),
    new Word("言語", "げんご", "Language", "言語を選ぶ。"),
    new Word("操作", "そうさ", "Operation; controls", "操作を覚える。"),
    new Word("連携", "れんけい", "Integration; coordination", "アプリと連携する。"),
    new Word("名前", "なまえ", "Name", "名前を入力する。"),
    new Word("時間", "じかん", "Time", "時間を確認する。"),
    new Word("地元", "じもと", "Local area", "地元に帰る。"),
    new Word("東京", "とうきょう", "Tokyo", "東京に行く。"),
    new Word("天気", "てんき", "Weather", "天気がいい。"),
    new Word("勉強", "べんきょう", "Study", "毎日勉強する。"),
    new Word("休む", "やすむ", "To rest", "少し休む。"),
    new Word("本", "ほん", "Book", "本を読む。"),
    new Word("家", "いえ", "Home; house", "家に帰る。"),
    new Word("一覧", "いちらん", "List; overview", "一覧を見る。"),
    new Word("編集", "へんしゅう", "Edit", "文章を編集する。"),
    new Word("完了", "かんりょう", "Complete", "作業が完了した。"),
    new Word("画面", "がめん", "Screen", "画面を見る。"),
    new Word("振り仮名", "ふりがな", "Reading annotation", "振り仮名を読む。"),
    new Word("通知", "つうち", "Notification", "通知を確認する。")
  };

  static List<Word> search(String q) {
    List<Word> out = new ArrayList<>();
    String s = q.toLowerCase(Locale.ROOT);
    for (Word w : WORDS)
      if (w.kanji.contains(s)
          || w.kana.contains(s)
          || w.meaning.toLowerCase(Locale.ROOT).contains(s)) out.add(w);
    return out;
  }

  static Word get(String k) {
    for (Word w : WORDS) if (w.kanji.equals(k)) return w;
    return null;
  }
}
