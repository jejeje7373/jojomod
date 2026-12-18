package com.blockclover.client.bench;

import com.blockclover.BlockClover;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;
import jdk.jfr.Recording;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

final class BenchJfr {
   private static final boolean ENABLED = "true".equalsIgnoreCase(System.getProperty("blockclover.benchJfr", ""))
      || "true".equalsIgnoreCase(System.getenv("CLOVER_BENCH_JFR"));
   @Nullable
   private static Recording recording;
   private static boolean failed;

   private BenchJfr() {
   }

   static boolean enabled() {
      return ENABLED && !failed;
   }

   static void start() {
      if (enabled()) {
         try {
            stopQuietly();
            Recording next = new Recording();
            next.setName("blockclover-bench");
            next.enable("jdk.ExecutionSample").withPeriod(Duration.ofMillis(1L));
            next.enable("jdk.NativeMethodSample").withPeriod(Duration.ofMillis(1L));
            next.enable("jdk.ObjectAllocationSample").with("throttle", "1000/s");
            next.enable("jdk.ThreadPark").withThreshold(Duration.ofNanos(50000L)).withStackTrace();
            next.enable("jdk.JavaMonitorEnter").withThreshold(Duration.ofNanos(50000L)).withStackTrace();
            next.enable("jdk.GarbageCollection");
            next.enable("jdk.CPULoad").withPeriod(Duration.ofSeconds(1L));
            next.setToDisk(true);
            next.start();
            recording = next;
         } catch (Throwable var1) {
            failed = true;
            BlockClover.LOGGER.error("Bench: Java Flight Recorder could not start; samples run without it", var1);
         }
      }
   }

   static void finish(String name) {
      Recording done = recording;
      recording = null;
      if (done != null) {
         try {
            done.stop();
         } catch (Throwable var3) {
            BlockClover.LOGGER.error("Bench: could not stop the flight recording", var3);
            done.close();
            return;
         }

         Path file = Minecraft.getInstance()
            .gameDirectory
            .toPath()
            .resolve("clover-bench")
            .resolve("jfr")
            .resolve(name.replaceAll("[^A-Za-z0-9_@.-]", "_").toLowerCase(Locale.ROOT) + ".jfr");
         Util.ioPool().execute(() -> {
            try {
               Files.createDirectories(file.getParent());
               done.dump(file);
               BlockClover.LOGGER.info("Bench: flight recording written to {}", file);
            } catch (Throwable var6) {
               BlockClover.LOGGER.error("Bench: could not write {}", file, var6);
            } finally {
               done.close();
            }
         });
      }
   }

   private static void stopQuietly() {
      if (recording != null) {
         try {
            recording.close();
         } catch (Throwable var1) {
         }

         recording = null;
      }
   }
}
