package com.blockclover.combat.clash;

import java.util.Arrays;
import java.util.BitSet;
import java.util.Comparator;

final class ClashBroadphase {
   static final int MIN_INDEXED = 12;

   private ClashBroadphase() {
   }

   static void visit(int size, ClashBroadphase.Bounds[] bounds, ClashBroadphase.Pair pair) {
      if (bounds == null) {
         for (int i = 0; i < size; i++) {
            for (int j = i + 1; j < size; j++) {
               pair.visit(i, j);
            }
         }
      } else {
         ClashBroadphase.Bounds[] sorted = new ClashBroadphase.Bounds[size];
         int count = 0;
         double[] lows = new double[]{Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY};
         double[] highs = new double[]{Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY};
         double[] sharedLow = (double[])highs.clone();
         double[] sharedHigh = (double[])lows.clone();
         boolean allOverlap = true;

         for (ClashBroadphase.Bounds box : bounds) {
            if (box != null) {
               sorted[count++] = box;

               for (int axis = 0; axis < 3; axis++) {
                  lows[axis] = Math.min(lows[axis], box.low(axis));
                  highs[axis] = Math.max(highs[axis], box.high(axis));
                  if (allOverlap) {
                     sharedLow[axis] = Math.max(sharedLow[axis], box.low(axis));
                     sharedHigh[axis] = Math.min(sharedHigh[axis], box.high(axis));
                     if (sharedLow[axis] > sharedHigh[axis]) {
                        allOverlap = false;
                     }
                  }
               }
            }
         }

         if (count >= 2) {
            if (allOverlap) {
               for (int i = 0; i < count; i++) {
                  for (int j = i + 1; j < count; j++) {
                     pair.visit(sorted[i].index, sorted[j].index);
                  }
               }
            } else {
               int widest = 0;

               for (int axisx = 1; axisx < 3; axisx++) {
                  if (highs[axisx] - lows[axisx] > highs[widest] - lows[widest]) {
                     widest = axisx;
                  }
               }

               int axisxx = widest;
               Arrays.sort(sorted, 0, count, Comparator.comparingDouble(b -> b.low(widest)));
               double[] prefixMax = new double[count];
               double max = Double.NEGATIVE_INFINITY;

               for (int i = 0; i < count; i++) {
                  max = Math.max(max, sorted[i].high(axisxx));
                  prefixMax[i] = max;
               }

               BitSet neighbors = new BitSet(size);

               for (ClashBroadphase.Bounds boxx : bounds) {
                  if (boxx != null) {
                     int first = firstPossible(prefixMax, boxx.low(axisxx));
                     double high = boxx.high(axisxx);

                     for (int j = first; j < count && sorted[j].low(axisxx) <= high; j++) {
                        ClashBroadphase.Bounds other = sorted[j];
                        if (other.index > boxx.index && boxx.overlaps(other)) {
                           neighbors.set(other.index);
                        }
                     }

                     for (int jx = neighbors.nextSetBit(boxx.index + 1); jx >= 0; jx = neighbors.nextSetBit(jx + 1)) {
                        pair.visit(boxx.index, jx);
                     }

                     neighbors.clear();
                  }
               }
            }
         }
      }
   }

   private static int firstPossible(double[] prefixMax, double low) {
      int lo = 0;
      int hi = prefixMax.length;

      while (lo < hi) {
         int mid = lo + hi >>> 1;
         if (prefixMax[mid] < low) {
            lo = mid + 1;
         } else {
            hi = mid;
         }
      }

      return lo;
   }

   record Bounds(int index, double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
      static ClashBroadphase.Bounds swept(int index, double ax, double ay, double az, double bx, double by, double bz, double radius, double unionReach) {
         double pad = Math.max(radius, unionReach * 0.5) + 1.0E-6;
         return new ClashBroadphase.Bounds(
            index,
            Math.min(ax, bx) - pad,
            Math.min(ay, by) - pad,
            Math.min(az, bz) - pad,
            Math.max(ax, bx) + pad,
            Math.max(ay, by) + pad,
            Math.max(az, bz) + pad
         );
      }

      boolean overlaps(ClashBroadphase.Bounds b) {
         return this.minX <= b.maxX && b.minX <= this.maxX && this.minY <= b.maxY && b.minY <= this.maxY && this.minZ <= b.maxZ && b.minZ <= this.maxZ;
      }

      double low(int axis) {
         return switch (axis) {
            case 0 -> this.minX;
            case 1 -> this.minY;
            default -> this.minZ;
         };
      }

      double high(int axis) {
         return switch (axis) {
            case 0 -> this.maxX;
            case 1 -> this.maxY;
            default -> this.maxZ;
         };
      }
   }

   interface Pair {
      void visit(int var1, int var2);
   }
}
