package com.blockclover.combat.telemetry;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

final class CombatReportQueue {
   private static final int MAX_WAITING = 64;
   private final ArrayBlockingQueue<Runnable> waiting = new ArrayBlockingQueue<>(64);
   private final List<Future<?>> outstanding = new ArrayList<>();
   private long skipped;
   private final ThreadPoolExecutor worker = new ThreadPoolExecutor(
      1, 1, 0L, TimeUnit.MILLISECONDS, this.waiting, r -> Thread.ofPlatform().daemon().name("blockclover-combat-telemetry").unstarted(r)
   );

   synchronized void submit(int retention, Runnable task) {
      int limit = Math.clamp((long)retention, 1, 64);

      while (this.waiting.size() >= limit) {
         Runnable oldest = this.waiting.poll();
         if (oldest instanceof Future<?> future) {
            future.cancel(false);
            this.skipped++;
         }
      }

      this.outstanding.removeIf(Future::isDone);
      this.outstanding.add(this.worker.submit(task));
   }

   synchronized long takeSkippedCount() {
      long count = this.skipped;
      this.skipped = 0L;
      return count;
   }

   void awaitPending(long timeoutMs) {
      List<Future<?>> snapshot;
      synchronized (this) {
         snapshot = List.copyOf(this.outstanding);
      }

      long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(Math.max(100L, timeoutMs));

      for (Future<?> future : snapshot) {
         try {
            future.get(Math.max(0L, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
         } catch (ExecutionException | CancellationException var9) {
         } catch (TimeoutException var10) {
            return;
         } catch (InterruptedException var11) {
            Thread.currentThread().interrupt();
            return;
         }
      }
   }
}
