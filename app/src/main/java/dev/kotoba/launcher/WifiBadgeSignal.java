package dev.kotoba.launcher;

final class WifiBadgeSignal {
  static final int UNKNOWN = -3;
  static final int DISCONNECTED = -2;
  static final int SIGNAL_UNAVAILABLE = -1;
  private WifiBadgeSignal() {}

  /** Four visible steps; -1 means Android hasn't supplied a usable measurement. */
  static int bars(int dbm) {
    if (dbm <= -127 || dbm >= 0) return SIGNAL_UNAVAILABLE;
    if (dbm >= -57) return 4;
    if (dbm >= -67) return 3;
    if (dbm >= -77) return 2;
    return 1;
  }

  static int activeConnection(boolean managerAvailable, boolean activeNetwork,
      boolean capabilitiesKnown, boolean wifiTransport) {
    if (!managerAvailable) return UNKNOWN;
    if (!activeNetwork) return DISCONNECTED;
    if (!capabilitiesKnown) return UNKNOWN;
    return wifiTransport ? SIGNAL_UNAVAILABLE : DISCONNECTED;
  }

  static boolean connected(int bars) { return bars >= SIGNAL_UNAVAILABLE; }

  static String label(int bars) {
    if (bars == UNKNOWN) return "不明";
    return bars == DISCONNECTED ? "未接続" : "Wi-Fi";
  }

  static String description(int bars) {
    if (bars == UNKNOWN) return "Wi-Fi status unavailable";
    if (bars == DISCONNECTED) return "Wi-Fi not in use";
    return bars == SIGNAL_UNAVAILABLE ? "Wi-Fi connected, signal strength unavailable"
        : "Wi-Fi connected, " + bars + " of 4 signal bars";
  }
}
