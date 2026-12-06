package dev.hikoboshi.wavefixture;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.view.View;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public final class RealWaveRunner extends Instrumentation {
  private Activity launcher;
  private Class<?> service;
  private float[] pending;
  private int frames, changes;

  @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }

  @Override public void onStart() {
    super.onStart();
    Bundle result = new Bundle();
    int code=Activity.RESULT_CANCELED;
    try {
      Context c=getTargetContext();
      c.getSharedPreferences("kotoba",0).edit().putBoolean("now_playing_beta",true)
          .putBoolean("motion",true).putBoolean("mediaLiveWave",true).commit();
      c.getSharedPreferences("first_open_setup",0).edit().putInt("state",2).commit();
      c.getSharedPreferences("local_release_notes", 0).edit().putLong("shown_version",
          c.getPackageManager().getPackageInfo(c.getPackageName(), 0).getLongVersionCode()).commit();
      launcher=startActivitySync(new Intent(Intent.ACTION_MAIN)
          .setClassName(c.getPackageName(),"dev.kotoba.launcher.MainActivity")
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      service=c.getClassLoader().loadClass("dev.kotoba.launcher.BetaMp3PlaybackService");
      Uri tone = Uri.parse("content://dev.hikoboshi.wavefixture.tone/fixture.mp3");
      require(c.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
          == android.content.pm.PackageManager.PERMISSION_GRANTED,
          "grant RECORD_AUDIO to the disposable candidate before starting");
      try (android.content.res.AssetFileDescriptor fd =
               c.getContentResolver().openAssetFileDescriptor(tone, "r")) {
        require(fd != null && fd.getLength() > 0, "test fixture is not a playable provider asset");
      }
      android.util.Log.i("HikoWaveFixture","Provider preflight passed");
      main(() -> service("play",new Class<?>[]{Context.class,Uri.class,String.class},
          launcher, tone,"PCM fixture"));
      await("MediaSession reports local playback",12000,() -> {
        Object state=get(launcher,"playbackState");
        return Boolean.TRUE.equals(invoke(launcher,"isBetaLocal",new Class<?>[0]))
            && state instanceof PlaybackState
            && ((PlaybackState)state).getState()==PlaybackState.STATE_PLAYING;
      });
      long baseline = position();
      SystemClock.sleep(350);
      require(position()>baseline, "native MediaPlayer position did not advance");
      android.util.Log.i("HikoWaveFixture","Native playback and position passed, checking Visualizer");
      try {
        await("visible real native PCM",8000,() -> {
          Object dock=get(launcher,"seek");
          return dock!=null && get(launcher,"localWaveSamples") instanceof float[] && points(dock).length>0;
        });
      } catch (AssertionError noSamples) {
        main(() -> android.util.Log.e("HikoWaveFixture","PCM unavailable: wave state="
            + get(launcher,"localWaveState")+", active="+get(launcher,"active")
            +", screenInteractive="+get(launcher,"screenInteractive")));
        throw noSamples;
      }
      main(() -> invoke(launcher,"showBetaPlayer",new Class<?>[]{boolean.class},true));
      await("settled sheet",4000,() -> {
        View v=(View)get(launcher,"betaLayer");
        return v!=null&&v.getTranslationY()==0f&&v.getAlpha()==1f&&get(launcher,"betaTransition")==null;
      });
      float[][] held={null};
      main(() -> held[0]=points(get(launcher,"seek")));
      require(held[0].length>0,"covered dock has no starting native frame");
      long ms1=position();
      for(int i=0;i<24;i++){
        main(() -> {
          float[] front=points(get(get(launcher,"betaPlayerView"),"progress"));
          require(front.length>0,"front PCM disappeared while native track was playing");
          require(Arrays.equals(held[0],points(get(launcher,"seek"))),"covered dock consumed actual PCM");
          if(pending==null || !Arrays.equals(pending,front)) changes++;
          pending=front;
          frames++;
        });
        SystemClock.sleep(93);
      }
      long ms2=position();
      require(changes>=8,"native front PCM did not vary: "+changes);
      require(ms2-ms1>=1400,"native MP3 playback did not advance under the player sheet");
      main(() -> {
        float[] newest=points(get(get(launcher,"betaPlayerView"),"progress"));
        invoke(launcher,"closeBetaPlayer",new Class<?>[]{boolean.class},true);
        require(Arrays.equals(newest,points(get(launcher,"seek"))),"dock missed latest actual PCM on dismiss");
      });
      await("dismiss, dock accepts next actual PCM",4000,() -> {
        float[] dock=points(get(launcher,"seek"));
        return get(launcher,"betaLayer")==null&&dock.length>0&&!Arrays.equals(held[0],dock);
      });
      result.putString("stream","\nREAL_WAVE_PASS coveredBufferUnchanged="+frames+" distinctFrontBuffers="+changes
          +" nativePositionMs="+ms1+","+ms2+" exit=latest\n");
      code=Activity.RESULT_OK;
    }catch(Throwable t){
      result.putString("stream","\nREAL_WAVE_FAIL "+android.util.Log.getStackTraceString(t));
    }finally{
      if(launcher!=null)try{main(() -> {
        if(service!=null)service("stop",new Class<?>[]{Context.class},launcher);
        launcher.finish();
      });}catch(Throwable ignored){}
      finish(code,result);
    }
  }

  private long position() throws Exception {
    Field running=service.getDeclaredField("running"); running.setAccessible(true);
    Object instance=running.get(null);
    require(instance!=null,"native service vanished");
    Handler worker=(Handler)get(instance,"audio");
    CountDownLatch done=new CountDownLatch(1);
    AtomicReference<Object> result=new AtomicReference<>();
    worker.post(() -> {
      try{result.set(invoke(get(instance,"playing"),"position",new Class<?>[0]));}
      catch(Throwable t){result.set(t);}finally{done.countDown();}
    });
    require(done.await(2,TimeUnit.SECONDS),"native media position timed out");
    if(result.get() instanceof Throwable)throw new AssertionError((Throwable)result.get());
    return (Long)result.get();
  }
  private Object service(String method,Class<?>[] signature,Object... values) throws Exception {
    Method m=service.getDeclaredMethod(method,signature);m.setAccessible(true);return m.invoke(null,values);
  }
  private static float[] points(Object bar) throws Exception {
    Object sample=get(bar,"liveSamples");
    int size=(Integer)invoke(sample,"size",new Class<?>[0]);
    float[] out=new float[size];
    for(int i=0;i<size;i++)out[i]=(Float)invoke(sample,"spread",new Class<?>[]{int.class,int.class},i,size);
    return out;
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
