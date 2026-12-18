package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;

public final class LuckThunderOrbMotion implements CloverMoveMotion {
   private static final double[] ZERO = new double[]{0.0, 0.0, 0.0};

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context ctx) {
      return switch (fn) {
         case "orb" -> orb(t, ctx);
         case "wake" -> orb(0.0, ctx);
         case "struck" -> ctx.anchor("target_feet", ctx.beat("impact") + ctx.params().num("shot", 0.0));
         default -> throw new IllegalArgumentException("luck_thunderclap_crumbling_orb.motion.js exports no " + fn);
      };
   }

   static double[] orb(double t, CloverMoveMotion.Context ctx) {
      CloverMoveDef.Params p = ctx.params();
      double tick = ctx.start() + t;
      double shot = ctx.beat("travel") + p.num("shot", 0.0);
      double flight = Math.max(1.0, ctx.beat("impact") - ctx.beat("travel"));
      double at = Math.min(tick, shot);
      CloverMoveCore.Frame f = ctx.frame(p.str("hand", "hand"), at);
      double[] h = f.at();
      double hold = p.num("hold", 0.34);
      double[] a = new double[]{h[0] - f.up()[0] * hold, h[1] - f.up()[1] * hold, h[2] - f.up()[2] * hold};
      if (tick <= shot) {
         return a;
      } else {
         double[] g = ctx.anchor("target", shot + flight);
         double[] aim = p.vec("aim", ZERO);
         double u = Math.min(1.0, (tick - shot) / flight);
         return new double[]{a[0] + (g[0] + aim[0] - a[0]) * u, a[1] + (g[1] + aim[1] - a[1]) * u, a[2] + (g[2] + aim[2] - a[2]) * u};
      }
   }
}
