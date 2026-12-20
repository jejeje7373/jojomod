package com.blockclover.quest.site;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.PriorityQueue;

public final class SiteReachRules {
   public static final int DEFAULT_MAX_EXPANDED = 1200;
   public static final int MAX_STEP_BUDGET = 64;
   public static final int MIN_STEP_BUDGET = 18;
   public static final double PLAYER_REACH_RANGE = 56.0;
   private static final int[][] CARDINAL = new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

   private SiteReachRules() {
   }

   public static int stepBudget(int fx, int fz, int tx, int tz) {
      int manhattan = Math.abs(fx - tx) + Math.abs(fz - tz);
      return Math.min(64, Math.max(18, (int)Math.ceil(manhattan * 1.6) + 10));
   }

   public static boolean reachableOnFoot(SiteReachRules.ColumnProbe probe, int fx, int fy, int fz, int tx, int ty, int tz, int maxSteps, int maxExpanded) {
      int sy = probe.standingY(fx, fy, fz);
      int gy = probe.standingY(tx, ty, tz);
      if (sy != Integer.MIN_VALUE && gy != Integer.MIN_VALUE) {
         if (fx == tx && fz == tz && Math.abs(sy - gy) <= 1) {
            return true;
         } else {
            int minSteps = heuristic(fx, sy, fz, tx, gy, tz);
            if (minSteps > maxSteps) {
               return false;
            } else {
               PriorityQueue<SiteReachRules.Node> open = new PriorityQueue<>(
                  Comparator.comparingInt(SiteReachRules.Node::f).thenComparingInt(SiteReachRules.Node::g)
               );
               Map<Long, Integer> bestG = new HashMap<>();
               long startKey = pack(fx, sy, fz);
               bestG.put(startKey, 0);
               open.add(new SiteReachRules.Node(fx, sy, fz, 0, minSteps));
               int expanded = 0;

               while (!open.isEmpty() && expanded < maxExpanded) {
                  SiteReachRules.Node cur = open.poll();
                  long curKey = pack(cur.x, cur.y, cur.z);
                  Integer recorded = bestG.get(curKey);
                  if (recorded != null && cur.g <= recorded) {
                     expanded++;

                     for (int[] d : CARDINAL) {
                        int nx = cur.x + d[0];
                        int nz = cur.z + d[1];
                        int ny = probe.standingY(nx, cur.y, nz);
                        if (ny != Integer.MIN_VALUE && Math.abs(ny - cur.y) <= 1 && (ny <= cur.y || probe.clearStepHeadroom(cur.x, cur.y, cur.z))) {
                           int ng = cur.g + 1;
                           if (ng <= maxSteps) {
                              if (nx == tx && nz == tz && Math.abs(ny - gy) <= 1) {
                                 return true;
                              }

                              int h = heuristic(nx, ny, nz, tx, gy, tz);
                              if (ng + h <= maxSteps) {
                                 long nextKey = pack(nx, ny, nz);
                                 Integer prev = bestG.get(nextKey);
                                 if (prev == null || ng < prev) {
                                    bestG.put(nextKey, ng);
                                    open.add(new SiteReachRules.Node(nx, ny, nz, ng, ng + h));
                                 }
                              }
                           }
                        }
                     }
                  }
               }

               return false;
            }
         }
      } else {
         return false;
      }
   }

   private static int heuristic(int x, int y, int z, int tx, int ty, int tz) {
      return Math.max(Math.abs(x - tx) + Math.abs(z - tz), Math.abs(y - ty));
   }

   private static long pack(int x, int y, int z) {
      return (long)(x & 67108863) << 38 | (long)(z & 67108863) << 12 | y & 4095L;
   }

   @FunctionalInterface
   public interface ColumnProbe {
      int standingY(int var1, int var2, int var3);

      default boolean clearStepHeadroom(int fromX, int fromY, int fromZ) {
         return true;
      }
   }

   private record Node(int x, int y, int z, int g, int f) {
   }
}
