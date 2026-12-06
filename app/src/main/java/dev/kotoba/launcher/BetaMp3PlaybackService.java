package dev.kotoba.launcher;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.content.res.AssetFileDescriptor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadata;
import android.media.MediaPlayer;
import android.media.audiofx.Visualizer;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Build;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.PowerManager;
import android.os.Process;
import android.os.SystemClock;
import android.provider.OpenableColumns;
import android.system.ErrnoException;
import android.system.Os;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadPoolExecutor;

/** Opt-in native playback of a single user-selected local MP3; no library scan or auto-resume. */
public final class BetaMp3PlaybackService extends Service {
  interface Listener {
    void onSessionChanged(MediaSession.Token token);
    default void onError(String message) {}
    default void onCompleted() {}
    default void onWaveform(int state, float[] samples) {}
  }

  private static final Handler MAIN = new Handler(Looper.getMainLooper());
  private static final String CHANNEL = "hikoboshi-beta-mp3", REQUEST = "hiko-mp3-request";
  private static final String TOGGLE = "dev.kotoba.launcher.BETA_MP3_TOGGLE";
  private static final String STOP = "dev.kotoba.launcher.BETA_MP3_STOP";
  private static final int NOTIFICATION = 20672;
  private static final long PAUSE_TIMEOUT_MS = 5 * 60_000L, OPEN_TIMEOUT_MS = 25_000L;
  private static final String DEFAULT_TITLE = "Local MP3";
  private static final int COVER_SIDE = 320;
  private static final AudioAttributes MUSIC = new AudioAttributes.Builder()
      .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
      .build();

  // Request selection, notifications, and public API are main-thread only.
  private static long nextId;
  private static volatile Request wanted;
  private static volatile boolean localWaveformEnabled;
  private static volatile long localWaveformGeneration;
  private static BetaMp3PlaybackService running;
  private static MediaSession.Token token;
  private static Listener listener;
  private HandlerThread audioThread;
  private Handler audio;
  private final ThreadPoolExecutor artworkIo = IdleWorker.serial("Hikoboshi-mp3-cover", 2_000L);
  private AudioManager manager;
  private Request foreground;
  private final Runnable openTimeout = () -> {
    Request request = foreground;
    if (request != null && !request.ready)
      ended(request, "The selected MP3 did not open in time.", false);
  };
  private boolean listeningNoisy;
  private int latestStartId;

  // Every player and audio-focus operation (including callbacks) runs on audioThread.
  private Track playing;

  static void setListener(Listener replacement) {
    requireMain();
    listener = replacement;
    if (replacement == null) setWaveformEnabled(false);
    if (replacement != null) replacement.onSessionChanged(token);
  }

  static void setWaveformEnabled(boolean enabled) {
    requireMain();
    if (localWaveformEnabled == enabled) return;
    localWaveformEnabled = enabled;
    localWaveformGeneration++;
    BetaMp3PlaybackService service = running;
    if (service != null) service.audio.post(() -> {
      if (service.playing != null) service.playing.syncWaveform();
    });
  }

  static MediaSession.Token token() {
    requireMain();
    return token;
  }

  static MediaController controller(Context context) {
    MediaSession.Token active = token();
    return active == null ? null : new MediaController(context.getApplicationContext(), active);
  }

  static void play(Context context, Uri uri) {
    play(context, uri, null);
  }

