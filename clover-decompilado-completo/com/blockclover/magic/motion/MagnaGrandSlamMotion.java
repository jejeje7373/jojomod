package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveMotion;

public final class MagnaGrandSlamMotion implements CloverMoveMotion {
   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context ctx) {
      double tick = ctx.start() + t;

      return switch (fn) {
         case "contact" -> contact(ctx);
         case "ball" -> ball(ctx, tick);
         case "drive" -> drive(ctx, tick);
         case "hit" -> ctx.anchor("target", ctx.beat("impact"));
         case "ground" -> ctx.anchor("target_feet", ctx.beat("impact"));
         default -> throw new IllegalArgumentException("Unknown Grand Slam path " + fn);
      };
   }

   private static double[] contact(CloverMoveMotion.Context ctx) {
      CloverMoveCore.Frame frame = ctx.frame("sword", ctx.beat("travel"));
      double sweet = ctx.params().num("sweet", 0.0);
      double[] point = frame.at();

      for (int i = 0; i < 3; i++) {
         point[i] += frame.forward()[i] * sweet;
      }

      return point;
   }

   private static double[] ball(CloverMoveMotion.Context ctx, double tick) {
      double travel = ctx.beat("travel");
      double from = travel - ctx.params().num("toss", 10.0);
      if (tick > travel) {
         return null;
      } else {
         CloverMoveCore.Frame hand = ctx.frame("offhand", Math.min(from, tick));
         double[] point = hand.at();

         for (int i = 0; i < 3; i++) {
            point[i] -= hand.up()[i] * 0.16;
         }

         point[1] += 0.2;
         if (tick <= from) {
            return point;
         } else {
            double[] end = contact(ctx);
            double u = (tick - from) / (travel - from);

            for (int i = 0; i < 3; i++) {
               point[i] += (end[i] - point[i]) * u;
            }

            point[1] += 4.0 * u * (1.0 - u) * ctx.params().num("rise", 0.75);
            return point;
         }
      }
   }

   private static double[] drive(CloverMoveMotion.Context ctx, double tick) {
      double travel = ctx.beat("travel");
      double impact = ctx.beat("impact");
      if (!(tick < travel) && !(tick > impact)) {
         double[] point = contact(ctx);
         double[] end = ctx.anchor("target", impact);
         double u = (tick - travel) / Math.max(1.0, impact - travel);

         for (int i = 0; i < 3; i++) {
            point[i] += (end[i] - point[i]) * u;
         }

         point[1] += 0.12 * StrictMath.sin(Math.PI * u);
         return point;
      } else {
         return null;
      }
   }
}
