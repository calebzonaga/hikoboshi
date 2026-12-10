package dev.kotoba.launcher;

public final class KanaLocalEditTest {
  private static final class Editor {
    final KanaComposition c = new KanaComposition();
    String text;
    int a,b;
    Editor(String text,int a,int b) { this.text=text; this.a=a; this.b=b; }
    KanaComposition.Candidate type(String raw) { return edit(raw, false); }
    KanaComposition.Candidate tail(String raw) { return edit(raw, true); }
    KanaComposition.Candidate edit(String raw,boolean tail) {
      LauncherKeyEdit.Range r = tail ? LauncherKeyEdit.deletion(text,a,b) : LauncherKeyEdit.selection(text,a,b);
      KanaComposition.LocalEdit plan = c.planLocalEdit(text,a,b,r,raw,tail);
      text = text.substring(0,r.start)+raw+text.substring(r.end);
      return c.finishLocalEdit(plan,text,a=r.start+raw.length(),b=a);
    }
  }
  static void need(boolean okay,String reason) { if (!okay) throw new AssertionError(reason); }
  public static void main(String[] args) {
    Editor e = new Editor("🐈かな犬",4,4);
    need(e.type("き")==null,"a single kana stays literal");
    KanaComposition.Candidate k = e.type("ょ");
    need(k!=null && k.raw.equals("きょ") && k.start==4,"never own previous kana / emoji");
    KanaComposition.Candidate today = e.type("う");
    need(today.raw.equals("きょう") && e.text.equals("🐈かなきょう犬")
        && !e.c.owns(k,e.text,e.a,e.b),"new key invalidates old candidate");
    k=e.tail("");
    need(k.raw.equals("きょ") && !e.c.owns(today,e.text,e.a,e.b),"delete one owned tail");
    need(e.tail("")==null && e.text.equals("🐈かなき犬"),"one kana remains literal");
    need(e.type("。")==null && e.type("か")==null,"punctuation ends run");
    need(e.type("な").raw.equals("かな") && e.text.equals("🐈かなき。かな犬"),"do not scan back");
    need(e.tail("に").raw.equals("かに"),"owned last-character rewrite");
    e.c.invalidate();
    need(e.tail("ね")==null && e.type("ー")==null && e.type("き")==null,
        "external edit ends ownership; standalone prolonged mark stays literal");
    need(e.type("ー").raw.equals("きー"),"prolonged mark may extend owned run");

    Editor selected=new Editor("猫かな犬",3,1);
    need(selected.type("カ")==null && selected.type("ナ").readingKey.equals("かな")
        && selected.text.equals("猫カナ犬"),"reversed selection replacement retains exact script");
    need(selected.c.owns(selected.c.capture("猫カナ犬",1,3,3),"猫カナ犬",3,3),"exact text");
    LauncherKeyEdit.Range at=LauncherKeyEdit.selection(selected.text,3,3);
    KanaComposition.LocalEdit p=selected.c.planLocalEdit(selected.text,3,3,at,"き",false);
    need(selected.c.finishLocalEdit(p,"猫カナと犬",4,4)==null,"filter transformed key");
    need(selected.type("は")==null,"filter invalidated earlier run");
    at=LauncherKeyEdit.selection(selected.text,selected.a,selected.b);
    p=selected.c.planLocalEdit(selected.text,selected.a,selected.b,at,"し",false);
    selected.c.invalidate();
    need(selected.c.finishLocalEdit(p,"猫カナはし犬",5,5)==null,"stale local plan rejected");
    Editor original = new Editor("🐈・犬",3,3);
    need(original.type("か")==null,"single kana from the old editor is literal");
    KanaComposition.Candidate old = original.type("み");
    LauncherKeyEdit.Range oldCaret = LauncherKeyEdit.selection(original.text,original.a,original.b);
    KanaComposition.LocalEdit oldPlan = original.c.planLocalEdit(
        original.text,original.a,original.b,oldCaret,"の",false);
    need(original.c.owns(old,original.text,original.a,original.b),"old editor initially owns result");
    original.c.invalidate();
    Editor replacement = new Editor(original.text,original.a,original.b);
    need(!original.c.owns(old,original.text,original.a,original.b)
        && !replacement.c.owns(old,replacement.text,replacement.a,replacement.b),
        "recreating the editor with identical text and caret rejects the old result");
    need(replacement.c.finishLocalEdit(oldPlan,"🐈・かみの犬",6,6)==null,
        "recreated editor rejects a pending edit from the old editor");
    replacement.a=3;
    replacement.b=5;
    need(replacement.type("か")==null,"new editor replaces only the selected span");
    KanaComposition.Candidate fresh=replacement.type("み");
    need(replacement.c.owns(fresh,replacement.text,replacement.a,replacement.b)
        && !replacement.c.owns(old,replacement.text,replacement.a,replacement.b),
        "new explicit typing makes only the new token valid");
    String converted=replacement.text.substring(0,fresh.start)+"紙"+replacement.text.substring(fresh.end);
    need(converted.equals("🐈・紙犬"),"new result preserves adjacent characters");
    replacement.c.invalidate();
    need(!replacement.c.owns(fresh,replacement.text,replacement.a,replacement.b),
        "retiring before replacement blocks a second click even if text is unchanged");
    System.out.println("KanaLocalEditTest: bounded owned runs, exact replacement, and stale fences passed");
  }
}
