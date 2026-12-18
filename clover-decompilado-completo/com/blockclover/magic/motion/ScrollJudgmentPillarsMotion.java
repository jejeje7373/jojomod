package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveMotion;

public final class ScrollJudgmentPillarsMotion implements CloverMoveMotion {
   static final int COUNT = 5;
   static final int GAP = 6;
   static final int TELL = 14;
   static final int FALL = 3;
   static final double FIRST = 4.0;
   static final double STEP = 2.0;
   static final double SEAL_Y = 6.9;
   private static final int[] TELL_T = new int[]{0, 2, 4, 6, 8, 10, 11, 12, 13, 14};

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context c) {
      double tick = c.start() + t;
      double impact = c.beat("impact");

      return switch (fn) {
         case "heading" -> heading(c);
         case "mark" -> foot(c.params().num("k", 0.0), c);
         case "tell" -> {
            int k = (int)c.params().num("k", 0.0);
            double s = impact + k * 6;
            yield !(tick < s - 14.0) && !(tick >= s + 1.0) ? foot(k, c) : null;
         }
         case "seal" -> {
            int k = (int)c.params().num("k", 0.0);
            yield up(foot(k, c), 6.9 + 0.25 * (k % 2));
         }
         case "opening" -> {
            int k = (int)Math.floor((tick - (impact - 14.0)) / 6.0);
            yield k < 0 ? null : up(foot(clampK(k), c), 6.9);
         }
         case "falling" -> {
            int k = (int)Math.floor((tick - (impact - 3.0)) / 6.0);
            if (k >= 0 && k < 5) {
               double u = (tick - (impact + k * 6 - 3.0)) / 3.0;
               yield u > 1.0 ? null : up(foot(k, c), 6.9 * (1.0 - u * u));
            } else {
               yield null;
            }
         }
         case "struck" -> {
            int k = (int)Math.floor((tick - impact + 0.5) / 6.0);
            yield k < 0 ? null : foot(clampK(k), c);
         }
         case "landed" -> {
            int i = (int)Math.floor(tick);
            int n = Math.min(5, (int)Math.floor((i - impact) / 6.0) + 1);
            yield n < 1 ? null : foot(Math.floorMod(i, n), c);
         }
         case "middle" -> {
            double[] mid = foot(2.0, c);
            if (mid == null) {
               double[] h = heading(c);
               double d = 8.0;
               mid = new double[]{h[0] * d, c.env().feetY(), h[2] * d};
            }

            yield up(mid, 2.0);
         }
         default -> throw new IllegalArgumentException("no motion function " + fn);
      };
   }

   @Override
   public CloverMoveMotion.Look look(String fn, double t, CloverMoveMotion.Context c) {
      if (!"tellLook".equals(fn)) {
         throw new IllegalArgumentException("no look function " + fn);
      } else {
         int k = (int)c.params().num("k", 0.0);
         double age = c.start() + t - (c.beat("impact") + k * 6 - 14.0);
         int f = 0;

         for (int i = 1; i < TELL_T.length; i++) {
            if (age + 1.0E-9 >= TELL_T[i]) {
               f = i;
            }
         }

         return new CloverMoveMotion.Look(f, null);
      }
   }

   private static double[] heading(CloverMoveMotion.Context c) {
      double[] g = c.anchor("target_feet", c.beat("travel"));
      double d = Math.hypot(g[0], g[2]);
      return d > 1.0E-6 ? new double[]{g[0] / d, 0.0, g[2] / d} : new double[]{0.0, 0.0, -1.0};
   }

   private static double[] foot(double k, CloverMoveMotion.Context c) {
      double[] h = heading(c);
      double d = 4.0 + 2.0 * k;
      double[][] steps = c.env().terrain(h[0], h[2]);
      double y = 0.0;
      if (steps != null && steps.length > 0) {
         y = Double.NaN;

         for (double[] step : steps) {
            if (d >= step[0]) {
               y = step[1];
            }
         }

         if (!Double.isFinite(y)) {
            return null;
         }
      }

      return new double[]{h[0] * d, y, h[2] * d};
   }

   private static int clampK(int k) {
      return Math.max(0, Math.min(4, k));
   }

   private static double[] up(double[] p, double y) {
      return p == null ? null : new double[]{p[0], p[1] + y, p[2]};
   }
}
