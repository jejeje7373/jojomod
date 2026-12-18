package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveMotion;

public final class BanditStepMotion implements CloverMoveMotion {
   public static double progress(double tick, boolean lightning) {
      double u = Math.clamp((tick - 2.0) / (lightning ? 6 : 8), 0.0, 1.0);
      return 1.0 - Math.pow(1.0 - u, lightning ? 2.0 : 2.2);
   }

   @Override
   public double[] path(String fn, double local, CloverMoveMotion.Context c) {
      boolean lightning = c.def().id().equals("bandit_lightning_step");
      double k = c.start() + local;
      double land = lightning ? 8.0 : 10.0;
      double dist = lightning ? 6.0 : 5.0;
      String lift = c.params().str("dir", "back");

      double[] dir = switch (lift) {
         case "left" -> new double[]{-1.0, 0.0, 0.0};
         case "right" -> new double[]{1.0, 0.0, 0.0};
         default -> new double[]{0.0, 0.0, 1.0};
      };
      double lift = lightning ? 0.0 : 0.3 * Math.sin(Math.PI * Math.clamp((k - 2.0) / 8.0, 0.0, 1.0));
      double x = dir[0] * dist * progress(k, lightning);
      double z = dir[2] * dist * progress(k, lightning);

      return switch (fn) {
         case "ride" -> new double[]{x, lift, z};
         case "heading" -> dir;
         case "origin", "launch" -> HedgeMagicMotion.floor(c, 0.0, 0.0, -0.011);
         case "launchAir" -> HedgeMagicMotion.floor(c, 0.0, 0.0, 0.12);
         case "landAir" -> HedgeMagicMotion.floor(c, dir[0] * dist, dir[2] * dist, 0.12);
         case "landing" -> HedgeMagicMotion.floor(c, dir[0] * dist, dir[2] * dist, -0.011);
         case "land" -> HedgeMagicMotion.floor(c, dir[0] * dist, dir[2] * dist, 0.05);
         case "feet" -> !(k < 1.0) && !(k > land + 3.0) ? HedgeMagicMotion.floor(c, x, z, Math.max(0.1, lift - 0.04)) : null;
         case "skim" -> !(k < 2.0) && !(k > land) ? HedgeMagicMotion.floor(c, x, z, 0.06) : null;
         case "body" -> lightning || !(k < 2.0) && !(k > land + 1.0) ? HedgeMagicMotion.floor(c, x, z, lightning ? 1.0 : lift + 0.95) : null;
         case "ghost" -> {
            double u = (c.params().num("j0", 0.0) + c.params().num("k", 0.0) + 0.5) / 6.0;
            yield k < 2.0 + 6.0 * (1.0 - Math.sqrt(1.0 - Math.clamp(u, 0.0, 1.0)))
               ? null
               : HedgeMagicMotion.floor(c, dir[0] * dist * u, dir[2] * dist * u, 0.0);
         }
         default -> throw new IllegalArgumentException(fn);
      };
   }
}
