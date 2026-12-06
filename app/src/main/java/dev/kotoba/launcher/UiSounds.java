package dev.kotoba.launcher;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.SoundPool;
import android.util.Log;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;

/** Short, local UI cues on the same Android volume stream as the preview control. */
final class UiSounds implements UiSoundLane.Engine {
  private static final String TAG = "KotobaSound";
  private static final AudioAttributes ATTRIBUTES = new AudioAttributes.Builder()
      .setUsage(AudioAttributes.USAGE_MEDIA)
      .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
      .build();
  private final Context context;
  private final SoundPool pool;
  private final Executor completions;
  private final Map<String, Integer> resources = new HashMap<>();
  private final Map<String, Integer> handles = new HashMap<>();
  // A pool built on the worker can deliver load events on Android’s main looper.
  private final Set<Integer> loaded = ConcurrentHashMap.newKeySet();
  private MediaPlayer fallback;

  UiSounds(Context context, Executor completions) {
    this.context = context.getApplicationContext();
    this.completions = completions;
    SoundPool candidate = null;
    try {
      candidate = new SoundPool.Builder().setMaxStreams(1).setAudioAttributes(ATTRIBUTES).build();
      candidate.setOnLoadCompleteListener((p, id, status) -> {
        if (status == 0) loaded.add(id);
        else Log.w(TAG, "Could not preload cue " + id + ": " + status);
      });
    } catch (RuntimeException failure) {
      if (candidate != null) candidate.release();
      candidate = null;
      Log.w(TAG, "SoundPool unavailable; use the media fallback", failure);
    }
    pool = candidate;
    add("navigate", R.raw.navigate);
    add("select", R.raw.select);
    add("back", R.raw.back);
    add("complete", R.raw.complete);
    add("open", R.raw.open);
    add("unavailable", R.raw.unavailable);
  }

  private void add(String name, int resource) {
    resources.put(name, resource);
    if (pool != null) try {
      handles.put(name, pool.load(context, resource, 1));
    } catch (RuntimeException failure) {
      Log.w(TAG, "Could not preload " + name, failure);
    }
  }

  @Override public boolean play(String name, float volume) {
    Integer resource = resources.get(name);
    if (resource == null || volume <= 0f) return false;
    clearFallback();
    Integer handle = handles.get(name);
    if (pool != null && handle != null && loaded.contains(handle)) try {
      if (pool.play(handle, volume, volume, 1, 0, 1f) != 0) return true;
    } catch (RuntimeException failure) {
      Log.w(TAG, "SoundPool failed for " + name, failure);
    }
    try {
      fallback = MediaPlayer.create(context, resource, ATTRIBUTES, 0);
      if (fallback == null) return false;
      fallback.setVolume(volume, volume);
      fallback.setOnCompletionListener(player -> completions.execute(() -> {
        if (player == fallback) clearFallback();
      }));
      fallback.start();
      return true;
    } catch (RuntimeException failure) {
      Log.w(TAG, "Could not play cue " + name, failure);
      clearFallback();
      return false;
    }
  }

  private void clearFallback() {
    if (fallback == null) return;
    MediaPlayer player = fallback;
    fallback = null;
    player.release();
  }

  @Override public void close() {
    clearFallback();
    if (pool != null) {
      pool.setOnLoadCompleteListener(null);
      pool.release();
    }
  }
}
