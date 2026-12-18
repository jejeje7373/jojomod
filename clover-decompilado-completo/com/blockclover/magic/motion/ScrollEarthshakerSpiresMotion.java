package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveMotion;

public final class ScrollEarthshakerSpiresMotion implements CloverMoveMotion {
   static final double NEAR = 1.0;
   static final double SECTION = 2.0;
   static final double FAR = 15.0;
   static final int COUNT = 7;
   static final int WARN = 12;
   static final int STEP = 2;
   static final int STAND = 40;
   static final double CLIMB = 1.0;
   static final double DROP = 3.0;
   static final double REACH = 0.24;
   static final double DECAL_Y = 0.011;
   static final double TELL_Y = 0.016;
   private static final int[] TELL_T = new int[]{0, 1, 2, 3, 4, 6, 8, 9, 10, 11, 12};
   private static final int[][] FLIGHTS = new int[][]{{1, 1}, {3, 1}, {6, 1}};
   private static final int FLY = 17;

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context c) {
      double tick = c.start() + t;

      return switch (fn) {
         case "heading" -> heading(c);
         case "spire" -> {
            int k = (int)c.params().num("k", 0.0);
            yield tick < eruptTick(k, c) ? null : foot(k, c);
         }
         case "rift" -> lift(foot((int)c.params().num("k", 0.0), c), 0.011);
         case "tell" -> {
            int sec = tellSection(c);
            double e = eruptTick(sec, c);
            yield !(tick < e - 12.0) && !(tick >= e + 1.0) ? lift(foot(sec, c), 0.016) : null;
         }
         case "front" -> {
            int newest = -1;

            for (int k = 0; k < 7; k++) {
               if (tick >= eruptTick(k, c)) {
                  newest = k;
               }
            }

            yield newest < 0 ? null : foot(newest, c);
         }
         case "fallen" -> {
            int newest = -1;

            for (int k = 0; k < 7; k++) {
               if (tick >= eruptTick(k, c) + 40.0) {
                  newest = k;
               }
            }

            yield newest < 0 ? null : foot(newest, c);
         }
         case "head" -> {
            double l = crackFront(tick, c);
            if (!(tick < strikeTick(c)) && !(l >= 15.0)) {
               double[] hs = heights(c);
               int k = Math.min(6, (int)Math.floor((l - 1.0) / 2.0));
               if (k >= reach(hs, c.env().feetY())) {
                  yield null;
               } else {
                  double[] h = heading(c);
                  yield new double[]{h[0] * l, hs[k] + 0.05, h[2] * l};
               }
            } else {
               yield null;
            }
         }
         case "slam" -> {
            double at = strikeTick(c);
            if (tick < at) {
               yield null;
            } else {
               double[] p = palm(at, c);
               yield new double[]{p[0], 0.0, p[2]};
            }
         }
         case "boulder" -> boulder(tick, c);
         default -> throw new IllegalArgumentException("no motion function " + fn);
      };
   }

   @Override
   public CloverMoveMotion.Look look(String fn, double t, CloverMoveMotion.Context c) {
      if (!"tellLook".equals(fn)) {
         throw new IllegalArgumentException("no look function " + fn);
      } else {
         int sec = tellSection(c);
         double age = c.start() + t - (eruptTick(sec, c) - 12.0);
         int f = 0;

         for (int i = 1; i < TELL_T.length; i++) {
            if (age + 1.0E-9 >= TELL_T[i]) {
               f = i;
            }
         }

         return new CloverMoveMotion.Look(f, null);
      }
   }

   private static int tellSection(CloverMoveMotion.Context c) {
      int k = (int)c.params().num("k", 0.0);
      return c.params().json().has("parity") ? 2 * k + (int)c.params().num("parity", 0.0) : k;
   }

   static double strikeTick(CloverMoveMotion.Context c) {
      return c.beat("travel") - 12.0;
   }

   static double eruptTick(int k, CloverMoveMotion.Context c) {
      return c.beat("travel") + 2 * k;
   }

   static double crackFront(double tick, CloverMoveMotion.Context c) {
      return Math.max(1.0, Math.min(15.0, 1.0 + (tick - strikeTick(c)) * 2.0 / 2.0));
   }

   static double middle(int k) {
      return 1.0 + 2.0 * (k + 0.5);
   }

   static int reach(double[] heights, double startY) {
      double prev = startY;

      for (int k = 0; k < heights.length; k++) {
         if (!Double.isFinite(heights[k]) || heights[k] - prev > 1.000001 || prev - heights[k] > 3.000001) {
            return k;
         }

         prev = heights[k];
      }

      return heights.length;
   }

   static double[] heights(CloverMoveMotion.Context c) {
      double[] h = heading(c);
      double[][] steps = c.env().terrain(h[0], h[2]);
      double[] out = new double[7];
      if (steps != null && steps.length != 0) {
         for (int k = 0; k < 7; k++) {
            double m = middle(k);
            double y = c.env().feetY();

            for (double[] step : steps) {
               if (m >= step[0]) {
                  y = step[1];
               }
            }

            out[k] = y;
         }

         return out;
      } else {
         return out;
      }
   }

   private static double[] heading(CloverMoveMotion.Context c) {
      double[] g = c.anchor("target_feet", strikeTick(c));
      double d = Math.hypot(g[0], g[2]);
      return d > 1.0E-6 ? new double[]{g[0] / d, 0.0, g[2] / d} : new double[]{0.0, 0.0, -1.0};
   }

   private static double[] foot(int k, CloverMoveMotion.Context c) {
      double[] hs = heights(c);
      if (k >= 0 && k < reach(hs, c.env().feetY())) {
         double[] h = heading(c);
         double l = middle(k);
         return new double[]{h[0] * l, hs[k], h[2] * l};
      } else {
         return null;
      }
   }

   private static double[] lift(double[] p, double y) {
      return p == null ? null : new double[]{p[0], p[1] + y, p[2]};
   }

   private static double[] palm(double tick, CloverMoveMotion.Context c) {
      CloverMoveCore.Frame f = c.frame("hand", tick);
      return new double[]{f.at()[0] - f.up()[0] * 0.24, f.at()[1] - f.up()[1] * 0.24, f.at()[2] - f.up()[2] * 0.24};
   }

   private static double[] boulder(double tick, CloverMoveMotion.Context c) {
      int g = (int)c.params().num("g", 0.0);
      int k = (int)c.params().num("k", 0.0);
      int sec = FLIGHTS[g][0];
      int late = FLIGHTS[g][1];
      double t0 = eruptTick(sec, c) + late;
      double u = tick - t0 - k % 3;
      if (u < 0.0) {
         return null;
      } else {
         double[] from = foot(sec, c);
         if (from == null) {
            return null;
         } else {
            double[] h = heading(c);
            int side = k % 2 != 0 ? 1 : -1;
            double out = side * (1.2 + 1.7 * CloverMoveCore.hash01(17 * g + k, 1, 4421));
            double along = -0.9 + 3.0 * CloverMoveCore.hash01(17 * g + k, 2, 4421);
            double top = 0.9 + 1.5 * CloverMoveCore.hash01(17 * g + k, 3, 4421);
            double s = Math.min(1.0, u / 17.0);
            double x = out * s + side * 0.3;
            double z = along * s;
            double baseY = from[1];
            if (c.env().terrain(h[0], h[2]) != null) {
               double lx = from[0] + h[0] * along - h[2] * (out + side * 0.3);
               double lz = from[2] + h[2] * along + h[0] * (out + side * 0.3);
               double landY = c.env().groundY(lx, lz, from[1] + 0.9);
               if (Double.isFinite(landY) && Math.abs(landY - from[1]) <= 4.0) {
                  baseY = from[1] * (1.0 - s) + landY * s;
               }
            }

            double y = 0.9 * (1.0 - s) + 4.0 * top * s * (1.0 - s) + 0.14 * s;
            return new double[]{from[0] + h[0] * z - h[2] * x, baseY + y, from[2] + h[2] * z + h[0] * x};
         }
      }
   }
}
