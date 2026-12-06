package dev.kotoba.launcher;

final class SettingsCaptionTest {
  public static void main(String[] args) {
    String[][] cases = {
      {"ホーム画面のアプリの並び方","ホームがめんのアプリのならびかた"},
      {"テーマ・明るさ・季節の色","テーマ・あかるさ・きせつのいろ"},
      {"読み方・あいさつ・名前","よみかた・あいさつ・なまえ"},
      {"操作音・音量・動き","そうさおん・おんりょう・うごき"},
      {"操作音・振動・動き","そうさおん・しんどう・うごき"},
      {"ホームアプリ・AnkiDroid","ホームアプリ・AnkiDroid"},
      {"再生バーの通知アクセス","さいせいバーのつうちアクセス"},
      {"バックアップ・使い方","バックアップ・つかいかた"},
      {"アプリ一覧で使いやすい側を選べます。","アプリいちらんでつかいやすいがわをえらべます。"},
      {"最新版を使用中です。","さいしんばんをしようちゅうです。"},
      {"ことばを使用中","ことばをしようちゅう"},{"ことばは未設定","ことばはみせってい"},
      {"許可済み","きょかずみ"},{"未許可・任意","みきょか・にんい"},
      {"未インストール・任意","みインストール・にんい"},{"書き出し時に確認","かきだしじにかくにん"},
      {"ホーム画面・スライダーの位置","ホームがめん・スライダーのいち"},
      {"テーマ・表示モード・書体","テーマ・ひょうじモード・しょたい"},
      {"既定のホーム・AnkiDroid","きていのホーム・AnkiDroid"},
      {"再生バー・表示効果・通知アクセス","さいせいバー・ひょうじこうか・つうちアクセス"},
      {"再生とAnkiDroidの連携は任意です。","さいせいとAnkiDroidのれんけいはにんいです。"},
      {"アプリと言葉で使いやすい側を選べます。","アプリとことばでつかいやすいがわをえらべます。"}
    };
    for (String[] row : cases) {
      java.util.List<SettingsCaption.Part> parts = SettingsCaption.parts(row[0]);
      StringBuilder plain = new StringBuilder();
      for (SettingsCaption.Part p : parts) plain.append(p.text);
      if (!row[0].contentEquals(plain) || !row[1].equals(SettingsCaption.reading(parts)))
        throw new AssertionError("Wrong Settings caption reading for " + row[0]);
    }
    System.out.println(cases.length + " Settings caption readings passed");
  }
}
