package dev.kotoba.launcher;

import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Serial work without a permanently resident thread for each optional subsystem. */
final class IdleWorker {
  private IdleWorker() {}

  static ThreadPoolExecutor serial(String name) {
    return serial(name, 10_000L);
  }

  static ThreadPoolExecutor serial(String name, long keepAliveMs) {
    ThreadPoolExecutor worker = new ThreadPoolExecutor(1, 1, keepAliveMs,
        TimeUnit.MILLISECONDS, new LinkedBlockingQueue<>(), work -> new Thread(work, name));
    worker.allowCoreThreadTimeOut(true);
    return worker;
  }
}
