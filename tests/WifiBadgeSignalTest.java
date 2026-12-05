package dev.kotoba.launcher;
final class WifiBadgeSignalTest {
  public static void main(String[] args) {
    int[][] cases = {{Integer.MIN_VALUE,-1},{-127,-1},{0,-1},{-110,1},{-78,1},
        {-77,2},{-68,2},{-67,3},{-58,3},{-57,4},{-32,4}};
    for (int[] c : cases)
      if (WifiBadgeSignal.bars(c[0]) != c[1]) throw new AssertionError("Bad Wi-Fi level for " + c[0]);
    if (!WifiBadgeSignal.description(WifiBadgeSignal.SIGNAL_UNAVAILABLE)
            .equals("Wi-Fi connected, signal strength unavailable")
        || !WifiBadgeSignal.description(2).contains("2 of 4")) throw new AssertionError("Bad Wi-Fi description");
    if (!WifiBadgeSignal.description(WifiBadgeSignal.DISCONNECTED).equals("Wi-Fi not in use")
        || !WifiBadgeSignal.label(WifiBadgeSignal.DISCONNECTED).equals("未接続")
        || !WifiBadgeSignal.label(-1).equals("Wi-Fi")) throw new AssertionError("Offline state must be distinct");
    if (WifiBadgeSignal.activeConnection(false, false, false, false) != WifiBadgeSignal.UNKNOWN
        || WifiBadgeSignal.activeConnection(true, true, false, false) != WifiBadgeSignal.UNKNOWN
        || !WifiBadgeSignal.label(WifiBadgeSignal.UNKNOWN).equals("不明"))
      throw new AssertionError("Missing or obscured connection data must not imply disconnect");
    if (WifiBadgeSignal.activeConnection(true, false, false, false) != WifiBadgeSignal.DISCONNECTED
        || WifiBadgeSignal.activeConnection(true, true, true, false) != WifiBadgeSignal.DISCONNECTED)
      throw new AssertionError("No active connection or a known alternate transport must not appear connected");
    if (WifiBadgeSignal.activeConnection(true, true, true, true) != WifiBadgeSignal.SIGNAL_UNAVAILABLE
        || !WifiBadgeSignal.connected(WifiBadgeSignal.SIGNAL_UNAVAILABLE)
        || WifiBadgeSignal.connected(WifiBadgeSignal.UNKNOWN))
      throw new AssertionError("A connected network can have no signal measurement");
    System.out.println("Wi-Fi signal, confirmed non-use and unavailable states passed");
  }
}
