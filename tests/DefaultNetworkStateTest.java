package dev.kotoba.launcher;

final class DefaultNetworkStateTest {
  public static void main(String[] args) {
    DefaultNetworkState<String> state = new DefaultNetworkState<>();
    if (state.canAttempt(() -> null)) throw new AssertionError("unknown and offline");
    if (!state.canAttempt(() -> "wifi")) throw new AssertionError("unknown and online");
    state.available("wifi");
    if (!state.canAttempt(() -> "wifi")) throw new AssertionError("arrival");
    if (state.canAttempt(() -> null)) throw new AssertionError("available but blocked");
    state.available("mobile");
    state.lost("wifi");
    if (!state.canAttempt(() -> "mobile"))
      throw new AssertionError("obsolete loss hid the new default");
    state.lost("mobile");
    for (int minute = 0; minute < 60; minute++) {
      if (state.canAttempt(() -> {
        throw new AssertionError("queried Android after confirmed loss");
      })) throw new AssertionError("offline interval " + minute);
    }
    state.available("wifi");
    if (!state.canAttempt(() -> "wifi")) throw new AssertionError("reconnection");
    state.reset();
    if (!state.canAttempt(() -> "new subscription")) throw new AssertionError("resume query");
    System.out.println("Default network: zero snapshots over 60 checks after a confirmed loss");
  }
}
