package dev.kotoba.launcher;

public final class MediaTimelineTest {
  public static void main(String[] args) {
    eq(0, MediaTimeline.progress(300_000, -1, 1000, 1, 40_000));
    eq(0, MediaTimeline.progress(-1, 1000, 1000, 1, 40_000));
    eq(500, MediaTimeline.progress(300_000, 150_000, 0, 1, 9000));
    eq(500, MediaTimeline.progress(300_000, 150_000, 1000, 1, 900));
    eq(600, MediaTimeline.progress(300_000, 150_000, 1000, 2, 16_000));
    eq(400, MediaTimeline.progress(300_000, 150_000, 1000, -2, 16_000));
    eq(500, MediaTimeline.progress(300_000, 150_000, 1000, Float.NaN, 16_000));
    eq(500, MediaTimeline.progress(300_000, 150_000, 1000, Float.POSITIVE_INFINITY, 16_000));
    eq(0, MediaTimeline.progress(300_000, 1000, 1000, -1, 16_000));
    eq(1000, MediaTimeline.progress(300_000, 299_000, 1000, 1, 16_000));
    eq(500, MediaTimeline.progress(Long.MAX_VALUE, Long.MAX_VALUE / 2 + 1, 0, 1, 0));
    eq(201_000L, MediaTimeline.target(300_000, 670));
    eq(0L, MediaTimeline.target(300_000, -1));
    eq(300_000L, MediaTimeline.target(300_000, 1200));
    eq(Long.MAX_VALUE / 2, MediaTimeline.target(Long.MAX_VALUE, 500));
    eq(41_125L, MediaTimeline.relativeTarget(68_000, 29_125, 5_000, 2f, 6_000, 10_000));
    eq(19_125L, MediaTimeline.relativeTarget(68_000, 29_125, 0, 1f, 90_000, -10_000));
    eq(0L, MediaTimeline.relativeTarget(45_000, 1_000, 0, 0f, 0, -10_000));
    eq(45_000L, MediaTimeline.relativeTarget(45_000, 44_000, 0, 0f, 0, 10_000));
    eq(-1L, MediaTimeline.relativeTarget(45_000, -1, 0, 0f, 0, 10_000));
    eq(-1L, MediaTimeline.relativeTarget(-1, 1_000, 0, 0f, 0, 10_000));
    eq(11_000L, MediaTimeline.relativeTarget(45_000, 1_000, 10, Float.NaN, 100, 10_000));
    eq(Long.MAX_VALUE, MediaTimeline.relativeTarget(Long.MAX_VALUE, Long.MAX_VALUE - 5,
        0, 0f, 0, Long.MAX_VALUE));
    eq(0L, MediaTimeline.relativeTarget(Long.MAX_VALUE, Long.MAX_VALUE, 0, 0f, 0, Long.MIN_VALUE));
    eq("Song", MediaTimeline.firstLabel(" Song ", "Other"));
    eq("Episode", MediaTimeline.firstLabel(" ", " Episode "));
    eq("", MediaTimeline.firstLabel(null, "  "));
    System.out.println("Media timeline bounds, unknown position, clock skew and labels passed.");
  }

  private static void eq(Object expected, Object actual) {
    if (!expected.equals(actual)) throw new AssertionError(expected + " != " + actual);
  }
}
