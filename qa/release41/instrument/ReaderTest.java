package qa.hikoboshi.reader41;
import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.Layout;
import android.view.MotionEvent;
import android.view.InputDevice;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Locale;
import java.util.List;
import java.util.function.Predicate;
public final class ReaderTest extends Instrumentation {
  private static final String PKG="dev.kotoba.launcher.next";
  private static final String SOURCE="切手を買った。\n食べなかった。\n本を読まなかった。\n友達が来なかった。";
  private UiAutomation ui;
  private Activity app;
  private TextView passage;
  private final StringBuilder trace=new StringBuilder();
  @Override public void onCreate(Bundle b){super.onCreate(b);start();}
  @Override public void onStart(){
    Bundle result=new Bundle();
    try {
      Context c=getTargetContext();
      check(PKG.equals(c.getPackageName()),"target");
      c.getSharedPreferences("first_open_setup",0).edit().putInt("state",2).commit();
      c.getSharedPreferences("local_release_notes",0).edit().putLong("shown_version",43).commit();
      c.getSharedPreferences("kotoba",0).edit().putBoolean("sounds",false)
        .putBoolean("motion",false).putString("language","ja").commit();
      ui=getUiAutomation();
      Intent input=new Intent(Intent.ACTION_SEND).setType("text/plain")
          .putExtra(Intent.EXTRA_TEXT,SOURCE)
          .setClassName(PKG,"dev.kotoba.launcher.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
      app=startActivitySync(input);
      waitFor(n -> s(n.getText()).equals(SOURCE),"unchanged shared passage");
      runOnMainSync(() -> passage=findPassage(app.getWindow().getDecorView()));
      check(passage!=null,"ReaderPassage native View missing");
      verify("買った",0,"買う","かう","to buy","切手を買った。");
      verify("食べなかった",0,"食べる","たべる","to eat","食べなかった。");
      verify("読まなかった",0,"読む","よむ","to read","本を読まなかった。");
      verify("来なかった",0,"来る","くる","to come","友達が来なかった。");
      verify("食べなかった",3,"食べる","たべる","to eat","食べなかった。");
      result.putString("stream","\n"+trace+"PASS_EXACT_SOURCE_READER_PAST_NEGATIVE\n");
      finish(Activity.RESULT_OK,result);
    }catch(Throwable t){
      String dump="";
      try {
        StringBuilder b=new StringBuilder();
        for(AccessibilityNodeInfo n:nodes())if(b.length()<7000)
          b.append(s(n.getClassName())).append(" | ").append(s(n.getText())).append(" | ")
           .append(s(n.getContentDescription())).append(" | click=").append(n.isClickable()).append('\n');
        dump=b.toString();
      }catch(Throwable ignored){}
      result.putString("stream","\n"+trace+"FAIL "+android.util.Log.getStackTraceString(t)+"\n"+dump);
      finish(Activity.RESULT_CANCELED,result);
    }
  }
  private void verify(String surface,int charInWord,String writing,String kana,String gloss,String sentence){
    int ix=SOURCE.indexOf(surface)+charInWord;
    check(ix>=0,"surface index");
    float[] point=new float[2];
    runOnMainSync(() -> {
      check(SOURCE.contentEquals(passage.getText()),"source rewritten");
      Layout l=passage.getLayout();check(l!=null,"missing text layout");
      int line=l.getLineForOffset(ix);
      float left=l.getPrimaryHorizontal(ix),right=l.getPrimaryHorizontal(ix+1);
      check(right>left,"missing glyph bounds "+surface+" "+ix);
      point[0]=passage.getTotalPaddingLeft()+0.41f*right+0.59f*left-passage.getScrollX();
      point[1]=passage.getTotalPaddingTop()+(l.getLineTop(line)+l.getLineBottom(line))/2f-passage.getScrollY();
    });
    trace.append("tap ").append(surface).append(" offset ").append(charInWord)
        .append(" at ").append(point[0]).append(",").append(point[1]).append('\n');
    // Dispatch real Android touchscreen events to the rendered ReaderPassage view.
    // This exercises the app's gesture detector, hit-testing and offline lookup, without
    // relying on host window injection or GPU overlay animation to deliver the pointer.
    runOnMainSync(() -> {
      long at=SystemClock.uptimeMillis();
      MotionEvent down=MotionEvent.obtain(at,at,MotionEvent.ACTION_DOWN,point[0],point[1],0);
      MotionEvent up=MotionEvent.obtain(at,at+42,MotionEvent.ACTION_UP,point[0],point[1],0);
      down.setSource(InputDevice.SOURCE_TOUCHSCREEN);
      up.setSource(InputDevice.SOURCE_TOUCHSCREEN);
      try {
        passage.dispatchTouchEvent(down);
        passage.dispatchTouchEvent(up);
      } finally { down.recycle(); up.recycle(); }
    });
    AccessibilityNodeInfo recognized=waitFor(n -> n.isClickable() && has(n,writing+" · "+kana)
        || s(n.getText()).equals(writing),"dictionary result for "+surface+" expected "+writing);
    if(recognized.isClickable() && has(recognized,writing+" · "+kana)) {
      check(recognized.performAction(AccessibilityNodeInfo.ACTION_CLICK),"select expected reading");
      waitFor(n -> s(n.getText()).equals(writing),"dictionary spelling after choosing reading");
    }
    waitFor(n -> s(n.getText()).equals(kana),"reading "+kana);
    waitFor(n -> s(n.getText()).toLowerCase(Locale.ROOT).contains(gloss),"meaning "+gloss);
    waitFor(n -> s(n.getText()).equals(sentence),"preserved sample "+sentence);
    trace.append("PASS reader tap "+surface+" offset "+charInWord+" → "+writing+" "+kana+" "+gloss).append('\n');
    runOnMainSync(app::onBackPressed);
    waitFor(n -> s(n.getText()).equals(SOURCE),"passage after dismiss");
    // The view's accessibility tree returns before its native modal/scrim animation is done.
    // Wait for the gesture target to be fully available before the next tap.
    waitForIdleSync();
    SystemClock.sleep(550);
  }
  private static TextView findPassage(View v){
    if(v instanceof TextView && v.getClass().getSimpleName().equals("ReaderPassage"))return (TextView)v;
    if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){
      TextView k=findPassage(g.getChildAt(i));if(k!=null)return k;
    }}
    return null;
  }
  private static String s(CharSequence t){return t==null?"":t.toString();}
  private static boolean has(AccessibilityNodeInfo n,String t){return s(n.getText()).contains(t)||s(n.getContentDescription()).contains(t);}
  private List<AccessibilityNodeInfo> nodes(){
    ArrayList<AccessibilityNodeInfo> out=new ArrayList<>();
    AccessibilityNodeInfo root=ui.getRootInActiveWindow();if(root==null)return out;
    ArrayDeque<AccessibilityNodeInfo> q=new ArrayDeque<>();q.add(root);
    while(!q.isEmpty()&&out.size()<600){
      AccessibilityNodeInfo n=q.removeFirst();
      if(n.isVisibleToUser()&&PKG.equals(s(n.getPackageName())))out.add(n);
      for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo k=n.getChild(i);if(k!=null)q.addLast(k);}
    }
    return out;
  }
  private AccessibilityNodeInfo waitFor(Predicate<AccessibilityNodeInfo> where,String msg){
    long end=SystemClock.uptimeMillis()+18000;
    while(SystemClock.uptimeMillis()<end){
      for(AccessibilityNodeInfo n:nodes())if(where.test(n))return n;
      SystemClock.sleep(180);
    }
    throw new AssertionError("Missing "+msg);
  }
  private static void check(boolean v,String why){if(!v)throw new AssertionError(why);}
}
