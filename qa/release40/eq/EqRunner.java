package dev.hikoboshi.eqfixture;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.view.View;
import android.net.Uri;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public class EqRunner extends Instrumentation {
  private static final String SOURCE = "dev.kotoba.launcher.";
  private Activity launcher;
  private Class<?> service;
  @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }
  @Override public void onStart() {
    super.onStart();
    Bundle result = new Bundle();
    int code = Activity.RESULT_CANCELED;
    try {
      Context c = getTargetContext();
      c.getSharedPreferences("kotoba", 0).edit().putBoolean("now_playing_beta", true)
          .putBoolean("mediaVisualizer", true).putBoolean("motion", true).commit();
      c.getSharedPreferences("first_open_setup", 0).edit().putInt("state", 2).commit();
      Intent launch = new Intent(Intent.ACTION_MAIN)
          .setClassName(c.getPackageName(), SOURCE+"MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
      launcher = startActivitySync(launch);
      service = c.getClassLoader().loadClass(SOURCE+"BetaMp3PlaybackService");
      main(() -> invoke(service, null, "play", new Class<?>[]{Context.class,Uri.class,String.class},
          launcher, Uri.parse("content://dev.hikoboshi.eqfixture.tone/fixture.mp3"), "EQ fixture"));
      await("native MP3 starts and visible EQ schedules", 8000, () -> {
        Object eq = field(launcher,"mediaEqualizer");
        Object state = field(launcher,"playbackState");
        return eq != null && state instanceof android.media.session.PlaybackState
            && ((android.media.session.PlaybackState)state).getState() == 3
            && bool(eq,"animate") && bool(eq,"framePending");
      });
      long before = position();
      main(() -> invoke(launcher,"showBetaPlayer",true));
      await("sheet fully settles", 4000, () -> {
        View sheet = (View)field(launcher,"betaLayer");
        return sheet != null && sheet.getAlpha() == 1f && sheet.getTranslationY() == 0f
            && field(launcher,"betaTransition") == null;
      });
      long hiddenStart = position();
      for (int i=0;i<24;i++) {
        main(() -> {
          Object eq = field(launcher,"mediaEqualizer");
          require(!bool(eq,"animate") && !bool(eq,"framePending"), "covered EQ scheduled a frame");
        });
        SystemClock.sleep(43);
      }
      long hiddenEnd = position();
      require(hiddenEnd-hiddenStart >= 650L, "native MediaPlayer clock stopped while covered");
      main(() -> {
        invoke(launcher,"closeBetaPlayer",true);
        Object eq = field(launcher,"mediaEqualizer");
        require(bool(eq,"animate"), "dock EQ did not resume at dismissal");
      });
      await("sheet gone, visible EQ schedules again", 4000, () ->
          field(launcher,"betaLayer") == null && bool(field(launcher,"mediaEqualizer"),"framePending"));
      long after = position();
      require(after >= hiddenEnd && hiddenStart >= before, "native playback clock restarted");
      result.putString("stream", "\nEQ_GATE_PASS nativePositionMs="+before+","+hiddenStart+","+hiddenEnd+","+after
          +"; no pending covered frames in 24 samples; visible frames before and after\n");
      code = Activity.RESULT_OK;
    } catch (Throwable t) {
      android.util.Log.e("HikoEqFixture", "native instrumentation failed", t);
      result.putString("stream", "\nEQ_GATE_FAIL "+android.util.Log.getStackTraceString(t));
    } finally {
      if(launcher != null) try {
        main(() -> {
          if(service != null) invoke(service,null,"stop",new Class<?>[]{Context.class},launcher);
          launcher.finish();
        });
      } catch(Throwable ignored) {}
      finish(code,result);
    }
  }
  private long position() throws Exception {
    Object running = value(service,null,"running");
    require(running != null,"native service not running");
    Handler audio = (Handler)field(running,"audio");
    require(audio != null,"native service audio thread unavailable");
    AtomicReference<Object> result = new AtomicReference<>();
    CountDownLatch done = new CountDownLatch(1);
    audio.post(() -> {
      try {
        Object track = field(running,"playing");
        require(track != null,"native MP3 vanished");
        result.set(invoke(track.getClass(),track,"position",new Class<?>[0]));
      } catch(Throwable t){ result.set(t); } finally { done.countDown(); }
    });
    require(done.await(2,TimeUnit.SECONDS),"native position query timed out");
    if(result.get() instanceof Throwable) throw new AssertionError((Throwable)result.get());
    require(result.get() instanceof Long,"native position unavailable");
    return (Long)result.get();
  }
  private void await(String label,long timeout,Condition condition) throws Exception {
    long end=SystemClock.uptimeMillis()+timeout;
    do {
      boolean[] yes={false};
      main(() -> yes[0]=condition.test());
      if(yes[0]) return;
      SystemClock.sleep(19);
    } while(SystemClock.uptimeMillis() < end);
    throw new AssertionError("Timed out: "+label);
  }
  private void main(Task task) throws Exception {
    AtomicReference<Throwable> error = new AtomicReference<>();
    runOnMainSync(() -> {try{task.run();}catch(Throwable t){error.set(t);}});
    if(error.get()!=null) throw new AssertionError(error.get());
  }
  private static Object invoke(Object owner,String name,boolean arg) throws Exception {
    return invoke(owner.getClass(),owner,name,new Class<?>[]{boolean.class},arg);
  }
  private static Object invoke(Class<?> type,Object owner,String name,Class<?>[] args,Object... values)
      throws Exception {
    Method method=type.getDeclaredMethod(name,args); method.setAccessible(true); return method.invoke(owner,values);
  }
  private static Object field(Object owner,String name) throws Exception {return value(owner.getClass(),owner,name);}
  private static Object value(Class<?> type,Object owner,String name) throws Exception {
    Field f=type.getDeclaredField(name); f.setAccessible(true); return f.get(owner);
  }
  private static boolean bool(Object owner,String name) throws Exception {return (Boolean)field(owner,name);}
  private static void require(boolean test,String error) {if(!test) throw new AssertionError(error);}
  interface Task {void run() throws Exception;}
  interface Condition {boolean test() throws Exception;}
}
