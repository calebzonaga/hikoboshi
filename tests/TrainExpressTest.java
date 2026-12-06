package dev.kotoba.launcher;

import static dev.kotoba.launcher.TrainTapGesture.Result.*;

final class TrainExpressTest {
  public static void main(String[] args) {
    motion();
    gestures();
    streaks();
    cloudDrift();
    accessibleSpeed();
    System.out.println("Train Express preserves phase and distinguishes taps, drags, holds and cancels.");
  }


  private static void accessibleSpeed() {
    check(TrainSpeedAction.nextExpress(false, false), "Normal switches to Express");
    check(!TrainSpeedAction.nextExpress(true, false), "Express switches to normal");
    check(TrainSpeedAction.nextExpress(false, true) && TrainSpeedAction.nextExpress(true, true),
        "Speed action from static always shows Express");
    check(TrainSpeedAction.label(false, false).contains("Switch to Express speed (4×)"),
        "Normal names the next action");
    check(TrainSpeedAction.label(true, false).contains("Return to normal speed (1×)"),
        "Express names the next action");
    check(TrainSpeedAction.label(false, true).contains("Show train at Express speed (4×)"),
        "Static discloses that the action wakes the scenery");
    check(TrainSpeedAction.description(false, false).contains("normal speed (1×)")
        && TrainSpeedAction.description(true, false).contains("Express train (4×)")
        && TrainSpeedAction.description(true, true).contains("TV static."),
        "Accessibility description discloses the current mode");
  }

  private static void motion() {
    TrainMotionClock clock = new TrainMotionClock(1_000);
    check(clock.positionAt(500) == 0, "Initially offscreen does no work");
    clock.setRunning(true, 500);
    check(clock.positionAt(750) == 250, "1x advances by real elapsed time");
    clock.setExpress(true, 750);
    check(clock.positionAt(750) == 250, "1x to 4x is phase-continuous");
    check(clock.positionAt(850) == 650, "4x advances four times the distance");
    check(clock.positionAt(950) == 50, "4x wraps without jumping the track");
    check(clock.positionAt(1_150) == 850, "Round trip wraps at the same track phase");
    clock.setExpress(false, 1_150);
    check(clock.positionAt(1_150) == 850, "4x to 1x is phase-continuous");
    check(clock.positionAt(1_200) == 900, "Normal speed returns without reset");
    clock.setRunning(false, 1_200);
    clock.setExpress(true, 2_000);
    check(clock.positionAt(2_500) == 900, "Hidden or TV-static scene never moves");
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
    int beat = TrainExpressStreaks.STEP_MS * TrainMotionClock.EXPRESS_MULTIPLIER;
    check(TrainExpressStreaks.step(false, true, 0) == -1, "Normal speed has no wind");
    check(TrainExpressStreaks.step(true, false, 0) == -1, "Stationary/hidden view has no wind");
    check(TrainExpressStreaks.step(true, true, -1) == -1, "Negative travel does not draw wind");
    check(TrainExpressStreaks.step(true, true, beat - 1) == 0, "First wind beat holds");
    check(TrainExpressStreaks.step(true, true, beat) == 1, "Wind advances on the train clock");
    check(TrainExpressStreaks.step(true, true, beat * 32L) == 0, "Loop repeats rather than expiring");
    for (int width : new int[] {42, 100, 220}) {
      for (int step = 0; step < 32; step++) {
        int visible = 0;
        for (int i = 0; i < TrainExpressStreaks.COUNT; i++) {
          int x = TrainExpressStreaks.x(i, step, width);
          int end = x + TrainExpressStreaks.length(i, width);
          if (x < width && end > 0 && TrainExpressStreaks.alpha(i, step) >= 120) visible++;
        }
        check(visible >= 2, "multiple assertive winds stay visible throughout the loop");
      }
    }
    check(TrainExpressStreaks.x(0, 8, 100) < TrainExpressStreaks.x(0, 7, 100),
        "Wind moves opposite the direction of travel");
    check(TrainExpressStreaks.alpha(0, 0) == 0 && TrainExpressStreaks.alpha(0, 31) == 0,
        "Offscreen wrap leaves no abrupt flash");
    check(TrainExpressStreaks.alpha(0, 5) > TrainExpressStreaks.alpha(0, 2),
        "Wind tapers near the ends");
  }

  private static void cloudDrift() {
    int loop = 600, beat = TrainCloudMotion.STEP_MS;
    check(TrainCloudMotion.offset(beat - 1, 0, loop) == 0, "Clouds hold a pixel between wind steps");
    check(TrainCloudMotion.offset(beat, 0, loop) == 1, "Clouds drift one distant pixel at a time");
    check(TrainCloudMotion.offset(beat, 599, loop) == 0, "Cloud seam wraps without a gap");
    check(TrainCloudMotion.offset(0, -1, loop) == 599, "Cropped starting point stays inside the tile");
    check(TrainCloudMotion.PERIOD == loop
        && TrainCloudMotion.startingOffset(true) != TrainCloudMotion.startingOffset(false),
        "Both city phases use the same physical period without depending on viewport width");
    int previousX = TrainCloudMotion.weatherX(0);
    for (int i = 1; i < TrainCloudMotion.WEATHER_COUNT; i++) {
      int x = TrainCloudMotion.weatherX(i);
      check(x - previousX >= 28 && x - previousX <= 29, "Overcast clouds share a regular spacing");
      check(TrainCloudMotion.weatherY(i) >= 4 && TrainCloudMotion.weatherY(i) <= 10,
          "Overcast artwork stays clear of the track");
      previousX = x;
    }
    check(loop + TrainCloudMotion.weatherX(0) - previousX == 29 && previousX + 22 < loop,
        "Last overcast cloud fits before the seam; leading spacing is continuous");
    check(TrainCloudMotion.clearX(0) == 35
        && TrainCloudMotion.clearX(TrainCloudMotion.CLEAR_COUNT - 1) + 16 < loop,
        "Existing clear cloud shapes snap to whole source pixels and fit each repeated tile");
    TrainMotionClock clouds = new TrainMotionClock(TrainCloudMotion.cycleMs(loop));
    TrainMotionClock terrain = new TrainMotionClock(TrainCloudMotion.cycleMs(loop));
    clouds.setRunning(true, 10);
    terrain.setRunning(true, 10);
    terrain.setExpress(true, 100);
    long stop = 10 + beat * 3L;
    check(TrainCloudMotion.offset(clouds.positionAt(stop), 0, loop) == 3, "Express does not rush clouds");
    check(terrain.positionAt(stop) > clouds.positionAt(stop) * 3, "terrain visibly outruns the cloud layer");
    clouds.setRunning(false, stop);
    clouds.setRunning(true, stop + 5_000);
    check(TrainCloudMotion.offset(clouds.positionAt(stop + 5_000), 0, loop) == 3,
        "Pause returns at the same pixel");
  }

  private static void check(boolean condition, String why) {
    if (!condition) throw new AssertionError(why);
  }
}
