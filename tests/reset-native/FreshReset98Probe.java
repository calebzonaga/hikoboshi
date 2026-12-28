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

public final class FreshReset98Probe extends Instrumentation {
  private static final String PKG="dev.kotoba.launcher.next";
  private static final String PLAY=" · Playback. Playback controls, visual effects, and optional notification access.";
  private Activity activity;
  private String mode;
  @Override public void onCreate(Bundle b){super.onCreate(b);mode=b.getString("mode","");start();}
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
    long end=SystemClock.uptimeMillis()+45000;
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
  private void language(String mode,boolean kanaBefore, String kanaAfter)throws Exception{
    textAction(kanaBefore?"げんごせってい":"言語設定",1);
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
    long end=SystemClock.uptimeMillis()+30000;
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
  private void startLauncher(){
    Intent i=new Intent(Intent.ACTION_MAIN);
    i.setClassName(PKG,"dev.kotoba.launcher.MainActivity");
    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK);
    activity=startActivitySync(i);
  }
  private boolean notesHeading(AccessibilityNodeInfo n) {
    return str(n.getText()).equals("What's New in Hikoboshi 0.2.98") ||
        str(n.getContentDescription()).equals("What's New in Hikoboshi 0.2.98");
  }
  private void checkOnboarding()throws Exception {
    startLauncher();
    find("fresh city heading",n->str(n.getText()).equals("都市を選ぶ · Choose your city"),0);
    click(find("Atlanta city row",n->n.isClickable() && n.isEnabled() &&
        str(n.getText()).endsWith(" · Atlanta"),1));
    find("reading preset heading",n->str(n.getText()).equals("日本語のレベル · Japanese reading level"),0);
    textAction("Keep defaults",1);
    find("fresh permissions heading",n->str(n.getText()).equals("初回設定 · First-time setup"),0);
    find("optional notification access",n->str(n.getText()).equals("Open notification access"),1);
    textAction("Continue to Hikoboshi",1);
    long deadline=SystemClock.uptimeMillis()+15000;
    boolean[] completed={false};
    do {
      runOnMainSync(()->completed[0]=activity.getSharedPreferences("first_open_setup",0).getInt("state",0)==2);
      if(completed[0])break;
      SystemClock.sleep(200);
    }while(SystemClock.uptimeMillis()<deadline);
    if(!completed[0])throw new AssertionError("first-open setup did not finish");
    // SharedPreferences.apply is asynchronous. Verify actual persisted state
    // before force-stopping the synthetic guest's launcher for the cold test.
    long diskDeadline=SystemClock.uptimeMillis()+20000;
    do {
      if(persistedSetupMarkers())break;
      SystemClock.sleep(200);
    }while(SystemClock.uptimeMillis()<diskDeadline);
    if(!persistedSetupMarkers())throw new AssertionError("setup markers did not reach disk: "+markerSummary());
    runOnMainSync(activity::finish);
  }
  private String markerSummary() {
    android.content.SharedPreferences notes=activity.getSharedPreferences("local_release_notes",0);
    return "state="+activity.getSharedPreferences("first_open_setup",0).getInt("state",0)
        +" reading="+activity.getSharedPreferences("kotoba",0).getBoolean("firstOpenReadingPresetSelected",false)
        +" handled="+notes.getLong("shown_version",0)
        +" automatic="+notes.getBoolean("show_automatically",true);
  }
  private boolean diskValue(String file,String key,String value) {
    try {
      java.io.File f=new java.io.File(activity.getApplicationInfo().dataDir,"shared_prefs/"+file+".xml");
      org.xmlpull.v1.XmlPullParser parser=android.util.Xml.newPullParser();
      try(java.io.FileInputStream in=new java.io.FileInputStream(f)){
        parser.setInput(in,"UTF-8");
        int count=0;
        for(int event=parser.getEventType();event!=org.xmlpull.v1.XmlPullParser.END_DOCUMENT;event=parser.next())
          if(event==org.xmlpull.v1.XmlPullParser.START_TAG && key.equals(parser.getAttributeValue(null,"name"))
              && value.equals(parser.getAttributeValue(null,"value")))count++;
        return count==1;
      }
    }catch(Exception notYetPersisted){return false;}
  }
  private boolean persistedSetupMarkers() {
    return diskValue("first_open_setup","state","2") &&
        diskValue("kotoba","firstOpenReadingPresetSelected","true") &&
        diskValue("local_release_notes","shown_version","100");
  }
  private void checkFreshState(boolean setPrevious)throws Exception {
    startLauncher();
    final boolean[] complete={false};
    runOnMainSync(()->{
      android.content.SharedPreferences notes=activity.getSharedPreferences("local_release_notes",0);
      complete[0]=activity.getSharedPreferences("first_open_setup",0).getInt("state",0)==2 &&
          activity.getSharedPreferences("kotoba",0).getBoolean("firstOpenReadingPresetSelected",false) &&
          notes.getLong("shown_version",0)==100 && notes.getBoolean("show_automatically",true);
    });
    if(!complete[0])throw new AssertionError("onboarding/notes markers not persisted after cold reopen: "+markerSummary());
    long deadline=SystemClock.uptimeMillis()+30000;
    do{
      AccessibilityNodeInfo w=getUiAutomation().getRootInActiveWindow();
      if(w!=null&&PKG.equals(str(w.getPackageName())))break;
      SystemClock.sleep(140);
    }while(SystemClock.uptimeMillis()<deadline);
    AccessibilityNodeInfo w=getUiAutomation().getRootInActiveWindow();
    if(w==null||!PKG.equals(str(w.getPackageName())))throw new AssertionError("no visible app-owned window");
    if(!list(this::notesHeading).isEmpty())throw new AssertionError("unexpected repeated patch notes");
    if(setPrevious){
      final boolean[] committed={false};
      runOnMainSync(()->committed[0]=activity.getSharedPreferences("local_release_notes",0).edit()
          .putLong("shown_version",99).putBoolean("show_automatically",true).commit());
      if(!committed[0])throw new AssertionError("could not set synthetic previous-version marker");
    }
    runOnMainSync(activity::finish);
  }
  private void checkNotes()throws Exception {
    startLauncher();
    find("simulated previous-marker current notes",this::notesHeading,0);
    find("explicit one-time signing reset and data-loss disclosure", n -> {
      String text=str(n.getText())+" "+str(n.getContentDescription());
      return text.contains("Uninstall the old app before installing this release") &&
          text.contains("Uninstalling deletes its local app data") &&
          text.contains("Later releases signed with this new identity can update in place");
    },1);
    find("automatic patch notes on by default",n->n.isCheckable()&&!n.isChecked()&&
        (str(n.getText()).equals("Don't show patch notes after future updates")||
         str(n.getContentDescription()).equals("Don't show patch notes after future updates")),1);
    textAction("Got it",1);
    long deadline=SystemClock.uptimeMillis()+30000;
    boolean[] applied={false};
    do {
      runOnMainSync(()->{
        android.content.SharedPreferences prefs=activity.getSharedPreferences("local_release_notes",0);
        applied[0]=prefs.getLong("shown_version",0)==100&&prefs.getBoolean("show_automatically",true);
      });
      if(applied[0])break;
      SystemClock.sleep(100);
    }while(SystemClock.uptimeMillis()<deadline);
    if(!applied[0])throw new AssertionError("notes marker not saved");
    if(!list(this::notesHeading).isEmpty())throw new AssertionError("notes remain after dismissal");
    runOnMainSync(activity::finish);
  }
  @Override public void onStart(){
    Bundle b=new Bundle();
    try{
      if("onboard".equals(mode)){
        checkOnboarding();
        b.putString("onboardReset","PASS City Reading Permissions Continue");
      }else if("fresh-state".equals(mode)){
        checkFreshState(true);
        b.putString("freshReset","PASS persisted clean setup InitialNotesSuppressed");
      }else if("notes".equals(mode)){
        checkNotes();
        b.putString("resetNotes","PASS synthetic previous marker ResetDisclosure Dismiss Marker");
      }else if("cold".equals(mode)){
        checkFreshState(false);
        b.putString("coldReset","PASS persisted setup NotesNotRepeated");
      }else throw new AssertionError("unknown probe mode");
      b.putString("stream","API "+Build.VERSION.SDK_INT+" actual package-owned native nodes");
      finish(Activity.RESULT_OK,b);
    }catch(Throwable e){
      b.putString("stream",android.util.Log.getStackTraceString(e));finish(Activity.RESULT_CANCELED,b);
    }
  }
}
