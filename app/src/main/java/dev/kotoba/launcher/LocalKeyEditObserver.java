package dev.kotoba.launcher;

/** Records the single native TextWatcher mutation expected for an explicitly local key edit. */
final class LocalKeyEditObserver {
  private final int start, before, count;
  private int phase;
  private boolean invalid;

  LocalKeyEditObserver(int start, int before, int count) {
    if (start < 0 || before < 0 || count < 0)
      throw new IllegalArgumentException("Negative local edit range");
    this.start = start;
    this.before = before;
    this.count = count;
  }

  void beforeTextChanged(int actualStart, int oldCount, int newCount) {
    observe(0, actualStart, oldCount, newCount);
  }

  void onTextChanged(int actualStart, int oldCount, int newCount) {
    observe(1, actualStart, oldCount, newCount);
  }

  void afterTextChanged() {
    if (phase != 2 || invalid) invalid = true;
    else phase = 3;
  }

  /** Filtered, rejected, duplicate, or nested callbacks cannot confer composition ownership. */
  boolean accepted() { return phase == 3 && !invalid; }

  private void observe(int expectedPhase, int actualStart, int oldCount, int newCount) {
    if (invalid || phase != expectedPhase || actualStart != start || oldCount != before
        || newCount != count) invalid = true;
    else phase++;
  }
}
