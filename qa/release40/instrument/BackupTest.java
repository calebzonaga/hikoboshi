package qa.hikoboshi.backup40;
import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.function.Predicate;
public final class BackupTest extends Instrumentation {
  static final String PKG="dev.kotoba.launcher.next";
  static final Uri BASE=Uri.parse("content://qa.hikoboshi.backup40.fixtures");
  private UiAutomation ui;
  private Activity app;
  private Context ctx;
  @Override public void onCreate(Bundle args){super.onCreate(args);start();}
  @Override public void onStart(){
    Bundle r = new Bundle();
    try {
      ctx=getTargetContext();
      check(PKG.equals(ctx.getPackageName()),"target");
      SharedPreferences prefs=ctx.getSharedPreferences("kotoba",0);
      check(prefs.edit().putInt("volume",71).commit(),"seed fixture prefs");
      ctx.getSharedPreferences("first_open_setup",0).edit().putInt("state",2).commit();
      ctx.getSharedPreferences("local_release_notes",0).edit().putLong("shown_version",42).commit();
      ui=getUiAutomation();
      app=startActivitySync(new Intent().setClassName(PKG,"dev.kotoba.launcher.MainActivity")
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      // Exercise the real drawer UI for navigation; inject a synthetic picker-result seam
      // only after furnishing a deliberately blocked ContentResolver stream.
      enterSettings();
      click(n -> has(n,"Data and backups"),"Data & Backups");
      waitNode(n -> has(n,"Restore a local Hikoboshi backup"),"restore row");
      deliver("slow");
      long deadline=SystemClock.uptimeMillis()+7000;
      while(!ctx.getContentResolver().call(BASE,"opened",null,null).getBoolean("opened")){
        check(SystemClock.uptimeMillis()<deadline,"slow provider never opened"); SystemClock.sleep(100);
      }
      runOnMainSync(() -> app.onBackPressed());
      waitNode(n -> n.isClickable() && has(n,"Data and backups"),"settings index after Back");
      click(n -> has(n,"Data and backups"),"reenter Data & Backups");
      waitNode(n -> has(n,"Restore a local Hikoboshi backup"),"reentered restore row");
      ctx.getContentResolver().call(BASE,"release",null,null);
      long settle=SystemClock.uptimeMillis()+1800;
      while(SystemClock.uptimeMillis()<settle) {
        check(find(n -> has(n,"Backup date: 2001-01-02"))==null,
            "old completed provider result reopened preview");
        SystemClock.sleep(120);
      }
      deliver("fast");
      waitNode(n -> has(n,"Backup date: 2002-02-03"),"fresh preview");
      check(find(n -> has(n,"Backup date: 2001-01-02"))==null,"older preview appeared");
      waitNode(n -> has(n,"Saved word count: 0"),"preview metadata");
      check(prefs.getInt("volume",-1)==71,"preview mutated data");
      click(n -> has(n,"戻る"),"cancel preview");
      waitNode(n -> has(n,"Restore a local Hikoboshi backup"),"restore row after cancel");
      check(find(n -> has(n,"Backup date:"))==null,"preview reopened");
      check(prefs.getInt("volume",-1)==71,"cancellation changed data");
      r.putString("stream","\nPASS_EXACT_SOURCE_BACKUP_PREVIEW\n");finish(Activity.RESULT_OK,r);
    } catch(Throwable t){
      r.putString("stream","\nFAIL: "+android.util.Log.getStackTraceString(t)+"\n");
      finish(Activity.RESULT_CANCELED,r);
    }
  }
  private void enterSettings(){click(n -> has(n,"Settings")||has(n,"設定"),"Home Settings");}
  private void deliver(String id) {
    runOnMainSync(() -> {
      try {
        Method m=app.getClass().getDeclaredMethod("previewRestore",Uri.class);
        m.setAccessible(true); m.invoke(app,Uri.withAppendedPath(BASE,id));
      }catch(Exception e) {throw new AssertionError(e);}
    });
  }
  private static String s(CharSequence x){return x==null?"":x.toString();}
  private static boolean has(AccessibilityNodeInfo n,String text){
    return s(n.getText()).contains(text)||s(n.getContentDescription()).contains(text);
  }
  private AccessibilityNodeInfo find(Predicate<AccessibilityNodeInfo> p){
    AccessibilityNodeInfo a=ui.getRootInActiveWindow();
    if(a==null)return null;
    ArrayDeque<AccessibilityNodeInfo> q=new ArrayDeque<>();q.add(a);
    while(!q.isEmpty()){
      AccessibilityNodeInfo n=q.removeFirst();
      if(n.isVisibleToUser()&&PKG.equals(s(n.getPackageName()))&&p.test(n))return n;
      for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo c=n.getChild(i);if(c!=null)q.addLast(c);}
    }
    return null;
  }
  private AccessibilityNodeInfo waitNode(Predicate<AccessibilityNodeInfo> p,String name){
    long end=SystemClock.uptimeMillis()+11000;
    while(SystemClock.uptimeMillis()<end){AccessibilityNodeInfo n=find(p);if(n!=null)return n;SystemClock.sleep(180);}
    throw new AssertionError("Missing: "+name);
  }
  private void click(Predicate<AccessibilityNodeInfo> p,String name){
    check(waitNode(n -> n.isClickable()&&p.test(n),name).performAction(AccessibilityNodeInfo.ACTION_CLICK),name);
  }
  private static void check(boolean value,String msg){if(!value)throw new AssertionError(msg);}
}
