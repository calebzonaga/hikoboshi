package dev.kotoba.launcher;

import static dev.kotoba.launcher.KanaFlick.Direction.*;

public final class KanaFlickMotionTest {
  public static void main(String[] args) {
    match(CENTER, KanaFlickMotion.finish(8, -14, 15, false));
    match(LEFT, KanaFlickMotion.direction(-15, 2, 15));
    match(UP, KanaFlickMotion.direction(-2, -15, 15));
    match(RIGHT, KanaFlickMotion.direction(15, -2, 15));
    match(DOWN, KanaFlickMotion.direction(2, 15, 15));
    match(LEFT, KanaFlickMotion.direction(-18, 18, 15));
    match(null, KanaFlickMotion.finish(8, -14, 15, true));
    match(null, KanaFlickMotion.finish(Float.NaN, 0, 15, false));
    match(null, KanaFlickMotion.direction(0, 0, 0));
    match("", KanaFlick.output(KanaFlick.Key.YA, KanaFlickMotion.finish(-18, 1, 15, true)));
    match("を", KanaFlick.output(KanaFlick.Key.WA, KanaFlickMotion.finish(-18, 1, 15, true)));
    System.out.println("Kana flick thresholds, dominant axis, cancellation and dead directions passed");
  }

  private static void match(Object planned, Object actual) {
    if (!java.util.Objects.equals(planned, actual)) throw new AssertionError(planned + " != " + actual);
  }
}
