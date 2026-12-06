package dev.kotoba.launcher;

import static dev.kotoba.launcher.TrainTapGesture.Result.*;

final class TrainExpressTest {
  public static void main(String[] args) {
    motion();
    gestures();
    streaks();
    accessibleSpeed();
    System.out.println("Train Express preserves phase and distinguishes taps, drags, holds and cancels.");
  }


  private static void accessibleSpeed() {
    check(TrainSpeedAction.nextExpress(false, false), "Normal switches to Express");
    check(!TrainSpeedAction.nextExpress(true, false), "Express switches to normal");
    check(TrainSpeedAction.nextExpress(false, true) && TrainSpeedAction.nextExpress(true, true),
        "Speed action from static always shows Express");
    check(TrainSpeedAction.label(false, false).contains("Switch to Express speed (2×)"),
        "Normal names the next action");
    check(TrainSpeedAction.label(true, false).contains("Return to normal speed (1×)"),
        "Express names the next action");
    check(TrainSpeedAction.label(false, true).contains("Show train at Express speed (2×)"),
        "Static discloses that the action wakes the scenery");
    check(TrainSpeedAction.description(false, false).contains("normal speed (1×)")
        && TrainSpeedAction.description(true, false).contains("Express train (2×)")
        && TrainSpeedAction.description(true, true).contains("TV static."),
        "Accessibility description discloses the current mode");
  }

  private static void motion() {
    TrainMotionClock clock = new TrainMotionClock(1_000);
    check(clock.positionAt(500) == 0, "Initially offscreen does no work");
    clock.setRunning(true, 500);
    check(clock.positionAt(750) == 250, "1x advances by real elapsed time");
    clock.setExpress(true, 750);
    check(clock.positionAt(750) == 250, "1x to 2x is phase-continuous");
    check(clock.positionAt(950) == 650, "2x advances twice the distance");
    check(clock.positionAt(1_150) == 50, "Round trip wraps at the same track phase");
    clock.setExpress(false, 1_150);
    check(clock.positionAt(1_150) == 50, "2x to 1x is phase-continuous");
    check(clock.positionAt(1_200) == 100, "Normal speed returns without reset");
    clock.setRunning(false, 1_200);
    clock.setExpress(true, 2_000);
    check(clock.positionAt(2_500) == 100, "Hidden or TV-static scene never moves");
    clock.setRunning(false, 2_800);
    clock.setRunning(true, 3_000);
    clock.setRunning(true, 3_075);
    check(clock.positionAt(3_100) == 300, "Resumed express skips offscreen elapsed time");
  }

  private static void gestures() {
    TrainTapGesture tap = new TrainTapGesture(300, 215, 8, 30);
    check(tap.down(0, 10, 10) == NONE && tap.up(40, 10, 10) == CONFIRM_SINGLE,
        "Single tap delayed until confirmed");
    check(tap.confirm() == SINGLE && tap.confirm() == NONE, "Only one ordinary click");

    check(tap.down(800, 15, 15) == NONE && tap.up(820, 16, 15) == CONFIRM_SINGLE,
        "Double's first tap only arms the timer");
    check(tap.down(970, 16, 15) == NONE, "Second down never triggers speed");
    check(tap.confirm() == NONE, "Confirmed doubles cannot emit an ordinary click");
    check(tap.up(990, 17, 15) == DOUBLE && tap.confirm() == NONE,
        "Speed changes only on valid second release, with no TV toggle");

    tap.down(1_100, 12, 12);
    tap.up(1_140, 12, 12);
    tap.down(1_240, 12, 12);
    tap.move(22, 12);
    tap.move(12, 12);
    check(tap.up(1_270, 12, 12) == NONE && tap.confirm() == NONE,
        "Dragging, including out and back, invalidates the second release");

    tap.down(1_310, 8, 8);
    tap.up(1_330, 8, 8);
    tap.down(1_440, 8, 8);
    check(tap.up(1_660, 8, 8) == NONE && tap.confirm() == NONE,
        "Second long press does not switch speed or TV mode");

    tap.down(1_800, 10, 10);
    tap.up(1_810, 10, 10);
    check(tap.down(1_950, 44, 10) == SINGLE, "Two separated taps are not a double");
    check(tap.up(1_960, 44, 10) == CONFIRM_SINGLE && tap.confirm() == SINGLE,
        "Far-away second tap also produces one click");

    tap.down(2_000, 10, 10);
    tap.up(2_010, 10, 10);
    check(tap.down(2_310, 10, 10) == SINGLE, "Window expiry confirms the old tap");
    tap.cancel(); // Parent page swipe or multiple fingers.
    check(tap.up(2_350, 10, 10) == NONE && tap.confirm() == NONE,
        "Cancel cannot deliver a delayed or direct click");

    tap.down(2_500, 12, 12);
    tap.up(2_525, 12, 12);
    tap.cancel(); // Detached/background card.
    check(tap.confirm() == NONE, "Detached card cannot receive a delayed click");
  }

  private static void streaks() {
    check(TrainExpressStreaks.step(-1, 200) == -1, "Idle never shows particles");
    check(TrainExpressStreaks.step(200, 199) == -1, "Negative age never shows particles");
    check(TrainExpressStreaks.step(200, 200) == 0, "Burst begins on engagement");
    check(TrainExpressStreaks.step(200, 243) == 0, "Motion stays stepped on the pixel grid");
    check(TrainExpressStreaks.step(200, 244) == 1, "Next step uses elapsed time");
    check(TrainExpressStreaks.step(200, 859) == 14, "Only a brief tail remains");
    check(TrainExpressStreaks.step(200, 860) == -1, "Burst ends after 660 ms");
    for (int i = 0; i < TrainExpressStreaks.COUNT; i++) {
      check(TrainExpressStreaks.x(i, 8, 16, 64) < TrainExpressStreaks.x(i, 3, 16, 64),
          "Particles trail in the opposite direction of travel");
      check(TrainExpressStreaks.alpha(i, 14) < TrainExpressStreaks.alpha(i, 3),
          "The trail fades");
      check(TrainExpressStreaks.alpha(i, -1) == 0 && TrainExpressStreaks.alpha(i, 15) == 0,
          "No particles outside the short burst");
    }
  }

  private static void check(boolean condition, String why) {
    if (!condition) throw new AssertionError(why);
  }
}
