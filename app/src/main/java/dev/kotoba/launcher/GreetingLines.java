package dev.kotoba.launcher;

import java.util.Map;

/** Original offline greetings. Each Japanese line and its English meaning travel together. */
final class GreetingLines {
  private static final String[][] MORNING = {
    {"おはよう、いい朝だね。", "Morning! Nice morning, isn't it?"},
    {"まずはお茶でも。", "How about some tea to start?"},
    {"朝ごはんは何にする？", "What are you having for breakfast?"},
    {"のんびりいこう。", "Let's take it easy."},
    {"おはよう。あわてなくていいよ。", "Morning. No need to rush."},
    {"今日の予定は？", "What's on for today?"},
    {"朝の空を見てみよう。", "Let's take a look at the morning sky."},
    {"おはよう。ひと息つこう。", "Morning. Let's take a breath."},
    {"今日はどこへ行こうか？", "Where shall we go today?"},
    {"まずは一歩。", "Start with one step."},
    {"朝のぼうけん、スタート！", "Morning adventure: start!"},
    {"セーブして、朝を始めよう。", "Save your game and start the morning."},
  };

  private static final String[][] MIDDAY = {
    {"やあ、元気？", "Hey, how are you?"},
    {"お茶にしようか。", "Shall we have some tea?"},
    {"あと少し、のんびりね。", "A little further, at your own pace."},
    {"ちょっと散歩しない？", "Want to take a short walk?"},
    {"お昼、ちゃんと食べた？", "Did you get a chance to eat lunch?"},
    {"いい午後を。", "Have a good afternoon."},
    {"ここでひと息。", "Let's take a breath here."},
    {"おやつにしよう。", "Time for a snack."},
    {"今日の小さな楽しみは？", "What's one little thing you're looking forward to today?"},
    {"そろそろ休憩にしない？", "Ready for a break?"},
    {"おやつクエスト、開始！", "Snack quest: begin!"},
    {"午後のステージへ！", "On to the afternoon stage!"},
  };

  private static final String[][] EVENING = {
    {"こんばんは。おかえり。", "Good evening. Welcome back."},
    {"今日もお疲れさま。", "Thanks for all your hard work today."},
    {"夜はのんびり。", "Take it easy tonight."},
    {"あとは明日にしよう。", "Let's leave the rest for tomorrow."},
    {"お茶を飲んで、ひと息。", "Have some tea and take a breath."},
    {"今夜は何を読もうか？", "What shall we read tonight?"},
    {"ゆっくり眠れますように。", "Hope you sleep well."},
    {"今日はここまで。", "That's enough for today."},
    {"夜空を見上げてみよう。", "Let's look up at the night sky."},
    {"静かな夜を。", "Have a peaceful night."},
    {"今日のクエスト、おしまい。", "Today's quest is done."},
    {"今夜はセーブしておこう。", "Let's save our progress for tonight."},
  };

  private static final String[][] SPRING = {
    {"春だね。散歩しようか。", "It's spring. Shall we go for a walk?"},
    {"桜はもう咲いたかな？", "I wonder if the cherry blossoms are out yet."},
    {"春の風を感じに行こう。", "Let's go feel the spring breeze."},
    {"花を見つけに行こう。", "Let's go look for flowers."},
  };

  private static final String[][] SUMMER = {
    {"夏だね。水を忘れずに。", "It's summer. Don't forget your water."},
    {"冷たいお茶はいかが？", "How about some iced tea?"},
    {"かき氷が食べたいね。", "Shaved ice sounds good, doesn't it?"},
    {"夏の思い出を作ろう。", "Let's make some summer memories."},
  };

  private static final String[][] AUTUMN = {
    {"秋だね。本でも読もうか。", "It's autumn. Shall we read a book?"},
    {"紅葉を見に行きたいね。", "It would be nice to go see the fall colors."},
    {"焼きいもが食べたいね。", "A roasted sweet potato sounds good, doesn't it?"},
    {"秋の空を見てみよう。", "Let's take a look at the autumn sky."},
  };

  private static final String[][] WINTER = {
    {"冬だね。あたたかくしてね。", "It's winter. Keep warm, okay?"},
    {"湯気の立つお茶でも。", "How about a steaming cup of tea?"},
    {"冬のおやつは何にする？", "What'll it be for a winter snack?"},
    {"マフラー、忘れずに。", "Don't forget your scarf."},
  };

  private GreetingLines() {}

  static String[][] forDayPart(DayPart part) {
    return switch (part) {
      case MORNING -> MORNING;
      case AFTERNOON -> MIDDAY;
      case NIGHT -> EVENING;
    };
  }

  static String[][] forSeason(String season) {
    return switch (season) {
      case "春" -> SPRING;
      case "夏" -> SUMMER;
      case "秋" -> AUTUMN;
      default -> WINTER;
    };
  }

  static void addEnglishTo(Map<String, String> translations) {
    for (String[][] group : new String[][][] {MORNING, MIDDAY, EVENING, SPRING, SUMMER, AUTUMN, WINTER})
      for (String[] line : group)
        if (translations.putIfAbsent(line[0], line[1]) != null)
          throw new IllegalStateException("Duplicate greeting: " + line[0]);
  }
}
