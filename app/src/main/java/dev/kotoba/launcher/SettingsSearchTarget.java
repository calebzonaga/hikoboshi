package dev.kotoba.launcher;

import java.util.ArrayList;
import java.util.List;

/** Search follows named launcher controls, never permission intents or setting mutations. */
enum SettingsSearchTarget {
  HOME_QUICK_ACTIONS(0, "homeQuickActions", "クイック操作", "クイックそうさ", "Home quick actions",
      "remap", "remap shortcuts", "quick actions"),
  CRT(1, "crtFilter", "CRTフィルター", "CRTフィルター", "CRT filter", "scanlines"),
  FONT(1, "typeface", "文字の書体", "もじのしょたい", "Typeface", "font"),
  PIXEL_FONT(1, "pixelTypeface", "ドット（16×16）", "ドット", "Pixel typeface",
      "pixel font", "ドット書体", "16 bit"),
  THEME(1, "palette", "テーマの色", "テーマのいろ", "Theme colors", "theme", "palette", "テーマ"),
  OLED(1, "oledBlack", "OLEDブラック", "オーレッドブラック", "OLED black", "oled"),
  SEARCH_KEYBOARD(2, "searchKanaPilot", "検索キーボード（ベータ）", "けんさくキーボード",
      "Search keyboard", "keyboard", "T9", "flick keyboard"),
  MOTION(3, "motion", "アニメーション", "アニメーション", "Animations", "motion", "動き", "うごき"),
  HAPTICS(3, "launcherHaptics", "操作時の振動", "そうさじのしんどう", "Haptics",
      "vibration", "振動", "しんどう"),
  SOUNDS(3, "sounds", "操作音", "そうさおん", "Sound effects", "ui sounds"),
  PLAYBACK_ACCESS(5, "playbackAccess", "通知へのアクセス", "つうちへのアクセス",
      "Playback notification access", "media access", "notification access", "通知アクセス"),
  WAVE(5, "mediaWave", "波打つ再生バー", "なみうつさいせいバー", "Playback wave", "progress wave"),
  LIVE_WAVE(5, "mediaLiveWave", "曲の実波形", "きょくのじつはけい",
      "Song waveform", "live waveform", "real waveform", "実波形"),
  VISUALIZER(5, "mediaVisualizer", "ミニビジュアライザー", "ミニビジュアライザー",
      "Mini visualizer", "visualizer");

  final int topic;
  final String key, title, reading, english;
  private final String[] keys;

  SettingsSearchTarget(int topic, String key, String title, String reading, String english,
      String... aliases) {
    this.topic = topic;
    this.key = key;
    this.title = title;
    this.reading = reading;
    this.english = english;
    this.keys = new String[aliases.length + 3];
    keys[0] = normalize(title);
    keys[1] = normalize(reading);
    keys[2] = normalize(english);
    for (int i = 0; i < aliases.length; i++) keys[i + 3] = normalize(aliases[i]);
  }

  String tag() { return tag(key); }

  static String tag(String key) { return "settingsSearch:" + key; }

  static List<SettingsSearchTarget> matches(String query) {
    return matchesReadingKey(normalize(query));
  }

  static List<SettingsSearchTarget> matchesReadingKey(String queryKey) {
    List<SettingsSearchTarget> exact = new ArrayList<>();
    if (queryKey.codePointCount(0, queryKey.length()) < 2) return exact;
    List<SettingsSearchTarget> partial = new ArrayList<>();
    for (SettingsSearchTarget item : values()) {
      boolean near = false, equal = false;
      for (String alias : item.keys) {
        if (alias.equals(queryKey)) equal = true;
        else if (alias.contains(queryKey)) near = true;
      }
      if (equal) exact.add(item);
      else if (near) partial.add(item);
    }
    exact.addAll(partial);
    return exact.subList(0, Math.min(exact.size(), 5));
  }

  private static String normalize(String value) {
    return AppSearchOrder.readingKey(AppSearchOrder.labelKey(value));
  }
}
