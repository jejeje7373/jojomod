package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveMotion;

public final class BanditWindCutterMotion implements CloverMoveMotion {
   private static final double REACH = 10.0;
   private static final double FLY = 6.0;
   private static final double HEIGHT = 1.15;
   private static final double FORM = 4.0;
   private static final double DECAL_Y = -0.011;
   private static final double SKIN = 0.3;
   private static final double PAST = 1.3;

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context c) {
      double k = c.start() + t;
      double release = c.beat("release");
      double travel = c.beat("travel");
      double impact = c.beat("impact");
      double[] f = HedgeMagicMotion.heading(c);
      double y = c.anchor("target_feet", release)[1];
      double u = (k - travel) / 6.0;

      return switch (fn) {
         case "heading" -> f;
         case "origin" -> HedgeMagicMotion.floor(c, 0.0, 0.0, -0.011);
         case "blade" -> {
            if (k < release + 4.0 || u > 1.3) {
               yield null;
            } else if (k <= travel) {
               yield edge(c, k, f);
            } else {
               double[] o = edge(c, travel, f);
               double w = Math.clamp(2.5 * u, 0.0, 1.0);
               double side = (o[2] * f[0] - o[0] * f[2]) * (1.0 - w);
               double s = along(c, f, u);
               yield new double[]{f[0] * s - f[2] * side, o[1] + (y + 1.15 - o[1]) * w, f[2] * s + f[0] * side};
            }
         }
         case "under" -> !(u < 0.0) && !(u > 1.0) ? ground(c, f, along(c, f, u), 0.06) : null;
         case "score" -> {
            double s = 1.0 + c.params().num("k", 0.0);
            yield !(u < 0.0) && !(s > hitS(c, f) + 1.3)
               ? (along(c, f, Math.min(u, 1.0)) + (u > 1.0 ? 2.5 * (k - impact) : 0.0) < s ? null : ground(c, f, s, -0.009999999999999998))
               : null;
         }
         case "hit" -> at(f, hitS(c, f) + 0.3 + 0.12 * Math.max(0.0, k - impact), y + 1.15);
         case "gash" -> ground(c, f, hitS(c, f) + 0.3, -0.009);
         case "cut" -> at(f, hitS(c, f) + 0.3 + 0.6 * (k - impact), y + 1.15);
         default -> throw new IllegalArgumentException(fn);
      };
   }

   private static double[] at(double[] f, double s, double y) {
      return new double[]{f[0] * s, y, f[2] * s};
   }

   private static double[] ground(CloverMoveMotion.Context c, double[] f, double s, double lift) {
      return HedgeMagicMotion.floor(c, f[0] * s, f[2] * s, lift);
   }

   private static double hitS(CloverMoveMotion.Context c, double[] f) {
      double[] t = c.anchor("target", c.beat("impact"));
      return Math.clamp(t[0] * f[0] + t[2] * f[2] - 0.3, 1.5, 10.0);
   }

   private static double[] edge(CloverMoveMotion.Context c, double tick, double[] f) {
      return HedgeMagicMotion.add(c.anchor("offhand", tick), f, 0.22);
   }

   private static double along(CloverMoveMotion.Context c, double[] f, double u) {
      double[] o = edge(c, c.beat("travel"), f);
      double s0 = o[0] * f[0] + o[2] * f[2];
      return s0 + (hitS(c, f) - s0) * (u <= 1.0 ? u : 1.0 + 0.35 * (u - 1.0));
   }
}
