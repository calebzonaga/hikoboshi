package dev.kotoba.launcher;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public final class CatalogScanGateTest {
  private static void check(boolean success, String msg) {
    if (!success) throw new AssertionError(msg);
  }

  public static void main(String[] args) throws Exception {
    CatalogScanGate gate = new CatalogScanGate();
    List<Integer> catalog = new ArrayList<>();
    for (int i = 0; i < 500; i++) catalog.add(i);
    int first = gate.advance();
    CountDownLatch reached = new CountDownLatch(1), resume = new CountDownLatch(1);
    AtomicInteger calls = new AtomicInteger(), completed = new AtomicInteger(-1);
    Thread worker = new Thread(() -> {
      boolean ok = gate.visit(first, catalog, entry -> {
        if (calls.incrementAndGet() != 17) return;
        reached.countDown();
        try {
          if (!resume.await(5, TimeUnit.SECONDS)) throw new AssertionError("Main thread stalled");
        } catch (InterruptedException interrupted) {
          throw new AssertionError(interrupted);
        }
      });
      completed.set(ok ? 1 : 0);
    });
    worker.start();
    check(reached.await(5, TimeUnit.SECONDS), "Worker never localized the first entries");
    int second = gate.advance();
    resume.countDown();
    worker.join(5000);
    check(completed.get() == 0 && calls.get() == 17, "Superseded scan finishes another entry");
    check(!gate.isCurrent(first) && gate.isCurrent(second), "Wrong publish generation");
    List<Integer> localized = new ArrayList<>();
    check(gate.visit(second, catalog, localized::add), "Fresh scan was stopped");
    check(catalog.equals(localized), "Fresh scan order/content changed");
    check(!gate.visit(first, List.<Integer>of(), localized::add), "Stale empty scan accepted");
    Thread.currentThread().interrupt();
    try {
      check(!gate.visit(second, catalog, localized::add), "Interrupted scan accepted");
      check(localized.size() == catalog.size(), "Interrupted scan did work");
    } finally {
      Thread.interrupted();
    }
    int third = gate.advance();
    check(!gate.visit(third, List.of(1), last -> gate.advance()), "Stale final row accepted");
    System.out.println("Catalog scan gate: stale 500-entry scan stops after 17 localizations; fresh scan preserves all 500");
  }
}
