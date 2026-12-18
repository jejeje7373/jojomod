package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveMotion;

public final class LuckGlovesMotion implements CloverMoveMotion {
   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context ctx) {
      if (LuckSkillMotion.handlesPath(fn)) {
         return LuckSkillMotion.skillPath(fn, t, ctx);
      } else {
         double tick = ctx.start() + t;

         return switch (fn) {
            case "clawR" -> onArm(ctx, "hand", tick, -0.3);
            case "clawL" -> onArm(ctx, "offhand", tick, -0.3);
            case "armR" -> onArm(ctx, "hand", tick, 0.3);
            case "armL" -> onArm(ctx, "offhand", tick, 0.3);
            default -> throw new IllegalArgumentException("luck_thunder_god_gloves.motion.js exports no " + fn);
         };
      }
   }

   @Override
   public double scale(String fn, double t, CloverMoveMotion.Context ctx) {
      return LuckSkillMotion.skillScale(fn, t, ctx);
   }

   @Override
   public CloverMoveMotion.Look look(String fn, double t, CloverMoveMotion.Context ctx) {
      return LuckSkillMotion.skillLook(fn, t, ctx);
   }

   private static double[] onArm(CloverMoveMotion.Context ctx, String hand, double tick, double along) {
      CloverMoveCore.Frame f = ctx.frame(hand, tick);
      return new double[]{f.at()[0] + f.up()[0] * along, f.at()[1] + f.up()[1] * along, f.at()[2] + f.up()[2] * along};
   }
}
