package com.blockclover.bench;

import java.util.Arrays;

public final class FrameTimeRules {
   private FrameTimeRules() {
   }

   public static FrameTimeRules.Summary summarize(long[] frameNanos, int count) {
      if (count <= 0) {
         return FrameTimeRules.Summary.EMPTY;
      } else if (count > frameNanos.length) {
         throw new IllegalArgumentException("count " + count + " is larger than the array (" + frameNanos.length + ")");
      } else {
         long[] sorted = Arrays.copyOf(frameNanos, count);
         Arrays.sort(sorted);
         long total = 0L;

         for (long nanos : sorted) {
            total += nanos;
         }

         double seconds = total / 1.0E9;
         int slow = slowestOnePercentCount(count);
         long slowTotal = 0L;

         for (int i = count - slow; i < count; i++) {
            slowTotal += sorted[i];
         }

         return new FrameTimeRules.Summary(
            count,
            seconds,
            total > 0L ? count / seconds : 0.0,
            total / 1000000.0 / count,
            median(sorted, count) / 1000000.0,
            percentile(sorted, count, 99.0) / 1000000.0,
            slowTotal > 0L ? slow / (slowTotal / 1.0E9) : 0.0,
            sorted[0] / 1000000.0,
            sorted[count - 1] / 1000000.0
         );
      }
   }

   public static int slowestOnePercentCount(int count) {
      return Math.max(1, (count + 99) / 100);
   }

   public static long percentile(long[] sorted, int count, double percent) {
      if (count <= 0) {
         throw new IllegalArgumentException("percentile of no values");
      } else {
         int rank = (int)Math.ceil(percent * count / 100.0 - 1.0E-9);
         return sorted[Math.min(count, Math.max(1, rank)) - 1];
      }
   }

   public static double median(long[] sorted, int count) {
      if (count <= 0) {
         throw new IllegalArgumentException("median of no values");
      } else {
         int middle = count / 2;
         return count % 2 == 1 ? sorted[middle] : (sorted[middle - 1] + sorted[middle]) / 2.0;
      }
   }

   public static FrameTimeRules.Spread spread(double... values) {
      if (values.length == 0) {
         return FrameTimeRules.Spread.EMPTY;
      } else {
         double[] sorted = (double[])values.clone();
         Arrays.sort(sorted);
         int middle = sorted.length / 2;
         double median = sorted.length % 2 == 1 ? sorted[middle] : (sorted[middle - 1] + sorted[middle]) / 2.0;
         double min = sorted[0];
         double max = sorted[sorted.length - 1];
         return new FrameTimeRules.Spread(median, min, max, median != 0.0 ? (max - min) / Math.abs(median) * 100.0 : 0.0);
      }
   }

   public record Spread(double median, double min, double max, double spreadPercent) {
      public static final FrameTimeRules.Spread EMPTY = new FrameTimeRules.Spread(0.0, 0.0, 0.0, 0.0);
   }

   public record Summary(int frames, double seconds, double avgFps, double avgMs, double medianMs, double p99Ms, double low1Fps, double minMs, double maxMs) {
      public static final FrameTimeRules.Summary EMPTY = new FrameTimeRules.Summary(0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
   }
}
