package dev.kotoba.launcher;

final class KanaJump {
  private KanaJump() {}

  static int clamp(int requested, int content, int viewport) {
    return Math.max(0, Math.min(requested, Math.max(0, content - Math.max(0, viewport))));
  }

  static boolean isApproachingOrAt(int current, int previous, int target) {
    if (current == target) return true;
    return (previous < current && current < target) || (target < current && current < previous);
  }
}
