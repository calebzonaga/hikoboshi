package dev.kotoba.launcher;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** Batch assignment for Android games. The caller decides which packages are games. */
final class GameKanjiIcons {
  private GameKanjiIcons() {}

  // A broad, mostly familiar set of single-character motifs: action, terrain, creatures,
  // building, tricks, and travel. The same inventory gets the same assignments.
  private static final String MOTIFS =
      "剣盾弓槍戦武闘忍勇王冠宝鍵城門塔壁砦陣旗旅路翼飛駆走競速跳投打蹴"
          + "炎氷雷風雲星月空光影闇雪雨霧嵐波海河泉山峰谷森樹林草花竹岩砂洞"
          + "竜龍獣鳥鷹鶴猫虎狼狐熊馬鯨魚蝶虫蜂象鹿兎鳳"
          + "力技心魂魔術妖鬼神幻夢謎盤札棋碁数点図知策閃煌"
          + "匠工建鍛鉄鋼銀金鉱晶壺船舟帆港航宙機輪車砲弾響音奏舞歌劇祭";
  private static final int FIRST_IDEOGRAPH = 0x4e00;
  private static final int LAST_IDEOGRAPH = 0x9fff;

  /**
   * Assign once per catalog scan, by package rather than launcher activity. Sorting only
   * detected games makes collision resolution independent of locale, labels and query order.
   * Custom Home icons remain the caller's responsibility.
   */
  static Map<String, String> assign(Iterable<String> gamePackages) {
    TreeSet<String> ordered = new TreeSet<>();
    for (String pkg : gamePackages) {
      if (pkg != null && !pkg.isEmpty()) ordered.add(pkg);
    }
    if (ordered.isEmpty()) return Collections.emptyMap();

    Map<String, String> assignments = new HashMap<>();
    Set<Character> used = new HashSet<>();
    int fallback = FIRST_IDEOGRAPH;
    for (String pkg : ordered) {
      int index = Math.floorMod(pkg.hashCode(), MOTIFS.length());
      char chosen = 0;
      for (int offset = 0; offset < MOTIFS.length(); offset++) {
        char candidate = MOTIFS.charAt((index + offset) % MOTIFS.length());
        if (used.add(candidate)) {
          chosen = candidate;
          break;
        }
      }
      // An unusually large catalog can exhaust the curated pool. Expand to unified
      // ideographs instead of giving all remaining games the same generic icon.
      if (chosen == 0) {
        while (fallback <= LAST_IDEOGRAPH && !used.add((char) fallback)) fallback++;
        if (fallback > LAST_IDEOGRAPH) break;
        chosen = (char) fallback++;
      }
      assignments.put(pkg, String.valueOf(chosen));
    }
    return assignments;
  }
}
