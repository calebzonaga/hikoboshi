package dev.kotoba.launcher;

/** Workspace-local coordinates for a decorative kana scrub bubble. */
final class KanaPreviewPosition {
  private KanaPreviewPosition() {}

  static int left(int railLeft, int railRight, int workspaceWidth, int bubbleWidth, int gap,
      int inset) {
    boolean leftRail = railLeft <= workspaceWidth - railRight;
    return clamp(leftRail ? railRight + gap : railLeft - gap - bubbleWidth,
        workspaceWidth, bubbleWidth, inset);
  }

  static int top(int thumbY, int workspaceHeight, int bubbleHeight, int rise, int inset) {
    return clamp(thumbY - rise - bubbleHeight / 2, workspaceHeight, bubbleHeight, inset);
  }

  private static int clamp(int value, int span, int size, int inset) {
    int max = Math.max(0, span - size);
    int margin = Math.min(inset, max / 2);
    return Math.max(margin, Math.min(value, max - margin));
  }
}
