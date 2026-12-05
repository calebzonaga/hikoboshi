package dev.kotoba.launcher;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;

public final class FavoriteSlotsTest {
  public static void main(String[] args) {
    check("a,b,c", "c,a", "c,b,a"); // The hidden shortcut returns to slot 2.
    check("a,b,c,d,e", "e,a,c", "e,b,a,d,c"); // Two unaffected unavailable slots.
    check("missing,a,c,last", "c,a,new", "missing,c,a,last,new");
    check("missing,a,a,c", "c,a", "missing,c,a");
    check("", "a,b", "a,b");
    check("a,missing", "", "a,missing");
    if (!FavoriteSlots.unavailable(ids("a,missing,b"), new HashSet<>(ids("a,b")), true)
        .equals(ids("missing"))) throw new AssertionError("Unavailability from verified catalog");
    if (!FavoriteSlots.unavailable(ids("a,missing,b"), new HashSet<>(), false).isEmpty())
      throw new AssertionError("Unverified absence cannot diagnose missing pins");
    checkEmpty(false, true, false, FavoriteSlots.EmptyTray.EMPTY);
    checkEmpty(true, true, false, FavoriteSlots.EmptyTray.UNAVAILABLE);
    checkEmpty(true, false, false, FavoriteSlots.EmptyTray.LOADING);
    checkEmpty(false, false, false, FavoriteSlots.EmptyTray.LOADING);
    checkEmpty(true, false, true, FavoriteSlots.EmptyTray.UNVERIFIED);
    System.out.println("FavoriteSlotsTest: 13 availability/order/empty tray cases passed");
  }

  private static void checkEmpty(boolean saved, boolean verified, boolean failed,
      FavoriteSlots.EmptyTray state) {
    if (FavoriteSlots.emptyTray(saved, verified, failed) != state)
      throw new AssertionError("Incorrect empty tray state: " + state);
  }

  private static List<String> ids(String values) {
    return values.isEmpty() ? java.util.Collections.emptyList() : Arrays.asList(values.split(","));
  }

  private static void check(String saved, String visible, String expected) {
    List<String> actual = FavoriteSlots.replaceVisible(ids(saved), ids(visible));
    if (!actual.equals(ids(expected))) throw new AssertionError(actual + " != " + expected);
  }
}
