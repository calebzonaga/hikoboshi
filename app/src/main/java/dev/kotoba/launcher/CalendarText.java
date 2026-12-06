package dev.kotoba.launcher;

import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;

final class CalendarText {
  static String season(LocalDate d, boolean southernHemisphere) {
    return season(southernHemisphere ? d.plusMonths(6) : d);
  }

  static String season(LocalDate d) {
    int m = d.getMonthValue();
    return m >= 3 && m <= 5 ? "春" : m >= 6 && m <= 8 ? "夏" : m >= 9 && m <= 11 ? "秋" : "冬";
  }

  static String dateReading(LocalDate d) {
    String[] months = {
      "いちがつ", "にがつ", "さんがつ", "しがつ", "ごがつ", "ろくがつ", "しちがつ", "はちがつ", "くがつ", "じゅうがつ", "じゅういちがつ",
      "じゅうにがつ"
    };
    String[] days = {
      "ついたち",
      "ふつか",
      "みっか",
      "よっか",
      "いつか",
      "むいか",
      "なのか",
      "ようか",
      "ここのか",
      "とおか",
      "じゅういちにち",
      "じゅうににち",
      "じゅうさんにち",
      "じゅうよっか",
      "じゅうごにち",
      "じゅうろくにち",
      "じゅうしちにち",
      "じゅうはちにち",
      "じゅうくにち",
      "はつか",
      "にじゅういちにち",
      "にじゅうににち",
      "にじゅうさんにち",
      "にじゅうよっか",
      "にじゅうごにち",
      "にじゅうろくにち",
      "にじゅうしちにち",
      "にじゅうはちにち",
      "にじゅうくにち",
      "さんじゅうにち",
      "さんじゅういちにち"
    };
    return months[d.getMonthValue() - 1] + " " + days[d.getDayOfMonth() - 1];
  }

  private static final Map<Integer, Map<LocalDate, String[]>> usCache = new LinkedHashMap<>(),
      jpCache = new LinkedHashMap<>();

  static String weekday(LocalDate d) {
    return "月火水木金土日".substring(d.getDayOfWeek().getValue() - 1, d.getDayOfWeek().getValue()) + "曜日";
  }

  static LocalDate nth(int y, int m, DayOfWeek w, int n) {
    return LocalDate.of(y, m, 1).with(TemporalAdjusters.dayOfWeekInMonth(n, w));
  }

  static void add(Map<LocalDate, String[]> m, LocalDate d, String... phrases) {
    m.put(d, phrases);
  }

