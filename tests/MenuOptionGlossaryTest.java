package dev.kotoba.launcher;

final class MenuOptionGlossaryTest {
  public static void main(String[] args) {
    String[] options = {"閉じる", "戻る", "保存", "保存済み", "リセット", "復元", "読みを表示", "読める", "辞書", "編集", "OK"};
    for (String option : options) {
      MenuOptionGlossary.Entry help = MenuOptionGlossary.lookup(option);
      if (help == null || help.reading == null || help.english.isBlank())
        throw new AssertionError("Missing help for " + option);
    }
    if (!"ふくげん".equals(MenuOptionGlossary.lookup("復元").reading))
      throw new AssertionError("Backup restore uses the wrong reading");
    if (MenuOptionGlossary.lookup("unknown") != null || MenuOptionGlossary.lookup(null) != null)
      throw new AssertionError("Do not infer meanings of unrecognized menu labels");
    if (MenuOptionGlossary.lookup("保存済み") == MenuOptionGlossary.lookup("保存"))
      throw new AssertionError("Already saved and Save should have distinct meanings");
    System.out.println("15 menu option glossary checks passed");
  }
}
