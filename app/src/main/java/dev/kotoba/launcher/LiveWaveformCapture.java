package dev.kotoba.launcher;

import android.Manifest;
import android.app.Activity;
import android.app.Application;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioPlaybackCaptureConfiguration;
import android.media.AudioRecord;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.Process;
import android.os.SystemClock;
import android.os.UserHandle;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;

/**
 * A consent-scoped audio-only visualization. No microphone source, virtual display,
 * outgoing stream, or captured audio persisted to disk.
 */
public final class LiveWaveformCapture extends Service {
  static final int IDLE = 0, WAITING = 1, LIVE = 2, UNAVAILABLE = 3;
  interface Listener { void onFrame(int state, float[] samples); }
  private static final Handler MAIN = new Handler(Looper.getMainLooper());
  private static final String CHANNEL = "hikoboshi-live-wave";
  private static final String SESSION = "wave-session", STOP = "dev.kotoba.launcher.STOP_LIVE_WAVE";
  private static final int NOTIFICATION = 20671;
  private static final ArrayList<WeakReference<Intent>> usedConsents = new ArrayList<>();

  // All session, notification, and UI state is main-thread only.
  private static long nextId;
  private static Request current;
  private static Listener listener;
  private static int reported = IDLE;
  private Session capture;

  static void setListener(Listener value) {
    requireMain();
    listener = value;
    if (value == null) {
      if (current != null) end(current, IDLE);
      else reported = IDLE;
    } else if (current != null) {
      // A listener attached just before start has no session to report yet. Sending an
      // IDLE event here used to make the owner's terminal-frame handling remove this
      // listener synchronously, so start invariably rejected the newly approved request.
      value.onFrame(reported == LIVE ? WAITING : reported, null);
    }
  }

  static void start(Context context, int resultCode, Intent consent, int uid) {
    requireMain();
    if (!(context instanceof Activity) || resultCode != Activity.RESULT_OK || consent == null
        || listener == null || context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED || !Process.isApplicationUid(uid)
        || uid == Process.myUid() || !Process.myUserHandle().equals(UserHandle.getUserHandleForUid(uid)))
      throw new IllegalArgumentException("Playback capture is not authorized");
    Activity owner = (Activity) context;
    PowerManager power = owner.getSystemService(PowerManager.class);
    String[] packages = owner.getPackageManager().getPackagesForUid(uid);
    if (owner.isFinishing() || owner.isDestroyed() || !owner.getWindow().getDecorView().isShown()
        || power == null || !power.isInteractive() || packages == null || packages.length != 1)
      throw new IllegalStateException("Playback capture source is unavailable");
    rememberConsent(consent);

    if (current != null) end(current, IDLE);
    Request request = new Request(owner, ++nextId, resultCode, consent, uid);
    current = request;
    owner.getApplication().registerActivityLifecycleCallbacks(request);
    publish(WAITING, null);
    try {
      owner.startForegroundService(new Intent(owner, LiveWaveformCapture.class)
          .putExtra(SESSION, request.id));
    } catch (RuntimeException rejected) {
      end(request, UNAVAILABLE);
      throw new IllegalStateException("Playback capture could not start", rejected);
    }
  }

  static void setSamplingEnabled(boolean enabled) {
    requireMain();
    Request request = current;
    if (request == null || request.sampling == enabled) return;
    if (request.service != null && request.service.capture != null
        && request.service.capture.request == request)
      request.service.capture.sampling(enabled);
    else request.sampling = enabled;
    if (reported != WAITING) publish(WAITING, null);
  }

  static void stop(Context context) {
    requireMain();
    if (current != null) end(current, IDLE);
    else if (reported != IDLE) publish(IDLE, null);
  }

  private static void rememberConsent(Intent consent) {
    for (Iterator<WeakReference<Intent>> it = usedConsents.iterator(); it.hasNext(); ) {
      Intent seen = it.next().get();
      if (seen == null) it.remove();
      else if (seen == consent) throw new IllegalArgumentException("Fresh playback consent is required");
    }
    if (usedConsents.size() >= 24) usedConsents.remove(0);
    usedConsents.add(new WeakReference<>(consent));
  }

