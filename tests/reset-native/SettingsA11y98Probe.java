package dev.kotoba.qa;
import android.app.*;
import android.content.Intent;
import android.os.*;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.EditText;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

public final class SettingsA11y98Probe extends Instrumentation {
  private static final String PKG="dev.kotoba.launcher.next";
  private static final String PLAY=" · Playback. Playback controls, visual effects, and optional notification access.";
  private Activity activity;
  @Override public void onCreate(Bundle b){super.onCreate(b);start();}
  private void go(String page)throws Exception {
    Method m=activity.getClass().getDeclaredMethod("go",String.class,String.class);
    m.setAccessible(true);
    runOnMainSync(()->{try{m.invoke(activity,page,"open");}catch(Exception e){throw new RuntimeException(e);}});
  }
  private static String str(CharSequence c){return c==null?"":c.toString();}
  private void collect(AccessibilityNodeInfo v,Predicate<AccessibilityNodeInfo> f,List<AccessibilityNodeInfo> hits) {
    if(v==null)return;
    if(PKG.equals(str(v.getPackageName())) && v.isVisibleToUser() && f.test(v))hits.add(v);
    for(int i=0;i<v.getChildCount();i++)collect(v.getChild(i),f,hits);
  }
  private List<AccessibilityNodeInfo> list(Predicate<AccessibilityNodeInfo> f){
    List<AccessibilityNodeInfo> a=new ArrayList<>();
    collect(getUiAutomation().getRootInActiveWindow(),f,a);return a;
  }
  private AccessibilityNodeInfo find(String what,Predicate<AccessibilityNodeInfo> f,int scroll)throws Exception{
    long end=SystemClock.uptimeMillis()+10000;
    for(int i=0;SystemClock.uptimeMillis()<end;i++){
      List<AccessibilityNodeInfo> ns=list(f);
      if(ns.size()>1)throw new AssertionError("duplicate visible nodes: "+what);
      if(ns.size()==1)return ns.get(0);
      if(scroll!=0 && i>=4){
        final int action=scroll<0?AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD:AccessibilityNodeInfo.ACTION_SCROLL_FORWARD;
        for(AccessibilityNodeInfo n:list(v->v.isScrollable()))if(n.performAction(action))break;
      }
      SystemClock.sleep(140);
    }
    throw new AssertionError("no accessible node: "+what);
  }
  private AccessibilityNodeInfo desc(String s,boolean action,boolean heading,int scroll)throws Exception{
    return find(s,n->str(n.getContentDescription()).equals(s) && (!heading||n.isHeading()) &&
      (!action || n.isEnabled() && n.isClickable()),scroll);
  }
  private void click(AccessibilityNodeInfo v){
    if(!v.performAction(AccessibilityNodeInfo.ACTION_CLICK))throw new AssertionError("click failed "+v);
  }
  private void heading(String name,int scroll)throws Exception {
    find("heading "+name,n->n.isHeading()&&(str(n.getContentDescription()).equals(name)||
      str(n.getContentDescription()).startsWith(name+" · ")),scroll);
  }
  private void textAction(String s,int scroll)throws Exception{
    click(find(s,n->n.isEnabled() && n.isClickable() &&
        (java.util.Arrays.stream(s.split("\\|")).anyMatch(label->str(n.getText()).equals(label)||
          str(n.getContentDescription()).equals(label)||str(n.getContentDescription()).startsWith(label+" · "))),scroll));
  }
  private void language(String mode,boolean kanaBefore, String kanaAfter,int direction)throws Exception{
    textAction(kanaBefore?"げんごせってい":"言語設定",direction);
    textAction(mode,-1);
    click(desc(kanaAfter+" · Back to Settings",true,false,-1));
  }
  private void examine(AccessibilityNodeInfo n)throws Exception {
    int action=0;
    for(AccessibilityNodeInfo.AccessibilityAction a:n.getActionList()){
      String label=str(a.getLabel()).toLowerCase(java.util.Locale.ROOT);
      if(label.contains("english meaning") || label.contains("examine")){action=a.getId();break;}
    }
    if(action==0)throw new AssertionError("named English Meaning/Examine action missing");
    if(!n.performAction(action))throw new AssertionError("named Examine action rejected");
    find("Playback meaning",v->str(v.getText()).contains("Playback controls, visual effects, and optional notification access."),0);
    sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
  }
  private EditText searchField(){
    return activity.getWindow().getDecorView().findViewWithTag("searchInput");
  }
  // Search auto-focuses its real EditText. Hide the keyboard without navigating
  // back or changing the production input/watchers, then observe the app window.
  private void hideSearchIme() {
    runOnMainSync(()->{
      EditText e=searchField();
      if(e==null || !e.isAttachedToWindow() || e.getWindowToken()==null)
        throw new AssertionError("Search input/window token missing");
      android.view.inputmethod.InputMethodManager imm=
          activity.getSystemService(android.view.inputmethod.InputMethodManager.class);
      if(imm==null)throw new AssertionError("InputMethodManager unavailable");
      imm.hideSoftInputFromWindow(e.getWindowToken(),0);
    });
  }
  private void awaitSearchAppWindow() throws Exception {
    long end=SystemClock.uptimeMillis()+5000;
    int consecutive=0;
    do {
      // Covers asynchronous show from the normal Search focus request.
      hideSearchIme();
      AccessibilityNodeInfo w=getUiAutomation().getRootInActiveWindow();
      if(w!=null && PKG.equals(str(w.getPackageName()))) {
        if(++consecutive==3)return;
      } else consecutive=0;
      SystemClock.sleep(150);
    } while(SystemClock.uptimeMillis()<end);
    throw new AssertionError("Search did not regain app-owned accessibility window after IME hide");
  }
  private void searchBack()throws Exception {
    go("search");
    String q="playback wave";
    awaitSearchAppWindow();
    runOnMainSync(()->{EditText e=searchField();if(e==null)throw new AssertionError("Search input missing");e.setText(q);});
    awaitSearchAppWindow();
    AccessibilityNodeInfo result=find("visible Playback wave label",
        n->str(n.getText()).equals("なみうつさいせいバー"),1);
    AccessibilityNodeInfo row=result;
    for(int depth=0;row!=null && depth<6;depth++,row=row.getParent()) {
      if(!PKG.equals(str(row.getPackageName())))break;
      if(row.isVisibleToUser() && row.isEnabled() && row.isClickable())break;
    }
    if(row==null || !PKG.equals(str(row.getPackageName())) || !row.isVisibleToUser() ||
       !row.isEnabled() || !row.isClickable())
      throw new AssertionError("Playback wave title has no app-owned actionable ancestor");
    click(row);
    click(desc("けんさくにもどる · Back to Search",true,false,-1));
    long end=SystemClock.uptimeMillis()+8000;
    boolean[] restored={false};
    do{
      runOnMainSync(()->{EditText e=searchField();restored[0]=e!=null && str(e.getText()).equals(q);});
      if(restored[0])return;
      SystemClock.sleep(100);
    }while(SystemClock.uptimeMillis()<end);
    throw new AssertionError("Search Back did not restore the original query");
  }
  private void check()throws Exception {
    Intent i=new Intent(Intent.ACTION_MAIN);
    i.setClassName(PKG,"dev.kotoba.launcher.MainActivity");
    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK);
    activity=startActivitySync(i);
    go("settings");
    heading("設定",-1);
    language("ひらがな",false,"せっていにもどる",1);
    desc("せってい",false,true,-1);
    desc("がめんとことば",false,true,1);
    desc("がめんはいち · Home layout. Home quick actions, shortcuts, weather, battery display, and the kana slider.",true,false,1);
    examine(desc("さいせい"+PLAY,true,false,1));
    click(desc("さいせい"+PLAY,true,false,1));
    desc("さいせい",false,true,-1);
    click(desc("せっていにもどる · Back to Settings",true,false,-1));
    desc("データ · Data and backups. Backup, restore, app updates, patch notes, and help.",true,false,1);
    searchBack();
    go("settings");
    language("英語ガイド|えいごガイド",true,"設定に戻る",1);
    heading("設定",-1);
    click(desc("再生"+PLAY,true,false,1));
    heading("再生",-1);
    click(desc("設定に戻る · Back to Settings",true,false,-1));
    // Back restores the previous Playback offset; Language is above it.
    language("漢字",false,"設定に戻る",-1);
    heading("設定",-1);
    click(desc("再生"+PLAY,true,false,1));
    heading("再生",-1);
    click(desc("設定に戻る · Back to Settings",true,false,-1));
    language("振り仮名",false,"設定に戻る",-1);
    heading("設定",-1);
    runOnMainSync(activity::finish);
  }
  @Override public void onStart(){
    Bundle b=new Bundle();
    try{
      check();
      b.putString("a11y98","PASS Settings accessibility labels, headings, Back and Examine");
      b.putString("stream","API "+Build.VERSION.SDK_INT+" native accessibility-node proof; not spoken TalkBack");
      finish(Activity.RESULT_OK,b);
    }catch(Throwable e){
      b.putString("stream",android.util.Log.getStackTraceString(e));finish(Activity.RESULT_CANCELED,b);
    }
  }
}
