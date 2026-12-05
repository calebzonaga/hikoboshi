package dev.kotoba.launcher;

/** Original short-form Japanese fiction. Each authored aid is kept beside the line it explains. */
final class SerialStory {
  static final String TITLE = "七時のポスト", READING = "しちじのポスト";
  static final String ENGLISH = "The Seven O’Clock Mailbox";
  static final String BOOKMARK = "serialStoryEpisode", READINGS = "serialStoryReadings";

  static final class Line {
    final String japanese, kana, english;
    Line(String japanese, String kana, String english) {
      this.japanese = japanese;
      this.kana = kana;
      this.english = english;
    }
  }

  static final class Episode {
    final String id, title, reading, englishTitle, note;
    private final Line[] lines;
    Episode(String id, String title, String reading, String englishTitle, String note, Line... lines) {
      this.id = id;
      this.title = title;
      this.reading = reading;
      this.englishTitle = englishTitle;
      this.note = note;
      this.lines = lines;
    }
    int size() { return lines.length; }
    Line line(int index) { return lines[index]; }
  }

  private static final Episode[] EPISODES = {
    new Episode("red-mailbox", "赤いポスト", "あかいポスト", "The red mailbox",
        "〜てありました describes a result that was left in place: the message was written there for someone to read.",
        new Line("夜の七時、駅の前の赤いポストが「カタン」と鳴りました。",
            "よるの しちじ、えきの まえの あかい ポストが「カタン」と なりました。",
            "At seven that evening, the red mailbox outside the station gave a clack."),
        new Line("春と真央は足を止めました。ポストから青い封筒が出てきました。",
            "はると まおは あしを とめました。ポストから あおい ふうとうが でてきました。",
            "Haru and Mao stopped. A blue envelope came out of the mailbox."),
        new Line("中の手紙には「春へ。明日、駅に来ないでください」と書いてありました。",
            "なかの てがみには「はるへ。あした、えきに こないで ください」と かいて ありました。",
            "The letter inside read: “Dear Haru, please don’t come to the station tomorrow.”")),
    new Episode("tomorrow", "明日の日付", "あしたのひづけ", "Tomorrow’s date",
        "そっくり means “just like” or “the spitting image of.” Here it describes handwriting.",
        new Line("「だれが書いたの？」と真央が聞きました。",
            "「だれが かいたの？」と まおが ききました。",
            "“Who wrote it?” Mao asked."),
        new Line("手紙の字は、春の字にそっくりでした。でも、日付は明日でした。",
            "てがみの じは、はるの じに そっくりでした。でも、ひづけは あしたでした。",
            "The handwriting looked exactly like Haru’s. But the letter was dated tomorrow."),
        new Line("そのとき、駅の時計が止まりました。時計の下から電車の音がしました。",
            "そのとき、えきの とけいが とまりました。とけいの したから でんしゃの おとが しました。",
            "Just then, the station clock stopped. The sound of a train came from beneath it.")),
    new Episode("key", "小さな鍵", "ちいさなかぎ", "A little key",
        "拾うと links the events: “when Haru picked it up,” the slot opened.",
        new Line("春は時計の下に小さな鍵を見つけました。",
            "はるは とけいの したに ちいさな かぎを みつけました。",
            "Haru found a small key beneath the clock."),
        new Line("鍵を拾うと、赤いポストの口が開きました。",
            "かぎを ひろうと、あかい ポストの くちが あきました。",
            "When Haru picked up the key, the red mailbox’s slot opened."),
        new Line("ポストの中から春の声がしました。「次の手紙は、真央に渡して」",
            "ポストの なかから はるの こえが しました。「つぎの てがみは、まおに わたして」",
            "Haru’s own voice came from inside the mailbox. “Give the next letter to Mao.”"))
  };

  private SerialStory() {}

  static int count() { return EPISODES.length; }
  static Episode episode(int index) { return EPISODES[index]; }

  static int bookmarked(String id) {
    for (int i = 0; i < EPISODES.length; i++) if (EPISODES[i].id.equals(id)) return i;
    return 0;
  }
}
