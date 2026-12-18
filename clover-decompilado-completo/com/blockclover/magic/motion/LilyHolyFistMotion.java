package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveMotion;

public final class LilyHolyFistMotion implements CloverMoveMotion {
   private static final double[] PIVOT = new double[]{0.0, 2.0, -0.2};
   private static final double R0 = 0.9;
   private static final double RA = 1.15;
   private static final double TH0 = 10.0;
   private static final double THA = -14.0;
   private static final double SWING_POW = 1.4;
   private static final double R_POW = 2.2;
   private static final double REST = 0.7;
   private static final double RAD = Math.PI / 180.0;

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context ctx) {
      return switch (fn) {
         case "slam" -> slam(ctx);
         case "fist" -> fist(t, ctx);
         default -> throw new IllegalArgumentException("lily_holy_fist_of_love.motion.js exports no " + fn);
      };
   }

   private static double or1(double v) {
      return v == 0.0 ? 1.0 : v;
   }

   static double[] slam(CloverMoveMotion.Context ctx) {
      double[] g = ctx.anchor("target_feet", ctx.beat("impact"));
      double d = or1(CloverMoveCore.hypot(g[0] - PIVOT[0], g[2] - PIVOT[2]));
      return new double[]{g[0] - 0.2 * (g[0] - PIVOT[0]) / d, ctx.env().standY(g[1]), g[2] - 0.2 * (g[2] - PIVOT[2]) / d};
   }

   static double[] fist(double t, CloverMoveMotion.Context ctx) {
      double release = ctx.beat("release");
      double travel = ctx.beat("travel");
      double impact = ctx.beat("impact");
      double tick = ctx.start() + t;
      double[] s = slam(ctx);
      double py = PIVOT[1] + ctx.env().feetY();
      double dx = s[0] - PIVOT[0];
      double dz = s[2] - PIVOT[2];
      double dy = s[1] + 0.7 - py;
      double run = or1(CloverMoveCore.hypot(dx, dz));
      double r;
      double th;
      if (tick <= travel) {
         double u = Math.max(0.0, Math.min(1.0, (tick - release) / (travel - release)));
         double e = 1.0 - (1.0 - u) * (1.0 - u);
         r = 0.9 + 0.2499999999999999 * e;
         th = (10.0 + -24.0 * e) * (Math.PI / 180.0);
      } else {
         double u = Math.min(1.0, (tick - travel) / (impact - travel));
         r = 1.15 + (CloverMoveCore.hypot(run, dy) - 1.15) * StrictMath.pow(u, 2.2);
         th = -0.24434609527920614 + (StrictMath.atan2(run, dy) - -0.24434609527920614) * StrictMath.pow(u, 1.4);
      }

      return new double[]{PIVOT[0] + r * StrictMath.sin(th) * dx / run, py + r * StrictMath.cos(th), PIVOT[2] + r * StrictMath.sin(th) * dz / run};
   }
}
