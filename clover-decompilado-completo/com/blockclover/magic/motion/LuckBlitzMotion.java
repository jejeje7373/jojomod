package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveMotion;

public final class LuckBlitzMotion implements CloverMoveMotion {
   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context ctx) {
      return switch (fn) {
         case "originFeet" -> new double[]{0.0, 0.0, 0.0};
         case "hitPoint" -> {
            double[] f = ctx.anchor("target_feet", ctx.beat("impact"));
            yield new double[]{f[0], f[1], f[2] + 0.35};
         }
         case "wakePt" -> {
            double[] f = ctx.anchor("target_feet", ctx.beat("impact"));
            double u = ctx.params().num("frac", 0.5);
            yield new double[]{f[0] * u, 0.0, (f[2] + 0.5) * u};
         }
         case "dashHead" -> {
            double tick = ctx.start() + t;
            double travel = ctx.beat("travel");
            double u = Math.max(0.0, Math.min(1.0, (tick - travel) / Math.max(1.0, ctx.beat("impact") - travel)));
            double[] f = ctx.anchor("target_feet", ctx.beat("impact"));
            yield new double[]{f[0] * u, 0.0, (f[2] + 0.6) * u};
         }
         default -> throw new IllegalArgumentException("luck_lightning_blitz.motion.js exports no " + fn);
      };
   }
}
