package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveMotion;

public final class ScrollAbyssalWhirlpoolMotion implements CloverMoveMotion {
   private static final double RANGE_BLOCKS = 16.0;
   private static final double LOCK_TICKS = 5.0;
   private static final double DECAL_Y = 0.014;

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context c) {
      return switch (fn) {
         case "spot" -> centre(t, c);
         case "ground" -> lift(centre(t, c), 0.014);
         case "glow" -> lift(centre(t, c), 0.028);
         case "rim" -> lift(centre(t, c), 0.75);
         case "crest" -> lift(centre(t, c), 1.65);
         case "throat" -> lift(centre(t, c), 0.35);
         case "heading" -> heading(t, c);
         default -> throw new IllegalArgumentException("no motion function " + fn);
      };
   }

   private static double[] centre(double t, CloverMoveMotion.Context c) {
      double lockTick = c.beat("impact") - 5.0;
      double k = Math.min(c.start() + t, lockTick);
      double[] p = c.env().aimPoint(k);
      if (p == null) {
         p = c.anchor("target", k);
      }

      double[] g = c.anchor("target_feet", k);
      double d = Math.hypot(p[0], p[2]);
      double s = d > 16.0 ? 16.0 / d : 1.0;
      return new double[]{p[0] * s, g[1], p[2] * s};
   }

   private static double[] lift(double[] p, double y) {
      return new double[]{p[0], p[1] + y, p[2]};
   }

   private static double[] heading(double t, CloverMoveMotion.Context c) {
      double[] ctr = centre(t, c);
      double d = Math.hypot(ctr[0], ctr[2]);
      return d > 1.0E-6 ? new double[]{ctr[0] / d, 0.0, ctr[2] / d} : new double[]{0.0, 0.0, -1.0};
   }
}