  static void play(Context context, Uri uri, String title) {
    requireMain();
    if (uri == null || !ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())
        || uri.getAuthority() == null || uri.getAuthority().isEmpty())
      throw new IllegalArgumentException("Choose an MP3 through the Android file picker.");
    Request old = wanted;
    Request request = new Request(++nextId, uri, safeTitle(title, ""));
    wanted = request;
    if (old != null) old.cancel();
    Intent intent = new Intent(context, BetaMp3PlaybackService.class).putExtra(REQUEST, request.id);
    try {
      context.startForegroundService(intent);
    } catch (RuntimeException unavailable) {
      wanted = null;
      request.cancel();
      if (running != null && old != null) running.retireForeground(old);
      publish(null);
      // No consent, URI or provider values enter app logs or error text.
      throw new IllegalStateException("Could not start MP3 playback.");
    }
  }

  static void stop(Context context) {
    requireMain();
    Request request = wanted;
    wanted = null;
    if (request != null) request.cancel();
    // Avoid stopService on a not-yet-delivered startForegroundService request; it
    // is acknowledged and immediately retired by onStartCommand after delivery.
    if (running != null && running.foreground != null)
      running.retireForeground(running.foreground);
    publish(null);
  }

  private static void requireMain() {
    if (Looper.myLooper() != Looper.getMainLooper())
      throw new IllegalStateException("Local player controls belong on the main thread.");
  }

  private static void publish(MediaSession.Token next) {
    if (token == next) return;
    token = next;
    if (listener != null) listener.onSessionChanged(next);
  }

  private static final class Request {
    final long id;
    final Uri uri;
    final String label;
    final CancellationSignal opening = new CancellationSignal();
    volatile boolean cancelled;
    volatile boolean ready;

    Request(long id, Uri uri, String label) {
      this.id = id;
      this.uri = uri;
      this.label = label;
    }

    void cancel() {
      cancelled = true;
      try { opening.cancel(); } catch (RuntimeException ignored) {}
    }

    boolean current() { return !cancelled && wanted == this; }
  }

  private final BroadcastReceiver noisy = new BroadcastReceiver() {
    @Override public void onReceive(Context context, Intent intent) {
      if (AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(intent.getAction())) audio.post(() -> {
        if (playing != null) playing.pause(true);
      });
    }
  };

  @Override public void onCreate() {
    super.onCreate();
    audioThread = new HandlerThread("Hikoboshi-local-mp3", Process.THREAD_PRIORITY_DEFAULT);
    audioThread.start();
    audio = new Handler(audioThread.getLooper());
    manager = getSystemService(AudioManager.class);
    running = this;
  }

  @Override public int onStartCommand(Intent intent, int flags, int startId) {
    latestStartId = startId;
    String action = intent == null ? null : intent.getAction();
    Request request = wanted;
    long id = intent == null ? 0 : intent.getLongExtra(REQUEST, 0);
    if (TOGGLE.equals(action) || STOP.equals(action)) {
      if (request != null && request.id == id && request.current()) {
        if (STOP.equals(action)) stop(this);
        else audio.post(() -> {
          Track track = playing;
          if (track != null && track.request == request) track.toggle();
        });
      } else if (request == null) stopSelfResult(startId);
      return START_NOT_STICKY;
    }
    if (request == null || request.id != id || !request.current()) {
      if (foreground == null) {
        try { startForeground(NOTIFICATION, notification(null, DEFAULT_TITLE, 0, false),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK); } catch (RuntimeException ignored) {}
      }
      if (request == null) {
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelfResult(startId);
      }
      return START_NOT_STICKY;
    }

    foreground = request;
    MAIN.removeCallbacks(openTimeout);
    try {
      startForeground(NOTIFICATION, notification(null, titleOrDefault(request.label), id, false),
          ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
      if (!listeningNoisy) {
        IntentFilter filter = new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(noisy, filter, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(noisy, filter);
        listeningNoisy = true;
      }
      MAIN.postDelayed(openTimeout, OPEN_TIMEOUT_MS);
      audio.post(() -> {
        if (!request.current()) return;
        replaceTrack(request);
      });
    } catch (RuntimeException unavailable) {
      ended(request, "Could not start MP3 playback.", false);
    }
    return START_NOT_STICKY;
  }

  private void replaceTrack(Request request) {
    if (playing != null) playing.close();
    if (!request.current()) return;
    Track track = new Track(request);
    playing = track;
    track.open();
  }

  private void retireForeground(Request request) {
    if (foreground != request) return;
    foreground = null;
    MAIN.removeCallbacks(openTimeout);
    audio.post(() -> {
      Track track = playing;
      if (track != null && track.request == request) track.close();
    });
    stopForeground(STOP_FOREGROUND_REMOVE);
    // Even a stale notification action advances the service's latest start ID.
    if (latestStartId > 0) stopSelfResult(latestStartId);
    else stopSelf();
  }

  private void ended(Request request, String error, boolean completed) {
    if (wanted != request) return;
    wanted = null;
    request.cancel();
    retireForeground(request);
    publish(null);
    if (listener != null) {
      if (error != null) listener.onError(error);
      else if (completed) listener.onCompleted();
    }
  }

  @Override public void onDestroy() {
    artworkIo.shutdownNow();
    MAIN.removeCallbacks(openTimeout);
    if (listeningNoisy) {
      listeningNoisy = false;
      unregisterReceiver(noisy);
    }
    Request request = foreground;
    foreground = null;
    if (request != null && wanted == request) {
      wanted = null;
      request.cancel();
      publish(null);
    }
    if (running == this) running = null;
    audio.post(() -> {
      if (playing != null) playing.close();
      audioThread.quitSafely();
    });
    super.onDestroy();
  }

  @Override public IBinder onBind(Intent intent) { return null; }

  private Notification notification(MediaSession.Token session, String title, long id, boolean audible) {
    NotificationManager notifications = getSystemService(NotificationManager.class);
    if (notifications == null) throw new IllegalStateException("Local playback notification unavailable");
    notifications.createNotificationChannel(new NotificationChannel(CHANNEL,
        "Local MP3 playback (Beta)", NotificationManager.IMPORTANCE_LOW));
    Intent open = new Intent(this, MainActivity.class).setAction(Intent.ACTION_MAIN)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
    PendingIntent app = PendingIntent.getActivity(this, 0, open,
        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    Notification.Builder builder = new Notification.Builder(this, CHANNEL)
        .setSmallIcon(android.R.drawable.ic_media_play).setContentTitle(title)
        .setContentText("Hikoboshi · Local MP3 (Beta)").setContentIntent(app)
        .setCategory(Notification.CATEGORY_TRANSPORT).setOnlyAlertOnce(true)
        .setShowWhen(false).setOngoing(audible);
    if (id != 0) {
      builder.addAction(new Notification.Action.Builder(audible ? android.R.drawable.ic_media_pause
          : android.R.drawable.ic_media_play, audible ? "Pause" : "Play", transportIntent(TOGGLE, id)).build());
      builder.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel,
          "Stop", transportIntent(STOP, id)).build());
    }
    if (session != null) builder.setStyle(new Notification.MediaStyle().setMediaSession(session)
        .setShowActionsInCompactView(0, 1));
    return builder.build();
  }

  private PendingIntent transportIntent(String action, long id) {
    Intent intent = new Intent(this, BetaMp3PlaybackService.class).setAction(action).putExtra(REQUEST, id);
    return PendingIntent.getService(this, (int) id, intent,
        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
  }

  private final class Track {
    final Request request;
    final Runnable expiry = this::expirePaused;
    final Runnable waveformTick = this::sampleWaveform;
    MediaSession session;
    MediaPlayer player;
    Bitmap cover;
    CoverSource coverSource;
    Future<?> coverJob;
    AudioFocusRequest focus;
    boolean hasFocus, prepared, audible, wantsPlay = true, closed;
    String title = DEFAULT_TITLE;
    long duration;
    int focusGeneration;
    Visualizer waveform;
    byte[] waveformBuffer;
    long lastWaveSignal, waveformGeneration = -1, pendingWaveGeneration;
    boolean waveformFailed, receivedWaveSignal;
    int waveState = LiveWaveformCapture.IDLE;
    private boolean waveformDeliveryQueued;
    private float[] waveformPending;

    Track(Request request) { this.request = request; }

    boolean inUse() { return playing == this && !closed && request.current(); }

    private void expirePaused() {
      if (inUse() && prepared && !wantsPlay && !audible) finish(null, false);
    }

    void open() {
      try {
        title = request.label.isEmpty() ? displayName(request) : request.label;
        if (!inUse()) return;
        // FD only: never let MediaPlayer fall back to URL/playlist data-source resolution.
        try (AssetFileDescriptor fd = getContentResolver().openAssetFileDescriptor(
            request.uri, "r", request.opening)) {
          if (fd == null || !isMp3(fd)) throw new IOException("Not MP3");
          if (!inUse()) return;
          createSession();
          MediaPlayer p = new MediaPlayer();
          player = p;
          p.setAudioAttributes(MUSIC);
          p.setWakeMode(BetaMp3PlaybackService.this, PowerManager.PARTIAL_WAKE_LOCK);
          p.setOnErrorListener((mp, what, extra) -> {
            if (inUse()) finish("This MP3 could not be played.", false);
            return true;
          });
          p.setOnPreparedListener(mp -> {
            if (!inUse()) return;
            prepared = true;
            request.ready = true;
            MAIN.post(() -> {
              if (request.current() && foreground == request) MAIN.removeCallbacks(openTimeout);
            });
            try { duration = Math.max(0, mp.getDuration()); } catch (RuntimeException ignored) {}
            updateMetadata();
            if (wantsPlay) resume();
            else state(PlaybackState.STATE_PAUSED);
            if (inUse()) loadCover();
          });
          p.setOnCompletionListener(mp -> {
            if (inUse()) finish(null, true);
          });
          p.setOnSeekCompleteListener(mp -> {
            if (inUse()) state(audible ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED);
          });
          long length = fd.getLength();
          if (length >= 0) p.setDataSource(fd.getFileDescriptor(), fd.getStartOffset(), length);
          else if (fd.getStartOffset() == 0) p.setDataSource(fd.getFileDescriptor());
          else throw new IOException("Unknown MP3 length");
          // Keep a duplicate of the already validated source; the optional reader
          // uses pread, so it cannot move the MediaPlayer descriptor's file cursor.
          coverSource = CoverSource.open(fd, length);
          state(PlaybackState.STATE_BUFFERING);
          p.prepareAsync();
        }
      } catch (IOException | RuntimeException unavailable) {
        if (inUse()) finish("This file is unavailable or is not an MP3.", false);
      }
    }

    private void createSession() {
      session = new MediaSession(BetaMp3PlaybackService.this, "HikoboshiLocalMp3");
      session.setPlaybackToLocal(MUSIC);
      session.setCallback(new MediaSession.Callback() {
        @Override public void onPlay() { resume(); }
        @Override public void onPause() { pause(true); }
        @Override public void onStop() { if (inUse()) finish(null, false); }
        @Override public void onSeekTo(long millis) { seek(millis); }
      }, audio);
      updateMetadata();
      session.setActive(true);
      MediaSession.Token own = session.getSessionToken();
      MAIN.post(() -> { if (request.current() && foreground == request) publish(own); });
    }

    private void updateMetadata() {
      if (session == null) return;
      MediaMetadata.Builder metadata = new MediaMetadata.Builder()
          .putString(MediaMetadata.METADATA_KEY_TITLE, title)
          .putString(MediaMetadata.METADATA_KEY_ARTIST, "Local MP3 (Beta)")
          .putString(MediaMetadata.METADATA_KEY_MEDIA_ID, Long.toString(request.id));
      if (duration > 0) metadata.putLong(MediaMetadata.METADATA_KEY_DURATION, duration);
      if (cover != null) metadata.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, cover);
      session.setMetadata(metadata.build());
    }

    private void loadCover() {
      CoverSource source = coverSource;
      if (source == null || coverJob != null) return;
      try {
        coverJob = artworkIo.submit(() -> {
          Bitmap found = source.read(request);
          if (found == null) return;
          if (!audio.post(() -> {
            if (!inUse() || source != coverSource) {
              found.recycle();
              return;
            }
            cover = found;
            try { updateMetadata(); } catch (RuntimeException unavailable) {
              // Artwork is optional; playback and notification controls already work.
              cover = null;
            }
          })) found.recycle();
        });
      } catch (RuntimeException unavailable) {
        source.discard();
      }
    }

    private void state(int value) {
      if (!inUse() || session == null) return;
      long actions = PlaybackState.ACTION_STOP;
      if (prepared) actions |= PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE
          | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_SEEK_TO;
      PlaybackState state = new PlaybackState.Builder().setActions(actions)
          .setState(value, position(), audible ? 1f : 0f, SystemClock.elapsedRealtime()).build();
      session.setPlaybackState(state);
      syncWaveform();
      final boolean shownAudible = audible;
      MediaSession.Token own = session.getSessionToken();
      MAIN.post(() -> {
        if (!request.current() || foreground != request) return;
        NotificationManager notifications = getSystemService(NotificationManager.class);
        if (notifications != null) notifications.notify(NOTIFICATION,
            notification(own, title, request.id, shownAudible));
      });
    }

    private long position() {
      if (!prepared || player == null) return PlaybackState.PLAYBACK_POSITION_UNKNOWN;
      try { return Math.max(0, player.getCurrentPosition()); }
      catch (RuntimeException invalid) { return PlaybackState.PLAYBACK_POSITION_UNKNOWN; }
    }

    void toggle() {
      if (!inUse()) return;
      if (wantsPlay) pause(true);
      else resume();
    }

    void resume() {
      if (!inUse()) return;
      wantsPlay = true;
      audio.removeCallbacks(expiry);
      if (!prepared || audible) return;
      if (manager == null) { finish("Android audio playback is unavailable.", false); return; }
      if (focus == null) {
        int generation = ++focusGeneration;
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(MUSIC).setWillPauseWhenDucked(true)
            .setOnAudioFocusChangeListener(change -> changeFocus(generation, change), audio).build();
      }
      try {
        if (!hasFocus) hasFocus = manager.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        if (!hasFocus) { finish("Another app is using audio. Try playing the MP3 again.", false); return; }
        startSound();
      } catch (RuntimeException failed) {
        finish("This MP3 could not be played.", false);
      }
    }

    private void startSound() {
      if (!inUse() || !wantsPlay || !prepared || !hasFocus || audible) return;
      try {
        player.start();
        audible = true;
        state(PlaybackState.STATE_PLAYING);
      } catch (RuntimeException failed) {
        finish("This MP3 could not be played.", false);
      }
    }

    void pause(boolean userOrRoute) {
      if (!inUse()) return;
      if (userOrRoute) wantsPlay = false;
      if (audible) {
        try { player.pause(); }
        catch (RuntimeException invalid) { finish("Playback could not pause.", false); return; }
        audible = false;
      }
      if (userOrRoute) {
        abandonFocus();
        audio.removeCallbacks(expiry);
        audio.postDelayed(expiry, PAUSE_TIMEOUT_MS);
      }
      state(prepared ? PlaybackState.STATE_PAUSED : PlaybackState.STATE_BUFFERING);
    }

    private void changeFocus(int generation, int change) {
      if (!inUse() || focus == null || generation != focusGeneration) return;
      if (change == AudioManager.AUDIOFOCUS_GAIN) {
        hasFocus = true;
        startSound();
      } else if (change == AudioManager.AUDIOFOCUS_LOSS) {
        finish(null, false); // No automatic restart after another player wins long-term focus.
      } else if (change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
          || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) {
        hasFocus = false;
        pause(false);
      }
    }

    private void seek(long millis) {
      if (!inUse() || !prepared || duration <= 0) return;
      try {
        player.seekTo(Math.max(0, Math.min(millis, duration)), MediaPlayer.SEEK_CLOSEST);
      } catch (RuntimeException invalid) {
        finish("This MP3 could not be seeked.", false);
      }
    }

    private void abandonFocus() {
      AudioFocusRequest previous = focus;
      focusGeneration++;
      focus = null;
      hasFocus = false;
      if (manager != null && previous != null)
        try { manager.abandonAudioFocusRequest(previous); } catch (RuntimeException ignored) {}
    }

    private void finish(String error, boolean completed) {
      close();
      MAIN.post(() -> ended(request, error, completed));
    }

    void close() {
      if (closed) return;
      closed = true;
      if (playing == this) playing = null;
      audio.removeCallbacks(expiry);
      wantsPlay = audible = false;
      if (coverJob != null) {
        coverJob.cancel(true);
        artworkIo.purge();
        coverJob = null;
      }
      if (coverSource != null) {
        coverSource.discard();
        coverSource = null;
      }
      cover = null;
      releaseWaveform();
      synchronized (this) { waveformPending = null; }
      abandonFocus();
      if (player != null) {
        try { player.release(); } catch (RuntimeException ignored) {}
        player = null;
      }
      if (session != null) {
        try { session.release(); } catch (RuntimeException ignored) {}
        session = null;
      }
    }

    private void syncWaveform() {
      long generation = localWaveformGeneration;
      if (waveformGeneration != generation) {
        releaseWaveform();
        waveformFailed = false;
        waveformGeneration = generation;
      }
      boolean authorized = localWaveformEnabled
          && checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
      if (!inUse() || !authorized || !audible) {
        releaseWaveform();
        waveformFailed = false;
        emitWaveform(authorized ? LiveWaveformCapture.WAITING : LiveWaveformCapture.IDLE, null);
        return;
      }
      if (waveform != null || waveformFailed) return;
      try {
        int audioSession = player == null ? 0 : player.getAudioSessionId();
        if (audioSession <= 0) throw new IllegalStateException("No local audio session");
        // Never use session zero: it would monitor the device's output mix.
        waveform = new Visualizer(audioSession);
        int[] sizes = Visualizer.getCaptureSizeRange();
        int size = sizes == null || sizes.length != 2 ? 0
            : Math.max(sizes[0], Math.min(1024, sizes[1]));
        if (size < LivePcmScope.POINTS || size > 4096 || (size & (size - 1)) != 0
            || size > sizes[1] || waveform.setCaptureSize(size) != Visualizer.SUCCESS
            || waveform.setEnabled(true) != Visualizer.SUCCESS) throw new IllegalStateException("No local waveform");
        waveformBuffer = new byte[size];
        lastWaveSignal = SystemClock.elapsedRealtime();
        receivedWaveSignal = false;
        emitWaveform(LiveWaveformCapture.WAITING, null);
        audio.post(waveformTick);
      } catch (RuntimeException unavailable) {
        failWaveform();
      }
    }

    private void sampleWaveform() {
      if (!inUse() || !audible || !localWaveformEnabled || waveformGeneration != localWaveformGeneration
          || waveform == null || waveformBuffer == null) {
        releaseWaveform();
        return;
      }
      try {
        if (waveform.getWaveForm(waveformBuffer) != Visualizer.SUCCESS) {
          failWaveform();
          return;
        }
        float[] frame = LivePcmScope.frameFromUnsignedBytes(waveformBuffer);
        long now = SystemClock.elapsedRealtime();
        if (frame != null) {
          lastWaveSignal = now;
          receivedWaveSignal = true;
          emitWaveform(LiveWaveformCapture.LIVE, frame);
        } else if (LivePcmScope.quietDeadlineReached(now, lastWaveSignal, receivedWaveSignal)) {
          failWaveform();
          return;
        } else if (LivePcmScope.silentFor(now, lastWaveSignal) >= LivePcmScope.HIDE_AFTER_MS) {
          emitWaveform(LiveWaveformCapture.WAITING, null);
        }
        audio.postDelayed(waveformTick, LivePcmScope.SAMPLE_PERIOD_MS);
      } catch (RuntimeException unavailable) {
        failWaveform();
      }
    }

    private void failWaveform() {
      releaseWaveform();
      waveformFailed = true;
      emitWaveform(LiveWaveformCapture.UNAVAILABLE, null);
    }

    private void releaseWaveform() {
      audio.removeCallbacks(waveformTick);
      if (waveform != null) {
        try { waveform.setEnabled(false); } catch (RuntimeException ignored) {}
        try { waveform.release(); } catch (RuntimeException ignored) {}
        waveform = null;
      }
      if (waveformBuffer != null) {
        Arrays.fill(waveformBuffer, (byte) 0);
        waveformBuffer = null;
      }
    }

    private void emitWaveform(int state, float[] frame) {
      synchronized (this) {
        if (state == waveState && frame == null) return;
        waveState = state;
        pendingWaveGeneration = waveformGeneration;
        waveformPending = frame;
        if (waveformDeliveryQueued) return;
        waveformDeliveryQueued = true;
      }
      MAIN.post(() -> {
        int status;
        long generation;
        float[] samples;
        synchronized (this) {
          waveformDeliveryQueued = false;
          status = waveState;
          generation = pendingWaveGeneration;
          samples = waveformPending;
          waveformPending = null;
        }
        if (request.current() && localWaveformEnabled && generation == localWaveformGeneration && listener != null)
          listener.onWaveform(status, samples);
      });
    }
  }

  private static final class CoverSource {
    private ParcelFileDescriptor pending;
    final long offset, length;

    private CoverSource(ParcelFileDescriptor pending, long offset, long length) {
      this.pending = pending;
      this.offset = offset;
      this.length = length;
    }

    static CoverSource open(AssetFileDescriptor source, long length) {
      long offset = source.getStartOffset();
      if (offset < 0 || offset > Long.MAX_VALUE - EmbeddedMp3Cover.MAX_SCAN_BYTES) return null;
      try {
        return new CoverSource(ParcelFileDescriptor.dup(source.getFileDescriptor()), offset,
            length < 0 ? EmbeddedMp3Cover.MAX_SCAN_BYTES
                : Math.min(length, EmbeddedMp3Cover.MAX_SCAN_BYTES));
      } catch (IOException | RuntimeException unsupported) {
        return null;
      }
    }

    synchronized void discard() {
      if (pending == null) return;
      try { pending.close(); } catch (IOException ignored) {}
      pending = null;
    }

    private synchronized ParcelFileDescriptor take() {
      ParcelFileDescriptor fd = pending;
      pending = null;
      return fd;
    }

    Bitmap read(Request request) {
      try (ParcelFileDescriptor fd = take()) {
        if (fd == null || !request.current()) return null;
        return boundedBitmap(EmbeddedMp3Cover.read(new InputStream() {
          private long position;
          private final byte[] single = new byte[1];

          @Override public int read() throws IOException {
            return read(single, 0, 1) == 1 ? single[0] & 255 : -1;
          }

          @Override public int read(byte[] dst, int index, int size) throws IOException {
            if (size == 0) return 0;
            if (position >= length || !request.current() || Thread.currentThread().isInterrupted()) return -1;
            try {
              int read = Os.pread(fd.getFileDescriptor(), dst, index,
                  (int) Math.min(size, length - position), offset + position);
              if (read <= 0) return -1;
              position += read;
              return read;
            } catch (ErrnoException unsupported) {
              throw new IOException("Embedded cover is unavailable");
            }
          }

          @Override public long skip(long size) {
            if (!request.current() || Thread.currentThread().isInterrupted()) return 0;
            long skipped = Math.max(0, Math.min(size, length - position));
            position += skipped;
            return skipped;
          }
        }), request);
      } catch (IOException | RuntimeException unsupported) {
        // No picture fallback from a network, writable file, or second provider request.
        return null;
      }
    }
  }

  private static Bitmap boundedBitmap(EmbeddedMp3Cover.Image image, Request request) {
    if (image == null || !request.current() || Thread.currentThread().isInterrupted()) return null;
    BitmapFactory.Options options = new BitmapFactory.Options();
    options.inJustDecodeBounds = true;
    BitmapFactory.decodeByteArray(image.data, image.offset, image.length, options);
    int edge = Math.max(options.outWidth, options.outHeight);
    if (options.outWidth <= 0 || options.outHeight <= 0 || edge > 16_384
        || (long) options.outWidth * options.outHeight > 64_000_000L || !request.current()
        || Thread.currentThread().isInterrupted()) return null;
    options.inJustDecodeBounds = false;
    options.inSampleSize = 1;
    while (edge / options.inSampleSize > COVER_SIDE * 2) options.inSampleSize *= 2;
    Bitmap decoded = BitmapFactory.decodeByteArray(image.data, image.offset, image.length, options);
    if (decoded == null) return null;
    if (!request.current() || Thread.currentThread().isInterrupted()) {
      decoded.recycle();
      return null;
    }
    int largest = Math.max(decoded.getWidth(), decoded.getHeight());
    if (largest <= COVER_SIDE) return decoded;
    try {
      return Bitmap.createScaledBitmap(decoded,
          Math.max(1, (int) Math.round(decoded.getWidth() * (double) COVER_SIDE / largest)),
          Math.max(1, (int) Math.round(decoded.getHeight() * (double) COVER_SIDE / largest)), true);
    } finally {
      decoded.recycle();
    }
  }

  private static boolean isMp3(AssetFileDescriptor fd) throws IOException {
    long length = fd.getLength();
    MediaExtractor metadata = new MediaExtractor();
    try {
      if (length >= 0) metadata.setDataSource(fd.getFileDescriptor(), fd.getStartOffset(), length);
      else if (fd.getStartOffset() == 0) metadata.setDataSource(fd.getFileDescriptor());
      else return false;
      // MPEG audio-only, not arbitrary disguised video/local playlists.
      if (metadata.getTrackCount() != 1) return false;
      return MediaFormat.MIMETYPE_AUDIO_MPEG.equals(metadata.getTrackFormat(0).getString(MediaFormat.KEY_MIME));
    } finally {
      metadata.release();
    }
  }

  private String displayName(Request request) {
    try (android.database.Cursor row = getContentResolver().query(request.uri,
        new String[] {OpenableColumns.DISPLAY_NAME}, null, null, null, request.opening)) {
      if (row != null && row.moveToFirst()) return safeTitle(row.getString(0), DEFAULT_TITLE);
    } catch (RuntimeException unavailable) {}
    return DEFAULT_TITLE;
  }

  private static String titleOrDefault(String title) {
    return title.isEmpty() ? DEFAULT_TITLE : title;
  }

  private static String safeTitle(String name, String fallback) {
    if (name == null || name.length() > 1024) return fallback;
    int last = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
    String label = name.substring(last + 1).trim();
    if (label.toLowerCase(Locale.ROOT).endsWith(".mp3"))
      label = label.substring(0, label.length() - 4).trim();
    StringBuilder clean = new StringBuilder();
    for (int i = 0; i < label.length() && clean.length() < 90; ) {
      int cp = label.codePointAt(i);
      i += Character.charCount(cp);
      if (!Character.isISOControl(cp) && Character.getType(cp) != Character.FORMAT
          && !(cp >= 0xd800 && cp <= 0xdfff)
          && clean.length() + Character.charCount(cp) <= 90) clean.appendCodePoint(cp);
    }
    String result = clean.toString().trim();
    return result.isEmpty() ? fallback : result;
  }
}
