package dev.kotoba.launcher;
import java.text.Collator;
import java.util.*;
public final class DrawerCatalogProjectionTest {
  record Entry(String pkg, String custom, String reading, String label, String glyph) {}
  private static Map<String,List<Entry>> old(List<Entry> apps) {
    var sections = new LinkedHashMap<String,List<Entry>>();
    var sortKeys = new IdentityHashMap<Entry,String>();
    var readings = new IdentityHashMap<Entry,String>();
    for (String section : AppDrawerIndex.SECTION_ORDER) sections.put(section,new ArrayList<>());
    for (Entry app : apps) {
      var r=app.reading;
      readings.put(app,r);
      sortKeys.put(app,r.isEmpty()?app.glyph+app.label:r);
      sections.get(AppDrawerIndex.sectionFor(app.pkg,app.custom,r,app.label,app.glyph)).add(app);
    }
    var c=Collator.getInstance(Locale.JAPANESE);
    var cmp=Comparator.comparing((Entry app)->sortKeys.get(app),c).thenComparing(app->app.label,c);
    for (var list:sections.values()) list.sort(cmp);
    return sections;
  }
  private static DrawerCatalogProjection compact(List<Entry> apps) {
    return DrawerCatalogProjection.build(apps,
        app -> AppDrawerIndex.sectionFor(app.pkg, app.custom, app.reading, app.label, app.glyph),
        app -> app.reading.isEmpty() ? app.glyph + app.label : app.reading,
        Entry::label);
  }

  private static void verify(List<Entry> apps) {
    var before=old(apps);
    var after=compact(apps);
    int sec=0;
    for (var list:before.values()) {
      int p=after.start(sec), end=after.end(sec++);
      if(end-p!=list.size()) throw new AssertionError("section size");
      for(var app:list) if(app!=apps.get(after.catalogIndex(p++))) throw new AssertionError("order");
    }
  }
  private static List<Entry> fixture(int n, int seed) {
    var rand=new Random(seed);
    var result=new ArrayList<Entry>();
    String[] words={"アプリ","イベント","お店","きろく","しごと","設定","地図","時計","れんらく","動画","名刺","ヴォイス","ﾊﾞｯｸｱｯﾌﾟ","ＡＢＣ","札幌","博物館","名簿","和声","付箋","隠す","BGM","🦊キツネ"};
    for(int i=0;i<n;++i) {
      String label=words[rand.nextInt(words.length)] + (rand.nextBoolean()?"":rand.nextInt(7));
      String reading=rand.nextInt(5)==0?"":words[rand.nextInt(words.length)];
      String custom=rand.nextInt(6)==0?words[rand.nextInt(words.length)]:"";
      result.add(new Entry(i%40==0?"com.android.settings":"dev.synthetic.app"+i,custom,reading,label,"ア"));
    }
    var collator=Collator.getInstance(Locale.JAPANESE);
    result.sort(Comparator.comparing(Entry::label,collator));
    return result;
  }
  public static void main(String[] args) {
    for (int i = 0; i < 160; i++) verify(fixture(i % 3 == 0 ? 0 : i + 5, i));
    List<Entry> edits = List.of(
        new Entry("dev.apples", "か", "あ", "林檎", "ア"),
        new Entry("com.android.settings", "わ", "せってい", "設定", "セ"),
        new Entry("dev.other", "か", "あ", "林檎", "ア"));
    verify(edits);
    verify(List.of(new Entry("dev.apples", "な", "あ", "林檎", "ア"), edits.get(1), edits.get(2)));
    System.out.println("Drawer projection: exact section/order parity on 160 randomized catalogs and reading edits.");
  }
}
