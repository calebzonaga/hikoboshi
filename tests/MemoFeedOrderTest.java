package dev.kotoba.launcher;

import java.util.List;

public final class MemoFeedOrderTest {
  private static final class Row {
    final long stamp;
    final boolean imported;
    Row(long stamp, boolean imported) { this.stamp = stamp; this.imported = imported; }
  }

  public static void main(String[] args) {
    Row recent = new Row(30, false), tieA = new Row(20, false), tieB = new Row(20, false);
    Row early = new Row(10, false), imported = new Row(0, true);
    List<Row> newest = List.of(recent, tieA, tieB, early, imported);
    check(order(newest, false) == newest, "Newest reuses the canonical newest list");
    check(order(newest, true).equals(List.of(early, tieA, tieB, recent, imported)),
        "Ascending preserves ties and leaves the undated import at the end");
    check(newest.get(0) == recent && newest.get(4) == imported, "Store order never mutates");
    check(order(List.of(imported), true).equals(List.of(imported)), "Legacy-only list remains visible");
    System.out.println("Memo feed keeps stable timestamp ties and an undated legacy entry.");
  }

  private static List<Row> order(List<Row> rows, boolean ascending) {
    return MemoFeedOrder.visible(rows, ascending, row -> row.imported, row -> row.stamp);
  }

  private static void check(boolean value, String message) {
    if (!value) throw new AssertionError(message);
  }
}
