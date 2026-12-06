package dev.kotoba.launcher;

import java.util.Arrays;

public final class LivePcmScopeTest {
  public static void main(String[] args) {
    int points = LivePcmScope.POINTS;
    short[] mono = new short[points * 4];
    require(LivePcmScope.frame(mono, mono.length, 1) == null, "silence isn't a synthetic wave");
    Arrays.fill(mono, (short) 7);
    require(LivePcmScope.frame(mono, mono.length, 1) == null, "tiny quantization noise stays hidden");
    mono[0] = -32768;
    mono[4] = 32767;
    float[] signed = LivePcmScope.frame(mono, mono.length, 1);
    require(signed.length == points && signed[0] == -1f
        && signed[1] == (32767f / 32768f), "signed extrema are normalized, not invented");
    require(LivePcmScope.frame(mono, points - 1, 1) == null, "do not pad missing data");
    short[] stereo = new short[points * 2 + 1];
    for (int i = 0; i < points; i++) {
      stereo[2 * i] = -1024;
      stereo[2 * i + 1] = 2048;
    }
    stereo[stereo.length - 1] = 32767;
    float[] pair = LivePcmScope.frame(stereo, stereo.length, 2);
    require(pair[0] == .0625f && pair[points - 1] == .0625f, "use a genuine channel peak; ignore trailing partial frame");
    stereo[1] = 0;
    float[] newer = LivePcmScope.frame(stereo, stereo.length, 2);
    require(newer[0] == -.03125f && pair[0] == .0625f, "posted frames don't reuse mutable arrays");
    require(LivePcmScope.silentFor(9, 10) == 0
        && LivePcmScope.silentFor(3_999, 1_000) == 2_999
        && LivePcmScope.silentFor(4_400, 1_000) == LivePcmScope.RELEASE_SILENCE_MS,
        "silence deadline is bounded and monotonic");
    require(1_000f / LivePcmScope.SAMPLE_PERIOD_MS >= 12
        && 1_000f / LivePcmScope.SAMPLE_PERIOD_MS <= 18, "bounded sampling cadence");
    byte[] bytes = new byte[points * 3];
    require(LivePcmScope.frameFromUnsignedBytes(bytes) == null, "flat uninitialized capture isn't a wave");
    Arrays.fill(bytes, (byte) 128);
    require(LivePcmScope.frameFromUnsignedBytes(bytes) == null, "unsigned PCM silence is 128");
    bytes[0] = (byte) 129;
    require(LivePcmScope.frameFromUnsignedBytes(bytes) == null, "ignore one-bit unsigned noise");
    bytes[1] = (byte) 0;
    bytes[4] = (byte) 255;
    float[] visualizer = LivePcmScope.frameFromUnsignedBytes(bytes);
    require(visualizer != null && visualizer[0] == -1f && visualizer[1] == 127f / 128f,
        "preserve genuine signed peaks from the owned MP3 session");
    bytes[1] = (byte) 128;
    require(visualizer[0] == -1f, "queued frames do not hold the native byte buffer");
    require(LivePcmScope.frameFromUnsignedBytes(new byte[points - 1]) == null, "reject short data");
    require(!LivePcmScope.quietDeadlineReached(6_999, 0, false)
        && LivePcmScope.quietDeadlineReached(7_000, 0, false)
        && LivePcmScope.quietDeadlineReached(3_400, 0, true), "bounded extra startup grace");
    System.out.println("Live PCM scope: bounded external and local PCM, silence detection, signed peaks, and 15 Hz cadence passed.");
  }

  private static void require(boolean value, String detail) {
    if (!value) throw new AssertionError(detail);
  }
}
