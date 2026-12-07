package dev.kotoba.launcher;

import java.util.Arrays;
import java.util.HashSet;

public final class HapticPatternTest {
  public static void main(String[] args) {
    HashSet<String> rhythms = new HashSet<>();
    for (HapticPattern pattern : HapticPattern.values()) {
      long[] times = pattern.timings();
      check(times[0] == 0 && times.length % 2 == 0, "Start immediately and end on a pulse");
      long duration = 0;
      for (int i = 0; i < times.length; i++) {
        check(i == 0 || times[i] >= 15, "Basic motors need perceptible pulses");
        duration += times[i];
      }
      check(duration <= 100, "One short cue");
      check(rhythms.add(Arrays.toString(times)), "Distinct timing rhythm");
      long[] soft = pattern.timings(0), strong = pattern.timings(2);
      check(Arrays.equals(times, pattern.timings(1)), "Balanced fallback unchanged");
      long strongTotal = 0, oldStrongTotal = 0;
      for (int i = 0; i < times.length; i++) {
        if (i % 2 == 0) {
          check(soft[i] == times[i] && strong[i] == times[i], "Strength preserves rhythm gaps");
          oldStrongTotal += times[i];
        } else {
          check(soft[i] == Math.max(16, Math.round(times[i] * .80)), "Soft fallback unchanged");
          long oldStrong = Math.min(42, Math.round(times[i] * 1.20));
          oldStrongTotal += oldStrong;
          check(oldStrong <= strong[i] && strong[i] <= 42,
              "Strong basic-motor pulse is no weaker and stays capped");
        }
        strongTotal += strong[i];
      }
      check(oldStrongTotal < strongTotal && strongTotal <= 100, "Strong timing-only cue increases but stays short");
      HapticPattern.Envelope standard = pattern.envelope(1);
      HapticPattern.Envelope quiet = pattern.envelope(0), loud = pattern.envelope(2);
      check(Arrays.equals(quiet.timings, standard.timings)
          && Arrays.equals(loud.timings, standard.timings), "Amplitude changes preserve timing");
      for (int i = 0; i < times.length / 2; i++) {
        int j = 4 * i;
        check(standard.timings[j] == times[i * 2] && standard.amplitudes[j] == 0,
            "Silent rhythm gap retained");
        check(standard.timings[j + 1] + standard.timings[j + 2] + standard.timings[j + 3]
            == times[i * 2 + 1], "Envelope pulses preserve original duration");
        int peak = standard.amplitudes[j + 2];
        check(0 < standard.amplitudes[j + 3] && standard.amplitudes[j + 3] < standard.amplitudes[j + 1]
            && standard.amplitudes[j + 1] < peak, "Attack, accent, release");
        check(quiet.amplitudes[j + 2] == Math.round(peak * .72), "Soft peak unchanged");
        int oldStrong = (int) Math.min(255, Math.round(peak * 1.14));
        check(peak < loud.amplitudes[j + 2] && oldStrong <= loud.amplitudes[j + 2]
            && loud.amplitudes[j + 2] <= 255, "Higher strong peak unless it was already capped");
        if (oldStrong < 255)
          check(oldStrong < loud.amplitudes[j + 2], "Uncapped strong peak increases");
      }
      times[0] = 100;
      check(pattern.timings()[0] == 0, "Timing cannot be mutated by a caller");
    }
    check(HapticPattern.cue("unknown") == null && HapticPattern.cue(null) == null, "No stray cues");
    check(HapticPattern.cue("select") == HapticPattern.TAP, "Tap alias");
    check(HapticPattern.cue("complete") == HapticPattern.CONFIRM, "Confirm alias");
    check(HapticPattern.priority("complete") > HapticPattern.priority("select"), "Result priority");
    check(HapticPattern.CONFIRM.envelope(1).amplitudes[6]
            > HapticPattern.CONFIRM.envelope(1).amplitudes[2],
        "Confirmation ends with a heavier accent");
    check(HapticPattern.UNAVAILABLE.envelope(1).amplitudes[2]
            > HapticPattern.UNAVAILABLE.envelope(1).amplitudes[6],
        "Unavailable starts with a heavier accent");
    HapticPattern.Throttle gate = new HapticPattern.Throttle();
    check(gate.allows(HapticPattern.TAP, 0), "First event at time zero");
    gate.record(HapticPattern.TAP, 0);
    check(!gate.allows(HapticPattern.TAP, 20), "Repeated tap suppressed");
    check(gate.allows(HapticPattern.CONFIRM, 20), "Result supersedes tap");
    gate.record(HapticPattern.CONFIRM, 20);
    check(!gate.allows(HapticPattern.NAVIGATE, 45), "Navigation respects global gap");
    check(gate.allows(HapticPattern.NAVIGATE, 58), "Global boundary is inclusive");
    check(!gate.allows(HapticPattern.CONFIRM, 169), "Result cadence stays distinct");
    check(gate.allows(HapticPattern.CONFIRM, 170), "Cue cadence boundary");
    check(gate.allows(HapticPattern.TAP, 0), "Monotonic rollback does not stick");
    gate.record(HapticPattern.PREVIEW, 300);
    gate.reset();
    check(gate.allows(HapticPattern.TAP, 301), "Cancel resets cadence");
    System.out.println("HapticPatternTest passed");
  }

  private static void check(boolean pass, String note) {
    if (!pass) throw new AssertionError(note);
  }
}
