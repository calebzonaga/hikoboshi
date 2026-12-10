package dev.kotoba.launcher;

public final class LocalKeyEditObserverTest {
  private static void need(boolean value,String detail){
    if (!value) throw new AssertionError(detail);
  }
  private static void one(LocalKeyEditObserver o,int start,int before,int after) {
    o.beforeTextChanged(start,before,after);
    o.onTextChanged(start,before,after);
    o.afterTextChanged();
  }
  public static void main(String[] args) {
    LocalKeyEditObserver clean=new LocalKeyEditObserver(4,2,1);
    one(clean,4,2,1);
    need(clean.accepted(),"exact native transaction");
    one(clean,4,2,1);
    need(!clean.accepted(),"duplicate transaction");

    LocalKeyEditObserver filter=new LocalKeyEditObserver(4,2,1);
    one(filter,4,2,0);
    need(!filter.accepted(),"filtered length");
    LocalKeyEditObserver partial=new LocalKeyEditObserver(4,2,1);
    partial.beforeTextChanged(4,2,1);
    partial.onTextChanged(4,2,1);
    need(!partial.accepted(),"missing after callback");

    LocalKeyEditObserver nested=new LocalKeyEditObserver(4,2,1);
    nested.beforeTextChanged(4,2,1);
    nested.onTextChanged(4,2,1);
    one(nested,0,0,1);
    nested.afterTextChanged();
    need(!nested.accepted(),"nested mutation");

    LocalKeyEditObserver cancelled=new LocalKeyEditObserver(4,2,1);
    need(!cancelled.accepted(),"no callback");
    LocalKeyEditObserver wrong=new LocalKeyEditObserver(4,2,1);
    one(wrong,3,2,1);
    need(!wrong.accepted(),"wrong location");
    LocalKeyEditObserver remove=new LocalKeyEditObserver(3,2,0);
    one(remove,3,2,0);
    need(remove.accepted(),"native delete");
    System.out.println("LocalKeyEditObserverTest passed");
  }
}
