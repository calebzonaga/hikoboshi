package dev.kotoba.launcher;

final class MainSectionScrollMemoryTest {
  public static void main(String[] args) {
    MainSectionScrollMemory memory = new MainSectionScrollMemory();
    check(memory.recall("apps", false) == null);
    memory.remember("apps", false, new MainSectionScrollMemory.Position(300, "か", 275, false));
    memory.remember("vocab", false, new MainSectionScrollMemory.Position(490, "さ", 470, false));
    memory.remember("vocab", true, new MainSectionScrollMemory.Position(600, "わ", 620, true));
    memory.remember("search", false, new MainSectionScrollMemory.Position(140, null, -1, false));
    check(memory.recall("apps", false).restoredY(315) == 340);
    check(memory.recall("apps", false).restoredY(-1) == 300);
    check(memory.recall("vocab", false).y == 490);
    check(memory.recall("vocab", true).restoredY(630) == 610 && memory.recall("vocab", true).railPinned);
    check(memory.recall("search", false) == null);
    memory.remember("apps", false, new MainSectionScrollMemory.Position(0, "★", 60, false));
    check(memory.recall("apps", false).restoredY(80) == 0);
    check(new MainSectionScrollMemory().recall("vocab", false) == null);
    check(MainSectionScrollMemory.canCarryPending(true, true, true, 0));
    check(!MainSectionScrollMemory.canCarryPending(false, true, true, 0));
    check(!MainSectionScrollMemory.canCarryPending(true, false, true, 0));
    check(!MainSectionScrollMemory.canCarryPending(true, true, false, 0));
    check(!MainSectionScrollMemory.canCarryPending(true, true, true, 7));
    MainSectionScrollMemory.Position where = new MainSectionScrollMemory.Position(414, "か", 400, false);
    MainSectionScrollMemory.WordToolReturn reader =
        MainSectionScrollMemory.WordToolReturn.capture("vocab", "reader", where);
    check(reader.matches("reader") && !reader.matches("dictionary") && reader.position.restoredY(425) == 439);
    MainSectionScrollMemory.WordToolReturn dictionary =
        MainSectionScrollMemory.WordToolReturn.capture("vocab", "dictionary", null);
    check(dictionary.matches("dictionary") && !dictionary.matches("search") && dictionary.position == null);
    check(MainSectionScrollMemory.WordToolReturn.capture("home", "reader", where) == null);
    check(MainSectionScrollMemory.WordToolReturn.capture("search", "dictionary", where) == null);
    check(MainSectionScrollMemory.WordToolReturn.capture("vocab", "search", where) == null);
    System.out.println("MainSectionScrollMemoryTest: passed");
  }

  private static void check(boolean value) {
    if (!value) throw new AssertionError("Main-section scroll memory mismatch");
  }
}
