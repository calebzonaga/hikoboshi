package qa.hikoboshi.mediafixture;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.IBinder;
import android.os.SystemClock;
import android.util.Log;

public final class PlayerService extends Service {
  private static final String TAG = "HikoMediaFixture";
  private static final String CHANNEL = "synthetic-controls";
  private static final String TITLE = "Fixture Track 01";
  private static final String ARTIST = "Fixture Artist";
  private static final long DURATION = 300_000L;
  private MediaSession session;
  private boolean playing;
  private long position = 15_000L;
  private long updated;
  private int track = 1;

  @Override public void onCreate() {
    super.onCreate();
    session = new MediaSession(this, TAG);
    session.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS
        | MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
    PendingIntent open = PendingIntent.getActivity(this, 0,
        new Intent(this, PlayerActivity.class), PendingIntent.FLAG_IMMUTABLE);
    session.setSessionActivity(open);
    session.setCallback(new MediaSession.Callback() {
      @Override public void onPlay() { publish("callback-play", true, current()); }
      @Override public void onPause() { publish("callback-pause", false, current()); }
      @Override public void onSeekTo(long to) { publish("callback-seek", playing, to); }
      @Override public void onSkipToNext() {
        track++;
        setTrack();
        publish("callback-next", playing, 0L);
      }
      @Override public void onSkipToPrevious() {
        track = Math.max(1, track - 1);
        setTrack();
        publish("callback-previous", playing, 0L);
      }
    });
    setTrack();
    publish("init", true, position);
    session.setActive(true);
    NotificationManager notifications = getSystemService(NotificationManager.class);
    notifications.createNotificationChannel(
        new NotificationChannel(CHANNEL, "Synthetic QA Media", NotificationManager.IMPORTANCE_LOW));
    Notification notification = new Notification.Builder(this, CHANNEL)
        .setContentTitle(TITLE).setContentText(ARTIST).setContentIntent(open)
        .setSmallIcon(android.R.drawable.ic_media_play)
        .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()))
        .setOngoing(true).build();
    startForeground(29, notification);
  }

  @Override public int onStartCommand(Intent intent, int flags, int startId) {
    String command = intent == null ? null : intent.getStringExtra("command");
    if ("play".equals(command)) publish("fixture-play", true, 15_000L);
    else if ("pause".equals(command)) publish("fixture-pause", false, current());
    else if ("seek".equals(command)) publish("fixture-seek", playing, intent.getLongExtra("position", 45_000L));
    else if ("stop".equals(command)) stopSelf();
    return START_NOT_STICKY;
  }

  private void setTrack() {
    String title = track == 1 ? TITLE : "Fixture Track " + track;
    session.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, title)
        .putString(MediaMetadata.METADATA_KEY_ARTIST, ARTIST)
        .putLong(MediaMetadata.METADATA_KEY_DURATION, DURATION).build());
  }
  private long current() {
    return Math.min(DURATION, position + (playing ? Math.max(0, SystemClock.elapsedRealtime() - updated) : 0));
  }
  private void publish(String reason, boolean shouldPlay, long to) {
    playing = shouldPlay;
    position = Math.max(0L, Math.min(DURATION, to));
    updated = SystemClock.elapsedRealtime();
    session.setPlaybackState(new PlaybackState.Builder()
        .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE
            | PlaybackState.ACTION_SEEK_TO | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS)
        .setState(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED,
            position, playing ? 1f : 0f, updated).build());
    Log.i(TAG, reason + " state=" + (playing ? "PLAYING" : "PAUSED") + " position=" + position + " track=" + track);
  }
  @Override public void onDestroy() {
    session.release();
    stopForeground(true);
    super.onDestroy();
  }
  @Override public IBinder onBind(Intent intent) { return null; }
}
