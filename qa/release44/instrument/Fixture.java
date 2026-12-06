package qa.hikoboshi.iteration44;
import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.SeekBar;
import android.widget.TextView;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicReference;

public final class Fixture extends Instrumentation {
  Activity app;
  final String U="伊須々", V="薄々木";
  final long duration=60000;
  final String pkg="dev.kotoba.launcher.next";
  private final StringBuilder evidence=new StringBuilder();
  @Override public void onCreate(Bundle b){super.onCreate(b); start();}
  @Override public void onStart(){
    Bundle result=new Bundle();
    try {
      Context ctx=getTargetContext();
      require(pkg.equals(ctx.getPackageName()),"wrong app target");
      require(ctx.getPackageManager().getPackageInfo(pkg,0).getLongVersionCode()==46,"wrong app version code");
      ctx.getSharedPreferences("first_open_setup",0).edit().putInt("state",2).commit();
      ctx.getSharedPreferences("local_release_notes",0).edit().putLong("shown_version",46).commit();
      ctx.getSharedPreferences("kotoba",0).edit().putBoolean("motion",false)
        .putBoolean("sounds",false).putBoolean("now_playing_beta",false).commit();
      app=startActivitySync(new Intent(Intent.ACTION_MAIN)
         .setClassName(pkg,"dev.kotoba.launcher.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      SystemClock.sleep(600);
      checkMedia();
      checkWords();
      result.putString("stream","\n"+evidence+"PASS_EXACT_ANDROID_HIKOBOSHI_044\n");
      finish(Activity.RESULT_OK,result);
    } catch(Throwable t){
      result.putString("stream","\n"+evidence+"FAIL_NATIVE_044 "+android.util.Log.getStackTraceString(t));
      finish(Activity.RESULT_CANCELED,result);
    }
  }

  private void checkMedia() throws Exception {
    MediaSession session=new MediaSession(app,"Disposably generated progress only");
    try {
      session.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE,"Media fixture")
          .putLong(MediaMetadata.METADATA_KEY_DURATION,duration).build());
      session.setPlaybackState(play(duration,1f));
      main(() -> {
        Handler h=(Handler)get("handler");
        h.removeCallbacks((Runnable)get("refreshMediaSession"));
        invoke("changeController",new Class<?>[]{MediaController.class},session.getController());
        invoke("updateProgress",new Class<?>[0]);
        state(1000,false,"pinned forward endpoint");
      });
      SystemClock.sleep(1250);
      main(() -> state(1000,false,"no callbacks for stationary display"));
      session.setPlaybackState(play(20000,1f));
      await(() -> scheduled()&&position()>=333&&position()<500,"moving seek callback rearms");
      final int first=readPosition();
      SystemClock.sleep(1250);
      await(() -> scheduled()&&position()>first,"moving progress advanced without a new callback");
      session.setPlaybackState(play(50000,0f));
      await(() -> !scheduled()&&position()==833,"zero-speed no timer");
      session.setPlaybackState(new PlaybackState.Builder().setActions(PlaybackState.ACTION_SEEK_TO)
          .setState(PlaybackState.STATE_PAUSED,48000,0f,SystemClock.elapsedRealtime()).build());
      await(() -> !scheduled()&&position()==800,"pause frozen");
      session.setPlaybackState(play(9000,1f));
      await(() -> scheduled()&&position()>=150&&position()<260,"resumed playback rearmed");
      evidence.append("PASS_NATIVE_PROGRESS_PENDING_HANDLER pinned=0 moving=scheduled paused=0 resume=scheduled\n");
    } finally {
      main(() -> { invoke("changeController",new Class<?>[]{MediaController.class},new Object[]{null}); });
      session.release();
    }
  }