  static Map<LocalDate, String[]> us(int y) {
    if (usCache.containsKey(y)) return usCache.get(y);
    Map<LocalDate, String[]> m = new HashMap<>();
    add(m, LocalDate.of(y, 1, 1), "明けましておめでとう。", "今年もよろしくね。");
    add(m, nth(y, 1, DayOfWeek.MONDAY, 3), "今日はキング牧師の日。", "平等について考える日だね。");
    add(m, nth(y, 2, DayOfWeek.MONDAY, 3), "今日は大統領の日。", "アメリカの歴史を振り返る日だね。");
    add(
        m,
        LocalDate.of(y, 5, 31).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)),
        "今日は戦没者をしのぶ日。",
        "静かに祈る時間を。");
    add(m, LocalDate.of(y, 6, 19), "今日はジューンティーンス。", "自由の歴史を振り返る日。");
    add(m, LocalDate.of(y, 7, 4), "今日は独立記念日だね。", "花火が見られるかな？");
    add(m, nth(y, 9, DayOfWeek.MONDAY, 1), "今日は労働者の日。", "ゆっくり休めるといいね。");
    add(m, nth(y, 10, DayOfWeek.MONDAY, 2), "今日はコロンブスの日。", "先住民の歴史にも思いを寄せよう。");
    add(m, LocalDate.of(y, 11, 11), "今日は退役軍人の日。", "感謝の気持ちを忘れずに。");
    add(m, nth(y, 11, DayOfWeek.THURSDAY, 4), "今日は感謝祭。", "何に感謝してる？");
    add(m, LocalDate.of(y, 12, 25), "メリークリスマス！", "素敵なクリスマスを。");
    Map<LocalDate, String[]> observed = new HashMap<>(m);
    for (LocalDate d : m.keySet()) {
      if (d.getDayOfWeek() == DayOfWeek.SATURDAY) observed.putIfAbsent(d.minusDays(1), m.get(d));
      if (d.getDayOfWeek() == DayOfWeek.SUNDAY) observed.putIfAbsent(d.plusDays(1), m.get(d));
    }
    if (usCache.size() >= 5) usCache.remove(usCache.keySet().iterator().next());
    usCache.put(y, observed);
    return observed;
  }

  static Map<LocalDate, String[]> jp(int y) {
    if (jpCache.containsKey(y)) return jpCache.get(y);
    Map<LocalDate, String[]> m = new HashMap<>();
    add(m, LocalDate.of(y, 1, 1), "明けましておめでとう。", "今年もよろしくね。");
    add(m, nth(y, 1, DayOfWeek.MONDAY, 2), "今日は成人の日。", "新成人のみなさん、おめでとう。");
    add(m, LocalDate.of(y, 2, 11), "今日は建国記念の日。", "日本の歴史を振り返る日。");
    add(m, LocalDate.of(y, 2, 23), "今日は天皇誕生日。", "天皇誕生日だね。");
    // Approximation valid for contemporary years; replace with official annual data before
    // production.
    int spring =
        y == 2026
            ? 20
            : y == 2027
                ? 21
                : (int) (20.8431 + 0.242194 * (y - 1980) - Math.floor((y - 1980) / 4.0));
    int autumn =
        y == 2026 || y == 2027
            ? 23
            : (int) (23.2488 + 0.242194 * (y - 1980) - Math.floor((y - 1980) / 4.0));
    add(m, LocalDate.of(y, 3, spring), "今日は春分の日。", "春の気配を感じるね。");
    add(m, LocalDate.of(y, 4, 29), "今日は昭和の日。", "昭和の時代を振り返る日。");
    add(m, LocalDate.of(y, 5, 3), "今日は憲法記念日。", "ゴールデンウィークだね。");
    add(m, LocalDate.of(y, 5, 4), "今日はみどりの日。", "緑を見に出かけたいね。");
    add(m, LocalDate.of(y, 5, 5), "今日はこどもの日。", "こいのぼりが空を泳ぐ日だね。");
    add(m, nth(y, 7, DayOfWeek.MONDAY, 3), "今日は海の日。", "海を見に行きたいね。");
    add(m, LocalDate.of(y, 8, 11), "今日は山の日。", "山の空気が恋しいね。");
    add(m, nth(y, 9, DayOfWeek.MONDAY, 3), "今日は敬老の日。", "大切な人に感謝を。");
    add(m, LocalDate.of(y, 9, autumn), "今日は秋分の日。", "秋の風が気持ちいいね。");
    add(m, nth(y, 10, DayOfWeek.MONDAY, 2), "今日はスポーツの日。", "少し体を動かそうか。");
    add(m, LocalDate.of(y, 11, 3), "今日は文化の日。", "何か読んでみようか。");
    add(m, LocalDate.of(y, 11, 23), "今日は勤労感謝の日。", "いつもお疲れさま。");
    if (y == 2020 || y == 2021) {
      m.remove(nth(y, 7, DayOfWeek.MONDAY, 3));
      m.remove(nth(y, 10, DayOfWeek.MONDAY, 2));
      m.remove(LocalDate.of(y, 8, 11));
      add(m, LocalDate.of(y, 7, y == 2020 ? 23 : 22), "今日は海の日。", "海を見に行きたいね。");
      add(m, LocalDate.of(y, 7, y == 2020 ? 24 : 23), "今日はスポーツの日。", "少し体を動かそうか。");
      add(m, LocalDate.of(y, 8, y == 2020 ? 10 : 8), "今日は山の日。", "山の空気が恋しいね。");
    }
    for (LocalDate d : new ArrayList<>(m.keySet()))
      if (d.getDayOfWeek() == DayOfWeek.SUNDAY) {
        LocalDate next = d.plusDays(1);
        while (m.containsKey(next)) next = next.plusDays(1);
        add(m, next, "今日は振替休日。", "ゆっくり過ごそう。");
      }
    for (LocalDate d = LocalDate.of(y, 1, 2); d.getYear() == y; d = d.plusDays(1))
      if (!m.containsKey(d) && m.containsKey(d.minusDays(1)) && m.containsKey(d.plusDays(1)))
        add(m, d, "今日は国民の休日。", "いい休日を。");
    if (jpCache.size() >= 5) jpCache.remove(jpCache.keySet().iterator().next());
    jpCache.put(y, m);
    return m;
  }

  private static final String[] MORNING =
      {"おはよう。今日もいい一日を。", "朝だね。何をしようか？", "おはよう。ゆっくり始めよう。", "よく眠れた？", "新しい一日だね。"};
  private static final String[] MIDDAY =
      {"こんにちは。調子はどう？", "少し休もうか。", "今日も少しずつ。", "何か面白いことはあった？", "お昼は何を食べた？"};
  private static final String[] EVENING =
      {"お疲れさま。今日はどうだった？", "こんばんは。ゆっくりしよう。", "今日も一日お疲れさま。", "そろそろ休もうか。", "いい夢を。"};

  private static String[] familiarGreetings(DayPart part) {
    return switch (part) {
      case MORNING -> MORNING;
      case AFTERNOON -> MIDDAY;
      case NIGHT -> EVENING;
    };
  }

  static String greeting(
      ZonedDateTime local, ZonedDateTime tokyo, boolean useTokyo, String name, int salt) {
    return greeting(local, tokyo, useTokyo, name, salt, false);
  }

  static String greeting(
      ZonedDateTime local,
      ZonedDateTime tokyo,
      boolean useTokyo,
      String name,
      int salt,
      boolean simple) {
    return greeting(local, tokyo, useTokyo, name, salt, simple, false);
  }

  static String greeting(
      ZonedDateTime local, ZonedDateTime tokyo, boolean useTokyo, String name, int salt,
      boolean simple, boolean southernHemisphere) {
    ZonedDateTime active = useTokyo ? tokyo : local;
    LocalDate d = active.toLocalDate();
    String[] phrases = jp(tokyo.getYear()).get(tokyo.toLocalDate());
    if (phrases == null) {
      phrases = us(local.getYear()).get(local.toLocalDate());
      if (phrases == null) phrases = us(local.getYear() + 1).get(local.toLocalDate());
    }
    if (phrases == null) phrases = cultural(tokyo.toLocalDate(), local.toLocalDate());
    int h = active.getHour();
    String result;
    if (phrases != null || simple) {
      if (phrases == null) phrases = familiarGreetings(DayPart.at(h));
      int count = simple ? Math.min(2, phrases.length) : phrases.length;
      result = phrases[(int) Math.floorMod(d.toEpochDay() * 31 + (h / 6) * 17 + salt, (long) count)];
    } else {
      // Retain every existing everyday line. Add the situational lines without constructing
      // merged pools or introducing work between existing clock updates.
      DayPart part = DayPart.at(h);
      String[] familiar = familiarGreetings(part);
      String[][] everyday = GreetingLines.forDayPart(part);
      String[][] seasonal = GreetingLines.forSeason(season(d, southernHemisphere && !useTokyo));
      int everydayEnd = familiar.length + everyday.length;
      int count = everydayEnd + seasonal.length;
      int index = (int) Math.floorMod(d.toEpochDay() * 31 + part.ordinal() * 17 + salt, (long) count);
      if (index < familiar.length) result = familiar[index];
      else if (index < everydayEnd) result = everyday[index - familiar.length][0];
      else result = seasonal[index - everydayEnd][0];
    }
    return !name.isEmpty() && Math.floorMod(d.toEpochDay() + salt, 4L) == 0
        ? name + "さん、" + result
        : result;
  }

  private static String[] cultural(LocalDate jp, LocalDate us) {
    // Encode month/day as MMDD for the same branch order without building strings.
    int j = jp.getMonthValue() * 100 + jp.getDayOfMonth();
    int u = us.getMonthValue() * 100 + us.getDayOfMonth();
    switch (j) {
      case 203:
        if (jp.getYear() == 2025) break;
        return new String[] {"節分だね。", "豆をまこうか。"};
      case 303:
        return new String[] {"今日はひな祭り。", "桃の花がきれいだね。"};
      case 314:
        return new String[] {"今日はホワイトデー。", "お返しは決まった？"};
      case 707:
        return new String[] {"今日は七夕。", "何を願う？"};
      case 813:
      case 814:
      case 815:
      case 816:
        return new String[] {"お盆だね。", "大切な人を思い出す日。"};
      case 1115:
        return new String[] {"今日は七五三。", "成長をお祝いしよう。"};
      case 1231:
        return new String[] {"大晦日だね。よいお年を！", "年越しそばは食べる？"};
    }
    if (j == 202 && jp.getYear() == 2025) return new String[] {"節分だね。", "豆をまこうか。"};
    if (us.equals(nth(us.getYear(), 5, DayOfWeek.SUNDAY, 2)))
      return new String[] {"今日は母の日。", "いつものありがとうを伝えよう。"};
    if (us.equals(nth(us.getYear(), 6, DayOfWeek.SUNDAY, 3)))
      return new String[] {"今日は父の日。", "いつものありがとうを伝えよう。"};
    switch (u) {
      case 214:
        return new String[] {"今日はバレンタインデー。", "甘いものが食べたいね。"};
      case 1031:
        return new String[] {"ハッピーハロウィン！", "お菓子の準備はできた？"};
      case 1224:
        return new String[] {"クリスマスイブだね。", "すてきな夜を。"};
      case 1231:
        return new String[] {"今年もありがとう。", "よいお年を！"};
      default:
        return null;
    }
  }
}
