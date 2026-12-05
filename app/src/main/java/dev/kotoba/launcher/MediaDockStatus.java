package dev.kotoba.launcher;

import java.util.List;
import java.util.function.Function;

/** The status is independent of whether a player publishes a title or artist. */
enum MediaDockStatus {
  CHECKING("再生情報を確認中", "さいせいじょうほうをかくにんちゅう", "Checking playback information."),
  PERMISSION_OFF("通知アクセスなし", "つうちアクセスなし", "Media notification access is off."),
  UNAVAILABLE("再生情報を取得できません", "さいせいじょうほうをしゅとくできません",
      "Playback information is unavailable."),
  NO_SESSION("再生なし", "さいせいなし", "No active media session."),
  UNKNOWN("再生状態不明", "さいせいじょうたいふめい", "The player has not reported a playback state."),
  PLAYING("再生中", "さいせいちゅう", "Playing."),
  PAUSED("一時停止中", "いちじていしちゅう", "Paused."),
  BUFFERING("読み込み中", "よみこみちゅう", "The player is buffering."),
  CONNECTING("接続中", "せつぞくちゅう", "The player is connecting."),
  STOPPED("停止中", "ていしちゅう", "Playback is stopped."),
  SEEKING("再生位置を変更中", "さいせいいちをへんこうちゅう", "The player is changing position."),
  ERROR("再生エラー", "さいせいエラー", "The player reported a playback error.");

  final String japanese;
  final String reading;
  final String english;

  MediaDockStatus(String japanese, String reading, String english) {
    this.japanese = japanese;
    this.reading = reading;
    this.english = english;
  }

  static MediaDockStatus resolve(Boolean access, boolean snapshot, boolean unavailable,
      boolean hasSession, MediaDockStatus observed) {
    if (Boolean.FALSE.equals(access)) return PERMISSION_OFF;
    if (unavailable) return UNAVAILABLE;
    if (access == null || !snapshot) return CHECKING;
    if (!hasSession) return NO_SESSION;
    return observed == null ? UNKNOWN : observed;
  }

  /** Sample each visited controller once. The winning controller gets a fresh snapshot after binding. */
  static <T> T selectSession(List<T> sessions, Function<T, MediaDockStatus> stateOf) {
    if (sessions == null || sessions.isEmpty()) return null;
    T firstUsable = null;
    for (T session : sessions) {
      MediaDockStatus state = stateOf.apply(session);
      if (state == PLAYING) return session;
      if (firstUsable == null && (state == PAUSED || state == BUFFERING)) firstUsable = session;
    }
    return firstUsable == null ? sessions.get(0) : firstUsable;
  }

  /** Position, speed and update time affect the seek bar, not the dock controls or labels. */
  static boolean redrawControls(boolean hadState, int oldState, long oldActions,
      boolean hasState, int newState, long newActions) {
    return hadState != hasState || hasState && (oldState != newState || oldActions != newActions);
  }

  Hint hint(boolean canOpenPlayer) {
    switch (this) {
      case PERMISSION_OFF: return Hint.SETTINGS;
      case NO_SESSION: return canOpenPlayer ? Hint.LAST_PLAYER : Hint.START_OTHER_APP;
      case CHECKING:
      case UNAVAILABLE: return Hint.MUSIC;
      default: return Hint.NO_TITLE;
    }
  }

  enum Hint {
    SETTINGS("設定の「再生」で許可", "せっていの「さいせい」できょか",
        "Go to Settings, then Playback, to enable notification access."),
    LAST_PLAYER("最後のアプリを開く", "さいごのアプリをひらく", "Open the last player app."),
    START_OTHER_APP("音楽アプリを開いて再生", "おんがくアプリをひらいてさいせい",
        "Start playback in a music or podcast app."),
    MUSIC("音楽・ポッドキャスト", "おんがく・ポッドキャスト", "Music and podcasts."),
    NO_TITLE("曲名なし", "きょくめいなし", "No track title was provided.");

    final String japanese;
    final String reading;
    final String english;

    Hint(String japanese, String reading, String english) {
      this.japanese = japanese;
      this.reading = reading;
      this.english = english;
    }
  }
}
