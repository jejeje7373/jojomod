package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveMotion;

public final class BanditRockWallMotion implements CloverMoveMotion {
   private static final double[][] SPOTS = new double[][]{{0.45, 1.25}, {-0.55, 0.8}, {0.1, 1.5}};

   @Override
   public double[] path(String fn, double local, CloverMoveMotion.Context c) {
      double[] h = HedgeMagicMotion.heading(c);
      double k = c.start() + local;
      double[] foot = HedgeMagicMotion.floor(c, h[0] * 1.5, h[2] * 1.5, 0.0);

      return switch (fn) {
         case "heading" -> h;
         case "foot" -> foot;
         case "seam", "body" -> HedgeMagicMotion.add(foot, new double[]{0.0, 1.0, 0.0}, fn.equals("seam") ? -0.011 : 1.0);
         case "hands" -> {
            double[] a = HedgeMagicMotion.palm(c, k, 0.24);
            CloverMoveCore.Frame off = c.frame("offhand", k);
            double[] b = HedgeMagicMotion.add(off.at(), off.up(), -0.24);
            yield HedgeMagicMotion.add(a, HedgeMagicMotion.add(b, a, -1.0), 0.5);
         }
         case "struck" -> {
            double elapsed = k - c.beat("travel");
            if (elapsed < 20.0) {
               yield null;
            } else {
               double[] spot = SPOTS[elapsed < 34.0 ? 0 : (elapsed < 48.0 ? 1 : 2)];
               yield new double[]{foot[0] + 0.26 * h[0] - h[2] * spot[0], foot[1] + spot[1], foot[2] + 0.26 * h[2] + h[0] * spot[0]};
            }
         }
         default -> throw new IllegalArgumentException(fn);
      };
   }
}