  private static void requireMain() {
    if (Looper.myLooper() != Looper.getMainLooper())
      throw new IllegalStateException("Playback capture control belongs on the main thread");
  }

  private static final class Request implements Application.ActivityLifecycleCallbacks {
    final Activity owner;
    final long id;
    final int resultCode, uid;
    Intent consent;
    LiveWaveformCapture service;
    volatile boolean sampling = true;

    Request(Activity owner, long id, int resultCode, Intent consent, int uid) {
      this.owner = owner;
      this.id = id;
      this.resultCode = resultCode;
      this.consent = consent;
      this.uid = uid;
    }
    @Override public void onActivityCreated(Activity a, Bundle b) {}
    @Override public void onActivityStarted(Activity a) {}
    @Override public void onActivityResumed(Activity a) {}
    @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
    @Override public void onActivityPaused(Activity a) { if (a == owner) end(this, IDLE); }
    @Override public void onActivityStopped(Activity a) { if (a == owner) end(this, IDLE); }
    @Override public void onActivityDestroyed(Activity a) { if (a == owner) end(this, IDLE); }
  }

  private static void publish(int state, float[] samples) {
    reported = state;
    if (listener != null) listener.onFrame(state, samples);
  }

  private static void end(Request request, int state) {
    if (current != request) return;
    current = null;
    request.consent = null;
    request.owner.getApplication().unregisterActivityLifecycleCallbacks(request);
    if (request.service != null) request.service.retire(request);
    request.service = null;
    publish(state, null);
  }

  private final BroadcastReceiver screenOff = new BroadcastReceiver() {
    @Override public void onReceive(Context c, Intent i) {
      if (current != null) end(current, IDLE);
    }
  };
  private boolean screenReceiver;

  @Override public void onCreate() {
    super.onCreate();
    IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
    if (Build.VERSION.SDK_INT >= 33) registerReceiver(screenOff, filter, Context.RECEIVER_NOT_EXPORTED);
    else registerReceiver(screenOff, filter);
    screenReceiver = true;
  }

  @Override public int onStartCommand(Intent intent, int flags, int startId) {
    long id = intent == null ? 0 : intent.getLongExtra(SESSION, 0);
    Request request = current;
    if (intent != null && STOP.equals(intent.getAction())) {
      if (request != null && id == request.id) end(request, IDLE);
      else if (request == null) stopSelfResult(startId);
      return START_NOT_STICKY;
    }
    if (request == null || id != request.id || request.consent == null) {
      // An immediately cancelled FGS start can still be delivered by Android. Meet its
      // foreground-start handshake if possible, but never consume the discarded token.
      if (capture == null && (request == null || request.service == null)) {
        try { foreground(id); } catch (RuntimeException unavailable) {}
        if (request == null) {
          stopForeground(STOP_FOREGROUND_REMOVE);
          stopSelfResult(startId);
        }
      }
      return START_NOT_STICKY;
    }
    request.service = this;
    Intent permission = request.consent;
    request.consent = null; // One use even if the framework rejects this consent below.
    try {
      foreground(id);
      PowerManager power = getSystemService(PowerManager.class);
      if (power == null || !power.isInteractive() || request.owner.isFinishing()
          || request.owner.isDestroyed() || !request.owner.getWindow().getDecorView().isShown()
          || checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
        end(request, IDLE);
        return START_NOT_STICKY;
      }
      MediaProjectionManager manager = getSystemService(MediaProjectionManager.class);
      MediaProjection projection = manager == null ? null
          : manager.getMediaProjection(request.resultCode, permission);
      if (projection == null) throw new IllegalStateException("Playback projection unavailable");
      capture = new Session(request, projection);
      capture.start();
    } catch (RuntimeException rejected) {
      end(request, UNAVAILABLE);
    }
    return START_NOT_STICKY;
  }

