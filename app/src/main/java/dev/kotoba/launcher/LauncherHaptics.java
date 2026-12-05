package dev.kotoba.launcher;

import android.content.Context;
import android.media.AudioAttributes;
import android.os.Build;
import android.os.SystemClock;
import android.os.VibrationAttributes;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import java.util.Arrays;

/** App-owned vibration requests. No system setting changes or interruption-policy bypass. */
final class LauncherHaptics {
  private final Context context;
  private final HapticPattern.Throttle throttle = new HapticPattern.Throttle();
  private final VibrationEffect[][] effects = new VibrationEffect[3][HapticPattern.values().length];
  private Vibrator vibrator;
  private boolean checked, amplitudeControl;

  LauncherHaptics(Context context) {
    Context app = context.getApplicationContext();
    this.context = app == null ? context : app;
  }

  static int priority(String cue) { return HapticPattern.priority(cue); }

  /** True when a supported cue is requested or quietly throttled, not proof of physical output. */
  boolean play(String cue) { return play(cue, 1); }

  boolean play(String cue, int strength) {
    HapticPattern pattern = HapticPattern.cue(cue);
    if (pattern == null) return false;
    try {
      Vibrator motor = motor();
      if (motor == null) return false;
      long now = SystemClock.uptimeMillis();
      if (!throttle.allows(pattern, now)) return true;
      int level = HapticPattern.strength(strength);
      int index = pattern.ordinal();
      VibrationEffect effect = effects[level][index];
      if (effect == null) {
        effect = effectFor(pattern, level);
        effects[level][index] = effect;
      }
      try {
        request(motor, effect);
      } catch (IllegalArgumentException | UnsupportedOperationException unsupportedEnvelope) {
        if (!amplitudeControl) return false;
        // Some devices report support yet reject an amplitude waveform. Keep the same rhythm.
        amplitudeControl = false;
        for (VibrationEffect[] slot : effects) Arrays.fill(slot, null);
        effect = effectFor(pattern, level);
        effects[level][index] = effect;
        request(motor, effect);
      }
      throttle.record(pattern, now);
      return true;
    } catch (RuntimeException noVibration) {
      // No permission, motor/service missing, or vibration declined by the device.
      return false;
    }
  }

  private VibrationEffect effectFor(HapticPattern pattern, int strength) {
    if (amplitudeControl) {
      HapticPattern.Envelope shape = pattern.envelope(strength);
      return VibrationEffect.createWaveform(shape.timings, shape.amplitudes, -1);
    }
    return VibrationEffect.createWaveform(pattern.timings(strength), -1); // Never repeats.
  }

  private static void request(Vibrator motor, VibrationEffect effect) {
    if (Build.VERSION.SDK_INT >= 33) ModernVibration.play(motor, effect);
    else motor.vibrate(effect, LegacyVibration.TOUCH);
  }

  void cancel() {
    if (vibrator != null) {
      try { vibrator.cancel(); }
      catch (RuntimeException unavailable) { /* No vibration to cancel. */ }
    }
    throttle.reset();
  }

  private Vibrator motor() {
    if (checked) return vibrator;
    Vibrator candidate = null;
    if (Build.VERSION.SDK_INT >= 31) {
      VibratorManager manager = context.getSystemService(VibratorManager.class);
      if (manager != null) candidate = manager.getDefaultVibrator();
    }
    if (candidate == null) candidate = context.getSystemService(Vibrator.class);
    vibrator = candidate != null && candidate.hasVibrator() ? candidate : null;
    if (vibrator != null) {
      try { amplitudeControl = vibrator.hasAmplitudeControl(); }
      catch (RuntimeException unknownCapability) { amplitudeControl = false; }
    }
    checked = true;
    return vibrator;
  }

  private static final class ModernVibration {
    private static final VibrationAttributes TOUCH =
        new VibrationAttributes.Builder().setUsage(VibrationAttributes.USAGE_TOUCH).build();

    static void play(Vibrator motor, VibrationEffect effect) { motor.vibrate(effect, TOUCH); }
  }

  private static final class LegacyVibration {
    private static final AudioAttributes TOUCH = new AudioAttributes.Builder()
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build();
  }
}
