package dev.kotoba.launcher;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

final class IdleWorkerTest {
  public static void main(String[] args) throws Exception {
    ThreadPoolExecutor executor = IdleWorker.serial("test-idle-worker", 30);
    CountDownLatch release = new CountDownLatch(1);
    try {
      if (executor.getPoolSize() != 0) throw new AssertionError("Thread started eagerly");
      List<Integer> order = Collections.synchronizedList(new ArrayList<>());
      CountDownLatch started = new CountDownLatch(1);
      executor.execute(() -> {
        started.countDown();
        try {
          release.await();
          order.add(1);
        } catch (InterruptedException e) {
          Thread.currentThread().interrupt();
        }
      });
      if (!started.await(2, TimeUnit.SECONDS)) throw new AssertionError("Worker did not start");
      var second = executor.submit(() -> order.add(2));
      if (second.isDone()) throw new AssertionError("Serial work overlapped");
      release.countDown();
      second.get(2, TimeUnit.SECONDS);
      if (!order.equals(List.of(1, 2))) throw new AssertionError("Work out of order");
      long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
      while (executor.getPoolSize() != 0 && System.nanoTime() < deadline) Thread.sleep(5);
      if (executor.getPoolSize() != 0) throw new AssertionError("Idle worker kept its thread");
      if (executor.submit(() -> 3).get(2, TimeUnit.SECONDS) != 3)
        throw new AssertionError("Idle worker did not restart");
      System.out.println("idle worker lifecycle passed");
    } finally {
      release.countDown();
      executor.shutdownNow();
    }
  }
}
