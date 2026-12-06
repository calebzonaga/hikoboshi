package dev.kotoba.launcher;

import java.util.HashSet;
import java.util.List;

final class SettingsSearchTargetTest {
  public static void main(String[] args) {
    first("　ＣＲＴ　", SettingsSearchTarget.CRT);
    first("おーれっど", SettingsSearchTarget.OLED);
    first("はどう", null);
    first("なみうつ", SettingsSearchTarget.WAVE);
    first("real waveform", SettingsSearchTarget.LIVE_WAVE);
    first("じつはけい", SettingsSearchTarget.LIVE_WAVE);
    first("ﾄﾞｯﾄ書体", SettingsSearchTarget.PIXEL_FONT);
    first("font", SettingsSearchTarget.FONT);
    first("vibration", SettingsSearchTarget.HAPTICS);
    first("通知アクセス", SettingsSearchTarget.PLAYBACK_ACCESS);
    first("remap", SettingsSearchTarget.HOME_QUICK_ACTIONS);
    first("クイック操作", SettingsSearchTarget.HOME_QUICK_ACTIONS);
    first("設定", null);
    first("", null);
    first("a", null);
    List<SettingsSearchTarget> matches = SettingsSearchTarget.matches("access");
    check(matches.size() == 1, "aliases don't produce duplicate results");
    check(SettingsSearchTarget.PLAYBACK_ACCESS.topic == 5, "notification access is in Playback");
    var tags = new HashSet<String>();
    for (SettingsSearchTarget target : SettingsSearchTarget.values())
      check(tags.add(target.tag()), "each control has a stable unique tag");
    System.out.println("SettingsSearchTargetTest passed");
  }

  private static void first(String query, SettingsSearchTarget expected) {
    List<SettingsSearchTarget> matches = SettingsSearchTarget.matches(query);
    check(expected == null ? matches.isEmpty() : !matches.isEmpty() && matches.get(0) == expected,
        "Unexpected match for " + query + ": " + matches);
  }

  private static void check(boolean condition, String message) {
    if (!condition) throw new AssertionError(message);
  }
}