  private void foreground(long id) {
    NotificationManager manager = getSystemService(NotificationManager.class);
    if (manager == null) throw new IllegalStateException("Playback notification unavailable");
    manager.createNotificationChannel(new NotificationChannel(CHANNEL,
        "Live playback waveform", NotificationManager.IMPORTANCE_LOW));
    Intent cancel = new Intent(this, LiveWaveformCapture.class).setAction(STOP).putExtra(SESSION, id);
    PendingIntent action = PendingIntent.getService(this, (int) id, cancel,
        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    Notification status = new Notification.Builder(this, CHANNEL)
        .setSmallIcon(android.R.drawable.ic_media_play)
        .setContentTitle("Live playback waveform")
        .setContentText("Showing audio from the selected app while Hikoboshi is open.")
        .setCategory(Notification.CATEGORY_SERVICE).setOngoing(true).setShowWhen(false)
        .addAction(new Notification.Action.Builder(null, "Stop", action).build()).build();
    startForeground(NOTIFICATION, status, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
  }

  private void retire(Request request) {
    Session live = capture;
    if (live != null && live.request == request) {
      capture = null;
      live.close();
    }
    stopForeground(STOP_FOREGROUND_REMOVE);
    stopSelf();
  }

  @Override public void onTaskRemoved(Intent rootIntent) {
    if (current != null) end(current, IDLE);
    super.onTaskRemoved(rootIntent);
  }

  @Override public void onDestroy() {
    if (screenReceiver) {
      screenReceiver = false;
      unregisterReceiver(screenOff);
    }
    Request request = current;
    if (request != null && request.service == this) {
      // The framework can destroy the service before a callback arrives.
      request.service = null;
      end(request, UNAVAILABLE);
    }
    if (capture != null) {
      capture.close();
      capture = null;
    }
    super.onDestroy();
  }

  @Override public IBinder onBind(Intent intent) { return null; }

  private static final class Session {
    final Request request;
    final MediaProjection projection;
    final MediaProjection.Callback revoked = new MediaProjection.Callback() {
      @Override public void onStop() { end(request, UNAVAILABLE); }
    };
    final Thread worker;
    volatile boolean stopped;
    private volatile int generation;
    private boolean deliveryScheduled;
    private int pendingState, pendingGeneration;
    private float[] pendingFrame;

    Session(Request request, MediaProjection projection) {
      this.request = request;
      this.projection = projection;
      worker = new Thread(this::run, "Hikoboshi-playback-scope");
    }

    void start() {
      projection.registerCallback(revoked, MAIN);
      worker.start();
    }

    synchronized void sampling(boolean enabled) {
      request.sampling = enabled;
      generation++;
      pendingFrame = null;
      notifyAll();
    }

    void close() {
      stopped = true;
      worker.interrupt();
      synchronized (this) { pendingFrame = null; }
      try { projection.unregisterCallback(revoked); } catch (RuntimeException ignored) {}
      try { projection.stop(); } catch (RuntimeException ignored) {}
    }

    private void run() {
      try {
        Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
        while (!stopped) {
          int cycle;
          synchronized (this) {
            while (!stopped && !request.sampling) wait();
            if (stopped) return;
            cycle = generation;
          }
          record(cycle);
          synchronized (this) {
            if (stopped) return;
            if (cycle != generation) continue;
            MAIN.post(() -> {
              if (!stopped && request.sampling && cycle == generation) end(request, UNAVAILABLE);
            });
            // A pause/resume racing the quiet/failure deadline takes precedence.
            while (!stopped && cycle == generation) wait();
          }
        }
      } catch (InterruptedException cancelled) {
        Thread.currentThread().interrupt();
      } catch (RuntimeException unavailable) {
        if (!stopped) MAIN.post(() -> end(request, UNAVAILABLE));
      }
    }

    private boolean sampling(int cycle) {
      return !stopped && request.sampling && cycle == generation;
    }

    private void record(int cycle) throws InterruptedException {
      AudioRecord recorder = null;
      short[] pcm = null;
      try {
        AudioPlaybackCaptureConfiguration config = new AudioPlaybackCaptureConfiguration.Builder(projection)
            .addMatchingUid(request.uid)
            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
            .addMatchingUsage(AudioAttributes.USAGE_GAME)
            .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
            .build();
        // The playback mix is normally 48 kHz stereo. Start there instead of
        // accepting a mono input-shaped client that may be silent on some devices.
        int[] rates = {48_000, 44_100, 16_000};
        int[] masks = {AudioFormat.CHANNEL_IN_STEREO, AudioFormat.CHANNEL_IN_MONO};
        int rate = 0, channels = 0;
        for (int mask : masks) {
          for (int chosenRate : rates) {
            if (!sampling(cycle)) return;
            int minimum = AudioRecord.getMinBufferSize(chosenRate, mask, AudioFormat.ENCODING_PCM_16BIT);
            if (minimum <= 0 || minimum > 256_000) continue;
            try {
              AudioFormat format = new AudioFormat.Builder().setSampleRate(chosenRate)
                  .setChannelMask(mask).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build();
              int chosenChannels = format.getChannelCount();
              recorder = new AudioRecord.Builder().setAudioFormat(format)
                  .setBufferSizeInBytes(Math.max(minimum, chosenRate * chosenChannels * 2 / 5))
                  .setAudioPlaybackCaptureConfig(config).build();
              if (recorder.getState() == AudioRecord.STATE_INITIALIZED && sampling(cycle)) {
                recorder.startRecording();
                if (recorder.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) {
                  rate = chosenRate;
                  channels = chosenChannels;
                  break;
                }
              }
            } catch (RuntimeException unsupported) {
              // The specific capture format may not be supported on this device.
            }
            release(recorder);
            recorder = null;
          }
          if (channels != 0) break;
        }
        if (recorder == null || !sampling(cycle)) return;

        pcm = new short[rate * channels * 8 / 100];
        boolean waiting = true, receivedSignal = false;
        long lastSignal = SystemClock.elapsedRealtime();
        while (sampling(cycle) && !Thread.currentThread().isInterrupted()) {
          long began = SystemClock.elapsedRealtime();
          int count = recorder.read(pcm, 0, pcm.length, AudioRecord.READ_NON_BLOCKING);
          if (count < 0 || !sampling(cycle)) break;
          float[] normalized = LivePcmScope.frame(pcm, count, channels);
          long now = SystemClock.elapsedRealtime();
          if (normalized != null) {
            lastSignal = now;
            receivedSignal = true;
            waiting = false;
            deliver(cycle, LIVE, normalized);
          } else {
            int quiet = LivePcmScope.silentFor(now, lastSignal);
            if (LivePcmScope.quietDeadlineReached(now, lastSignal, receivedSignal)) break;
            if (quiet >= LivePcmScope.HIDE_AFTER_MS && !waiting) {
              waiting = true;
              deliver(cycle, WAITING, null);
            }
          }
          synchronized (this) {
            if (sampling(cycle)) wait(Math.max(1L, LivePcmScope.SAMPLE_PERIOD_MS
                - (SystemClock.elapsedRealtime() - began)));
          }
        }
      } catch (RuntimeException unavailable) {
        // Do not log projection details or audio. The UI receives only an unavailable status.
      } finally {
        release(recorder);
        if (pcm != null) Arrays.fill(pcm, (short) 0);
      }
    }

    private static void release(AudioRecord recorder) {
      if (recorder == null) return;
      try {
        if (recorder.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) recorder.stop();
      } catch (RuntimeException ignored) {}
      try { recorder.release(); } catch (RuntimeException ignored) {}
    }

    private void deliver(int cycle, int state, float[] frame) {
      synchronized (this) {
        if (!sampling(cycle)) return;
        pendingGeneration = cycle;
        pendingState = state;
        pendingFrame = frame;
        if (deliveryScheduled) return;
        deliveryScheduled = true;
      }
      MAIN.post(() -> {
        int stateSnapshot, generationSnapshot;
        float[] frameSnapshot;
        synchronized (this) {
          deliveryScheduled = false;
          stateSnapshot = pendingState;
          generationSnapshot = pendingGeneration;
          frameSnapshot = pendingFrame;
          pendingFrame = null;
        }
        if (current == request && sampling(generationSnapshot))
          publish(stateSnapshot, frameSnapshot);
      });
    }
  }
}
