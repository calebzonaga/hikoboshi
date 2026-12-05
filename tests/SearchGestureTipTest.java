package dev.kotoba.launcher;

public class SearchGestureTipTest {
  public static void main(String[] args) {
    check(SearchGestureTip.shouldOffer(false, true, false), "Offer once on an idle Home");
    check(!SearchGestureTip.shouldOffer(true, true, false), "Skip after discovery or showing");
    check(!SearchGestureTip.shouldOffer(false, false, false), "Wait for an unobstructed Home");
    check(!SearchGestureTip.shouldOffer(false, true, true), "Don't teach conflicting touch gestures");
    System.out.println("SearchGestureTipTest: passed");
  }

  private static void check(boolean condition, String label) {
    if (!condition) throw new AssertionError(label);
  }
}
