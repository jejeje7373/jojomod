package com.blockclover.bench;

import java.util.Arrays;

public final class ClientPacingRules {
   private ClientPacingRules() {
   }

   public static ClientPacingRules.Distribution summarize(long[] nanos, int count) {
      if (count <= 0) {
         return ClientPacingRules.Distribution.EMPTY;
      } else if (count > nanos.length) {
         throw new IllegalArgumentException("count " + count + " exceeds array length " + nanos.length);
      } else {
         long[] sorted = Arrays.copyOf(nanos, count);
         Arrays.sort(sorted);
         long total = 0L;

         for (long v : sorted) {
            total += v;
         }

         double seconds = total / 1.0E9;
         return new ClientPacingRules.Distribution(
            count,
            seconds,
            total / 1000000.0 / count,
            FrameTimeRules.median(sorted, count) / 1000000.0,
            FrameTimeRules.percentile(sorted, count, 95.0) / 1000000.0,
            FrameTimeRules.percentile(sorted, count, 99.0) / 1000000.0,
            FrameTimeRules.percentile(sorted, count, 99.9) / 1000000.0,
            sorted[0] / 1000000.0,
            sorted[count - 1] / 1000000.0
         );
      }
   }

   public static double hitchThresholdMs(int targetFps) {
      return targetFps <= 0 ? 12.5 : 1000.0 / targetFps * 1.5;
   }

   public static int countOverMs(long[] nanos, int count, double thresholdMs) {
      if (count <= 0) {
         return 0;
      } else {
         long thresholdNs = Math.round(thresholdMs * 1000000.0);
         int hits = 0;

         for (int i = 0; i < count; i++) {
            if (nanos[i] > thresholdNs) {
               hits++;
            }
         }

         return hits;
      }
   }

   public record Distribution(int count, double totalSeconds, double avgMs, double p50Ms, double p95Ms, double p99Ms, double p999Ms, double minMs, double maxMs) {
      public static final ClientPacingRules.Distribution EMPTY = new ClientPacingRules.Distribution(0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);

      public double avgFps() {
         return this.totalSeconds > 0.0 ? this.count / this.totalSeconds : 0.0;
      }
   }
}
