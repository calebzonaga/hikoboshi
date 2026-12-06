package dev.hikoboshi.wavefixture;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicReference;

public final class WaveRunner extends Instrumentation {
  private Activity launcher;

  @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }

  @Override public void onStart() {
    super.onStart();
    Bundle result = new Bundle();
    int code = Activity.RESULT_CANCELED;
    try {
      Context c = getTargetContext();
      c.getSharedPreferences("kotoba", 0).edit().putBoolean("now_playing_beta", true)
          .putBoolean("motion", true).commit();
      c.getSharedPreferences("first_open_setup", 0).edit().putInt("state", 2).commit();
      c.getSharedPreferences("local_release_notes",0).edit().putLong("shown_version",44).commit();
      launcher = startActivitySync(new Intent(Intent.ACTION_MAIN)
          .setClassName(c.getPackageName(), "dev.kotoba.launcher.MainActivity")
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      main(() -> {
        // The source is synthetic: no audio, permission grant or capture session.
        String key = (String) lookup(launcher, "MEDIA_LIVE_WAVE").get(null);
        c.getSharedPreferences("kotoba", 0).edit().putBoolean(key, true).commit();
        require(get(launcher,"seek") != null, "Home media dock is not attached");
        deliver(-.73f);
        expect("dock baseline", get(launcher,"seek"), -.73f);
        invoke(launcher,"showBetaPlayer",new Class<?>[]{boolean.class},true);
      });
      await("sheet fully settled", 4000, () -> {
        View v = (View)get(launcher,"betaLayer");
        return v != null && v.getAlpha()==1f && v.getTranslationY()==0f
            && get(launcher,"betaTransition")==null;
      });
      main(() -> {
        // Run all distinct input frames and native buffer reads in one UI turn so
        // system playback-listener callbacks cannot contaminate operation counts.
        Object dock = get(launcher,"seek");
        Object player = get(get(launcher,"betaPlayerView"),"progress");
        // Media discovery may have refreshed the baseline during the entrance
        // animation. Prime the hidden native buffer with a known sentinel;
        // each subsequent test update must come only through production dispatch.
        invoke(dock,"setLiveWaveform",new Class<?>[]{boolean.class,float[].class},true,new float[]{-.81f});
        float retained = first(dock);
        require(Float.isFinite(retained), "dock baseline disappeared before covered measurement");
        float newest = 0f;
        int dockChanges=0, playerChanges=0;
        for(int i=0;i<30;i++){
          newest=(i+1)/37f;
          deliver(newest);
          if (first(dock) != retained) dockChanges++;
          if (first(player) == newest) playerChanges++;
        }
        require(dockChanges==0, "covered dock changed on "+dockChanges+"/30 dispatches");
        require(playerChanges==30, "visible waveform received "+playerChanges+"/30 dispatches");
        invoke(launcher,"closeBetaPlayer",new Class<?>[]{boolean.class},true);
        expect("dock latest sample as exit starts",dock,newest);
        deliver(-.33f);
        expect("dock updates while closing",dock,-.33f);
      });
      await("sheet removed",4000,() -> get(launcher,"betaLayer")==null);
      main(() -> {
        Object dock = get(launcher,"seek");
        deliver(.72f);
        expect("dock updates after dismissal",dock,.72f);
        deliver(Float.NaN);
        int left = (Integer)invoke(get(dock,"liveSamples"),"size",new Class<?>[0]);
        require(left == 0, "no samples should clear the dock");
      });
      result.putString("stream","\nCOVERED_WAVE_PASS dock_buffer_updates=0/30 player_updates=30/30 exit=latest visible=rearmed null=cleared\n");
      code = Activity.RESULT_OK;
    } catch(Throwable t) {
      result.putString("stream","\nCOVERED_WAVE_FAIL "+android.util.Log.getStackTraceString(t));
    } finally { if(launcher!=null) try {main(launcher::finish);}catch(Throwable ignored){} finish(code,result); }
  }

  private void deliver(float sample) throws Exception {
    set(launcher,"playbackState",new PlaybackState.Builder()
        .setState(PlaybackState.STATE_PLAYING,17000,1f,SystemClock.elapsedRealtime()).build());
    set(launcher,"liveWaveSamples",Float.isNaN(sample)?null:new float[]{sample, -sample, sample});
    invoke(launcher,"renderWaveformSamples",new Class<?>[0]);
  }
  private static float first(Object bar) throws Exception {
    Object samples=get(bar,"liveSamples");
    int size=(Integer)invoke(samples,"size",new Class<?>[0]);
    return size < 1 ? Float.NaN : (Float)invoke(samples,"spread",new Class<?>[]{int.class,int.class},0,size);
  }
  private static void expect(String label,Object bar,float expected) throws Exception {
    require(first(bar)==expected,label+" got "+first(bar)+" expected "+expected);
  }
  private void await(String label,long timeout,Condition condition) throws Exception {
    long until=SystemClock.uptimeMillis()+timeout;
    do {
      boolean[] okay={false};
      main(() -> okay[0] = condition.test());
      if(okay[0])return;
      SystemClock.sleep(24);
    } while(SystemClock.uptimeMillis()<until);
    throw new AssertionError("timed out: "+label);
  }
  private void main(Task task) throws Exception {
    AtomicReference<Throwable> error=new AtomicReference<>();
    runOnMainSync(() -> {try{task.run();}catch(Throwable t){error.set(t);}});
    if(error.get()!=null)throw new AssertionError(error.get());
  }
  private static Object invoke(Object owner,String name,Class<?>[] args,Object... values) throws Exception {
    Method m=owner.getClass().getDeclaredMethod(name,args);m.setAccessible(true);return m.invoke(owner,values);
  }
  private static Field lookup(Object owner,String name) throws Exception {
    Field f=owner.getClass().getDeclaredField(name);f.setAccessible(true);return f;
  }
  private static Object get(Object owner,String name) throws Exception{return lookup(owner,name).get(owner);}
  private static void set(Object owner,String name,Object value) throws Exception{lookup(owner,name).set(owner,value);}
  private static void require(boolean okay,String message){if(!okay)throw new AssertionError(message);}
  interface Task {void run() throws Exception;}
  interface Condition {boolean test() throws Exception;}
}
