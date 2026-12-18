package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveMotion;

public final class ScrollLullabyOfDreamsMotion implements CloverMoveMotion {
   private static final double SLEEP_AFTER = 20.0;
   private static final double DECAL_Y = 0.015;

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context c) {
      return switch (fn) {
         case "apex" -> new double[]{0.0, 0.015, 0.0};
         case "midConeGround" -> new double[]{0.0, 0.015, -3.0};
         case "origin" -> new double[]{0.0, 0.0, 0.0};
         case "waist" -> new double[]{0.0, 0.72, -0.5};
         case "chest" -> new double[]{0.0, 1.15, -0.5};
         case "midCone" -> new double[]{0.0, 1.85, -3.4};
         case "farCone" -> new double[]{0.0, 1.5, -5.0};
         case "targetHead" -> targetHead(t, c);
         case "targetZ" -> targetZ(t, c);
         default -> throw new IllegalArgumentException("no motion function " + fn);
      };
   }

   private static double[] targetHead(double t, CloverMoveMotion.Context c) {
      double[] f = c.anchor("target_feet", c.start() + t);
      double tick = c.start() + t;
      double sleepAt = c.beat("impact") + 20.0;
      double sway = tick >= sleepAt ? 0.1 * Math.sin((tick - sleepAt) * 0.24) : 0.0;
      return new double[]{f[0] + sway, f[1] + 2.16, f[2]};
   }

   private static double[] targetZ(double t, CloverMoveMotion.Context c) {
      double[] f = c.anchor("target_feet", c.start() + t);
      return new double[]{f[0], f[1] + 2.08, f[2]};
   }
}