  private void checkWords() throws Exception {
    main(() -> {
      Class<?> word=app.getClassLoader().loadClass("dev.kotoba.launcher.Lexicon$Word");
      Constructor<?> c=word.getDeclaredConstructor(String.class,String.class,String.class,String.class,String.class);
      c.setAccessible(true);
      Object saved=get("savedWords");
      Method add=saved.getClass().getDeclaredMethod("set",word,boolean.class); add.setAccessible(true);
      require((Boolean)add.invoke(saved,c.newInstance("qa44-voiced",U,"いすゞ","QA voiced",""),true),"seed voiced");
      require((Boolean)add.invoke(saved,c.newInstance("qa44-unvoiced",V,"すゝき","QA unvoiced",""),true),"seed unvoiced");
      require((Boolean)add.invoke(saved,c.newInstance("qa44-study","勉強","べんきょう","to study",""),true),"seed study");
      invoke("go",new Class<?>[]{String.class,String.class},"vocab","back");
    });
    await(() -> field()!=null&&has(U)&&has(V)&&has("勉強"),"three seeded Saved Words entries");
    match("イスヾ",true,false,false);
    match("イスヽ",false,false,false);
    match("スヽキ",false,true,false);
    match("スヾキ",false,false,false);
    match("ﾍﾞﾝｷｮ",false,false,true);
    match("",true,true,true);
    evidence.append("PASS_NATIVE_SAVED_WORDS_MARKS positives=3 voicing_rejections=2 cleared=3\n");
  }
  private void match(String query,boolean a,boolean b,boolean study)throws Exception {
    main(() -> field().setText(query));
    // Give the real debounced TextWatcher at least one chance before deciding stale rows are results.
    SystemClock.sleep(260);
    await(() -> has(U)==a&&has(V)==b&&has("勉強")==study,"filter query: "+query);
  }
  private boolean has(String t)throws Exception {return text((View)get("body"),t);}
  private static boolean text(View v,String t) {
    if(v.getVisibility()!=View.VISIBLE)return false;
    if(v instanceof TextView&&t.contentEquals(((TextView)v).getText()))return true;
    if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v; for(int i=0;i<g.getChildCount();i++)if(text(g.getChildAt(i),t))return true;}
    return false;
  }
  private EditText field()throws Exception{return ((View)get("body")).findViewWithTag("savedWordsSearch");}
  private static PlaybackState play(long p,float s){
    return new PlaybackState.Builder().setActions(PlaybackState.ACTION_SEEK_TO)
      .setState(PlaybackState.STATE_PLAYING,p,s,SystemClock.elapsedRealtime()).build();
  }
  private boolean scheduled()throws Exception{return ((Handler)get("handler")).hasCallbacks((Runnable)get("mediaProgress"));}
  private int position()throws Exception{return ((SeekBar)get("seek")).getProgress();}
  private int readPosition()throws Exception{int[] p={0};main(() -> p[0]=position());return p[0];}
  private void state(int p,boolean s,String label)throws Exception {require(position()==p&&scheduled()==s,label+" observed "+position()+" "+scheduled());}
  private Object get(String name)throws Exception{Field f=app.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(app);}
  private void invoke(String name,Class<?>[] p,Object...args)throws Exception{Method m=app.getClass().getDeclaredMethod(name,p);m.setAccessible(true);m.invoke(app,args);}
  private void await(Check c,String label)throws Exception{
    long end=SystemClock.uptimeMillis()+8000L;
    do{boolean[] r={false};main(() -> r[0]=c.test());if(r[0])return;SystemClock.sleep(50);}while(SystemClock.uptimeMillis()<end);
    throw new AssertionError("timed out: "+label);
  }
  private void main(Task t)throws Exception{
    AtomicReference<Throwable> e=new AtomicReference<>();
    runOnMainSync(() -> {try{t.apply();}catch(Throwable v){e.set(v);}});
    if(e.get()!=null)throw new AssertionError(e.get());
  }
  private static void require(boolean ok,String hint){if(!ok)throw new AssertionError(hint);}
  interface Task {void apply()throws Exception;}
  interface Check {boolean test()throws Exception;}
}
