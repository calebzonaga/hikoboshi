package dev.kotoba.launcher;

/** Captures direct train-card taps but only resolves a double after the second valid release. */
final class TrainTapGesture {
  enum Result { NONE, CONFIRM_SINGLE, SINGLE, DOUBLE }

  private final int timeout, maxHold, touchSlop, doubleTapSlop;
  private boolean tracking, second, pending;
  private long startedAt, firstUpAt;
  private float startX, startY, firstX, firstY;

  TrainTapGesture(int timeout, int maxHold, int touchSlop, int doubleTapSlop) {
    this.timeout = timeout;
    this.maxHold = maxHold;
    this.touchSlop = touchSlop;
    this.doubleTapSlop = doubleTapSlop;
  }

  Result down(long now, float x, float y) {
    second = pending && now >= firstUpAt && now - firstUpAt < timeout
        && !ExamineHoldTiming.outsideSlop(firstX, firstY, x, y, doubleTapSlop);
    Result first = pending && !second ? Result.SINGLE : Result.NONE;
    pending = false;
    tracking = true;
    startedAt = now;
    startX = x;
    startY = y;
    return first;
  }

  void move(float x, float y) {
    if (tracking && ExamineHoldTiming.outsideSlop(startX, startY, x, y, touchSlop))
      tracking = false;
  }

  Result up(long now, float x, float y) {
    move(x, y);
    boolean tap = tracking && now >= startedAt && now - startedAt < maxHold;
    tracking = false;
    if (!tap) return Result.NONE;
    if (second) return Result.DOUBLE;
    pending = true;
    firstUpAt = now;
    firstX = startX;
    firstY = startY;
    return Result.CONFIRM_SINGLE;
  }

  Result confirm() {
    if (!pending) return Result.NONE;
    pending = false;
    return Result.SINGLE;
  }

  void cancel() {
    tracking = false;
    pending = false;
    second = false;
  }
}
