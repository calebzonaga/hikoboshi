package dev.kotoba.launcher;

import java.util.*;

/** Curated longest-match readings for authored interface and greeting text. */
final class ReadingText {
  static final class Part {
    final String writing, reading;

    Part(String writing, String reading) {
      this.writing = writing;
      this.reading = reading;
    }
  }

  private static final Map<Character, List<Part>> BY_FIRST = new HashMap<>();

  static {
    String rows =
        """
        明けまして=あけまして 今年=ことし 牧師=ぼくし 平等=びょうどう 考える=かんがえる 大統領=だいとうりょう
        歴史=れきし 振り返る=ふりかえる 戦没者=せんぼつしゃ 静か=しずか 祈る=いのる 自由=じゆう 独立記念日=どくりつきねんび
        花火=はなび 見られる=みられる 労働者=ろうどうしゃ 休める=やすめる 先住民=せんじゅうみん 思い=おもい 寄せよう=よせよう
        退役軍人=たいえきぐんじん 気持ち=きもち 忘れず=わすれず 感謝祭=かんしゃさい 素敵=すてき 成人=せいじん 新成人=しんせいじん
        建国記念=けんこくきねん 天皇誕生日=てんのうたんじょうび 春分=しゅんぶん 気配=けはい 感じる=かんじる 昭和=しょうわ
        時代=じだい 憲法記念日=けんぽうきねんび 緑=みどり 見に=みに 出かけ=でかけ 空=そら 泳ぐ=およぐ 海=うみ 山=やま
        恋しい=こいしい 敬老=けいろう 大切=たいせつ 秋分=しゅうぶん 動かそう=うごかそう 文化=ぶんか 読んで=よんで
        勤労感謝=きんろうかんしゃ お疲れ=おつかれ 振替休日=ふりかえきゅうじつ 過ごそう=すごそう 国民=こくみん
        お菓子=おかし 準備=じゅんび 甘い=あまい 食べ=たべ お返し=おかえし 決まった=きまった 七夕=たなばた 願う=ねがう
        お盆=おぼん 思い出す=おもいだす 一日=いちにち 始めよう=はじめよう 眠れた=ねむれた 新しい=あたらしい
        調子=ちょうし 休もう=やすもう 面白い=おもしろい お昼=おひる 夢=ゆめ
        卒業=そつぎょう 入学=にゅうがく 大晦日=おおみそか 節分=せつぶん 豆=まめ 投げよう=なげよう
        母の日=ははのひ 父の日=ちちのひ 伝えよう=つたえよう 年越し=としこし ひな祭り=ひなまつり
        七五三=しちごさん 成長=せいちょう お祝い=おいわい 桜=さくら 桃=もも 月見=つきみ 空気=くうき お年=おとし 花=はな
        読む=よむ 行きたい=いきたい 乾杯=かんぱい 祝おう=いわおう 守ろう=まもろう
        心=こころ 仕事=しごと お茶=おちゃ 力=ちから 抜こう=ぬこう 時間=じかん
        夕方=ゆうがた 夜=よる 今=いま 朝=あさ 昼=ひる 日=ひ 何=なに 人=ひと 風=かぜ 体=からだ
        朝ごはん=あさごはん 予定=よてい 見て=みて 行こう=いこう 一歩=いっぽ ひと息=ひといき
        元気=げんき 散歩=さんぽ 午後=ごご 小さな=ちいさな 楽しみ=たのしみ 開始=かいし 休憩=きゅうけい
        明日=あした 飲んで=のんで 今夜=こんや 読もう=よもう 眠れます=ねむれます 夜空=よぞら 見上げて=みあげて
        咲いた=さいた 感じに=かんじに 見つけに=みつけに 冷たい=つめたい かき氷=かきごおり 思い出=おもいで
        作ろう=つくろう 紅葉=こうよう 焼きいも=やきいも 湯気=ゆげ 立つ=たつ 水=みず
        本を読む=ほんをよむ 使い方=つかいかた 保存した言葉=ほぞんしたことば 異なる=ことなる
        """;
    for (Lexicon.Word word : Lexicon.WORDS) add(word.kanji, word.kana);
    for (String row : rows.trim().split("\\s+")) {
      int equals = row.indexOf('=');
      if (equals > 0) add(row.substring(0, equals), row.substring(equals + 1));
    }
    for (List<Part> parts : BY_FIRST.values())
      parts.sort(Comparator.comparingInt((Part p) -> p.writing.length()).reversed());
  }

  private static void add(String word, String reading) {
    List<Part> list = BY_FIRST.computeIfAbsent(word.charAt(0), k -> new ArrayList<>());
    list.removeIf(part -> part.writing.equals(word));
    list.add(new Part(word, reading));
  }

  static Part match(String input, int i) {
    List<Part> parts = BY_FIRST.get(input.charAt(i));
    if (parts != null) for (Part part : parts) if (input.startsWith(part.writing, i)) return part;
    return null;
  }

  static String kana(String input) {
    StringBuilder out = new StringBuilder();
    for (int i = 0; i < input.length(); ) {
      Part p = match(input, i);
      if (p != null) {
        out.append(p.reading);
        i += p.writing.length();
      } else {
        out.append(input.charAt(i));
        i++;
      }
    }
    return out.toString();
  }
}
