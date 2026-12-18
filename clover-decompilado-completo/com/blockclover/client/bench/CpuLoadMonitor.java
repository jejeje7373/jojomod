package com.blockclover.client.bench;

import com.sun.management.OperatingSystemMXBean;
import java.lang.management.ManagementFactory;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

final class CpuLoadMonitor implements AutoCloseable {
   private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(task -> {
      Thread thread = new Thread(task, "Block Clover bench CPU load");
      thread.setDaemon(true);
      return thread;
   });
   private volatile boolean counting;
   private double systemSum;
   private double processSum;
   private int samples;

   CpuLoadMonitor() {
      this.executor.scheduleAtFixedRate(this::read, 0L, 1L, TimeUnit.SECONDS);
   }

   void startCounting() {
      this.counting = true;
   }

   private void read() {
      if (ManagementFactory.getOperatingSystemMXBean() instanceof OperatingSystemMXBean os) {
         double var9 = os.getCpuLoad();
         double process = os.getProcessCpuLoad();
         if (this.counting && var9 >= 0.0 && process >= 0.0) {
            synchronized (this) {
               this.systemSum += var9;
               this.processSum += process;
               this.samples++;
            }
         }
      }
   }

   synchronized double systemLoad() {
      return this.samples > 0 ? this.systemSum / this.samples : -1.0;
   }

   synchronized double processLoad() {
      return this.samples > 0 ? this.processSum / this.samples : -1.0;
   }

   @Override
   public void close() {
      this.counting = false;
      this.executor.shutdownNow();
   }
}
