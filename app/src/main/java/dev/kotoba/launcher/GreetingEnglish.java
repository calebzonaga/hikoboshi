package dev.kotoba.launcher;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/** Offline English counterparts for the exact greeting variants emitted by CalendarText. */
final class GreetingEnglish {
  private static final String HONORIFIC = "さん、";
  private static final Map<String, String> PHRASES = phrases();

  private GreetingEnglish() {}

  /** Translate the raw, unformatted greeting. Returns an empty string for an unknown phrase. */
  static String translate(String greeting) {
    if (greeting == null || greeting.isEmpty()) return "";
    String direct = PHRASES.get(greeting);
    if (direct != null) return direct;

    // CalendarText adds the name to the selected variant before the UI adds reading markup.
    // Starting with the last honorific also handles names that themselves contain it.
    for (int at = greeting.lastIndexOf(HONORIFIC); at > 0;
        at = greeting.lastIndexOf(HONORIFIC, at - 1)) {
      String english = PHRASES.get(greeting.substring(at + HONORIFIC.length()));
      if (english == null) continue; // Some greetings contain this sequence themselves.
      String name = greeting.substring(0, at).trim();
      if (name.isEmpty()) return english;

      // Keep the name the user entered. Inferring its English spelling could get it wrong.
      return english.substring(0, english.length() - 1) + ", " + name
          + english.charAt(english.length() - 1);
    }
    return "";
  }

