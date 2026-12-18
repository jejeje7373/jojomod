package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveMotion;

public final class LuckFlickerMotion implements CloverMoveMotion {
   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context ctx) {
      return switch (fn) {
         case "originFeet" -> new double[]{0.0, 0.0, 0.0};
         case "hitPoint" -> {
            double[] f = ctx.anchor("target_feet", ctx.beat("impact"));
            yield new double[]{f[0], f[1], f[2] + 0.3};
         }
         default -> throw new IllegalArgumentException("luck_mana_sense_flicker.motion.js exports no " + fn);
      };
   }
}