  private static Map<String, String> phrases() {
    Map<String, String> map = new HashMap<>();

    // Holidays and observed dates. US and Japan share New Year's Day variants.
    map.put("明けましておめでとう。", "Happy New Year!");
    map.put("今年もよろしくね。", "Here's to another good year together.");
    map.put("今日はキング牧師の日。", "It's Martin Luther King Jr. Day.");
    map.put("平等について考える日だね。", "It's a day to reflect on equality.");
    map.put("今日は大統領の日。", "It's Presidents' Day.");
    map.put("アメリカの歴史を振り返る日だね。", "It's a day to look back on American history.");
    map.put("今日は戦没者をしのぶ日。", "Today we remember those who died in military service.");
    map.put("静かに祈る時間を。", "Take a quiet moment to remember them.");
    map.put("今日はジューンティーンス。", "It's Juneteenth.");
    map.put("自由の歴史を振り返る日。", "It's a day to reflect on the history of freedom.");
    map.put("今日は独立記念日だね。", "It's Independence Day.");
    map.put("花火が見られるかな？", "I wonder if we'll get to see fireworks.");
    map.put("今日は労働者の日。", "It's Labor Day.");
    map.put("ゆっくり休めるといいね。", "I hope you get some time to rest.");
    map.put("今日はコロンブスの日。", "It's Columbus Day.");
    map.put("先住民の歴史にも思いを寄せよう。", "Let's take time to reflect on Indigenous history, too.");
    map.put("今日は退役軍人の日。", "It's Veterans Day.");
    map.put("感謝の気持ちを忘れずに。", "Let's remember to give thanks.");
    map.put("今日は感謝祭。", "It's Thanksgiving.");
    map.put("何に感謝してる？", "What are you thankful for?");
    map.put("メリークリスマス！", "Merry Christmas!");
    map.put("素敵なクリスマスを。", "Have a wonderful Christmas.");

    // Japan's national holidays and substitute/citizen's holidays.
    map.put("今日は成人の日。", "It's Coming of Age Day.");
    map.put("新成人のみなさん、おめでとう。", "Congratulations to everyone celebrating coming of age.");
    map.put("今日は建国記念の日。", "It's National Foundation Day.");
    map.put("日本の歴史を振り返る日。", "It's a day to look back on Japan's history.");
    map.put("今日は天皇誕生日。", "Today is the Emperor's Birthday.");
    map.put("天皇誕生日だね。", "It's the Emperor's Birthday, isn't it?");
    map.put("今日は春分の日。", "It's Vernal Equinox Day.");
    map.put("春の気配を感じるね。", "You can feel spring in the air.");
    map.put("今日は昭和の日。", "It's Shōwa Day.");
    map.put("昭和の時代を振り返る日。", "It's a day to look back on the Shōwa era.");
    map.put("今日は憲法記念日。", "It's Constitution Memorial Day.");
    map.put("ゴールデンウィークだね。", "It's Golden Week!");
    map.put("今日はみどりの日。", "It's Greenery Day.");
    map.put("緑を見に出かけたいね。", "It would be nice to get outside and enjoy the greenery.");
    map.put("今日はこどもの日。", "It's Children's Day.");
    map.put("こいのぼりが空を泳ぐ日だね。", "It's the day when carp streamers swim across the sky.");
    map.put("今日は海の日。", "It's Marine Day.");
    map.put("海を見に行きたいね。", "It would be nice to go see the ocean.");
    map.put("今日は山の日。", "It's Mountain Day.");
    map.put("山の空気が恋しいね。", "I miss that mountain air.");
    map.put("今日は敬老の日。", "It's Respect for the Aged Day.");
    map.put("大切な人に感謝を。", "Take a moment to thank the people who matter to you.");
    map.put("今日は秋分の日。", "It's Autumnal Equinox Day.");
    map.put("秋の風が気持ちいいね。", "The autumn breeze feels nice.");
    map.put("今日はスポーツの日。", "It's Sports Day.");
    map.put("少し体を動かそうか。", "How about getting a little exercise?");
    map.put("今日は文化の日。", "It's Culture Day.");
    map.put("何か読んでみようか。", "How about reading something?");
    map.put("今日は勤労感謝の日。", "It's Labor Thanksgiving Day.");
    map.put("いつもお疲れさま。", "Thanks for all your hard work.");
    map.put("今日は振替休日。", "It's a day off in lieu of the holiday.");
    map.put("ゆっくり過ごそう。", "Let's take it easy today.");
    map.put("今日は国民の休日。", "It's a public holiday between two national holidays.");
    map.put("いい休日を。", "Enjoy your day off.");

    // Cultural and seasonal observances.
    map.put("節分だね。", "It's Setsubun today.");
    map.put("豆をまこうか。", "Shall we scatter some beans?");
    map.put("今日はひな祭り。", "It's Hinamatsuri, the Doll Festival.");
    map.put("桃の花がきれいだね。", "The peach blossoms are lovely.");
    map.put("今日はホワイトデー。", "It's White Day.");
    map.put("お返しは決まった？", "Have you picked a gift to give in return?");
    map.put("今日は七夕。", "It's Tanabata, the Star Festival.");
    map.put("何を願う？", "What will you wish for?");
    map.put("お盆だね。", "It's Obon.");
    map.put("大切な人を思い出す日。", "It's a day to remember the people we hold dear.");
    map.put("今日は七五三。", "It's Shichi-Go-San today.");
    map.put("成長をお祝いしよう。", "Let's celebrate how much the children have grown.");
    map.put("大晦日だね。よいお年を！", "It's New Year's Eve. Happy New Year!");
    map.put("年越しそばは食べる？", "Are you having New Year's Eve soba?");
    map.put("今日は母の日。", "It's Mother's Day.");
    map.put("いつものありがとうを伝えよう。", "Let's say the thank-you we don't always say out loud.");
    map.put("今日は父の日。", "It's Father's Day.");
    map.put("今日はバレンタインデー。", "It's Valentine's Day.");
    map.put("甘いものが食べたいね。", "Something sweet sounds good, doesn't it?");
    map.put("ハッピーハロウィン！", "Happy Halloween!");
    map.put("お菓子の準備はできた？", "Do you have the candy ready?");
    map.put("クリスマスイブだね。", "It's Christmas Eve.");
    map.put("すてきな夜を。", "Have a lovely evening.");
    map.put("今年もありがとう。", "Thanks for another year together.");
    map.put("よいお年を！", "Wishing you a happy New Year!");

    // Morning, afternoon, and evening rotation (simple mode selects a subset).
    map.put("おはよう。今日もいい一日を。", "Good morning. Have a great day!");
    map.put("朝だね。何をしようか？", "It's morning. What shall we do today?");
    map.put("おはよう。ゆっくり始めよう。", "Good morning. Let's ease into the day.");
    map.put("よく眠れた？", "Did you sleep well?");
    map.put("新しい一日だね。", "It's a new day.");
    map.put("こんにちは。調子はどう？", "Hi there. How are you doing?");
    map.put("少し休もうか。", "How about a short break?");
    map.put("今日も少しずつ。", "One step at a time today, too.");
    map.put("何か面白いことはあった？", "Did anything interesting happen?");
    map.put("お昼は何を食べた？", "What did you have for lunch?");
    map.put("お疲れさま。今日はどうだった？", "Good work today. How was your day?");
    map.put("こんばんは。ゆっくりしよう。", "Good evening. Let's unwind.");
    map.put("今日も一日お疲れさま。", "You worked hard today.");
    map.put("そろそろ休もうか。", "Shall we call it a day?");
    map.put("いい夢を。", "Sweet dreams.");

    GreetingLines.addEnglishTo(map);
    return Collections.unmodifiableMap(map);
  }
}
