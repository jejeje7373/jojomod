package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;

public final class MagnaPrisonMotion implements CloverMoveMotion {
   private static final double SWING = 3.0;
   private static final double HOME = 8.0;
   private static final double FACED = 11.0;
   private static final double CELL_TOP = 3.05;

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context ctx) {
      return switch (fn) {
         case "charge" -> fist(ctx, ctx.start() + t);
         case "cell" -> ctx.anchor("target_feet", ctx.beat("impact"));
         case "seeker" -> seeker(ctx, t);
         case "seekerFacing" -> facing(ctx, t);
         case "bar" -> bar(ctx, ctx.start() + t);
         default -> throw new IllegalArgumentException("Unknown Prison Kill path " + fn);
      };
   }

   private static double[] fist(CloverMoveMotion.Context ctx, double tick) {
      CloverMoveCore.Frame hand = ctx.frame("hand", tick);
      return CloverMoveCore.add3(hand.at(), CloverMoveCore.scale3(hand.up(), -0.2));
   }

   private static double[] seeker(CloverMoveMotion.Context ctx, double t) {
      double tick = ctx.start() + t;
      double travel = ctx.beat("travel");
      double impact = ctx.beat("impact");
      CloverMoveDef.Params p = ctx.params();
      double leave = travel + p.num("leave", 0.0);
      double land = impact + p.num("late", 0.0);
      double phi = p.num("phi", 0.0);
      if (!(tick < leave) && !(tick > land)) {
         double[] hand = fist(ctx, leave);
         double[] apex = new double[]{3.2 * StrictMath.sin(phi), 2.3 + 1.5 * StrictMath.cos(phi) + p.num("lift", 0.0) + 0.1, -1.6 - p.num("back", 0.0)};
         if (tick <= travel + 8.0) {
            double r = 1.0 - (tick - leave) / (travel + 8.0 - leave);
            double e = 1.0 - r * r * r;

            for (int i = 0; i < 3; i++) {
               hand[i] += (apex[i] - hand[i]) * e;
            }

            return hand;
         } else {
            double[] end = CloverMoveCore.add3(ctx.anchor("target_feet", impact), p.vec("land", null));
            double[] out = p.vec("out", null);
            double[] c1 = new double[]{apex[0] + 1.2 * StrictMath.sin(phi), apex[1] + 0.6, apex[2] - 0.3 * ctx.targetDistance()};
            double[] c2 = new double[]{end[0] + 1.7 * out[0], end[1] + 2.2, end[2] + 1.7 * out[1]};
            double u = StrictMath.pow((tick - travel - 8.0) / (land - travel - 8.0), 1.7);
            double v = 1.0 - u;
            double a = v * v * v;
            double b = 3.0 * v * v * u;
            double c = 3.0 * v * u * u;
            double d = u * u * u;

            for (int i = 0; i < 3; i++) {
               end[i] = a * apex[i] + b * c1[i] + c * c2[i] + d * end[i];
            }

            return end;
         }
      } else {
         return null;
      }
   }

   private static double[] along(CloverMoveMotion.Context ctx, double tick, double leave, double land) {
      double[] a = seeker(ctx, Math.max(leave, tick - 0.05));
      double[] b = seeker(ctx, Math.min(land, tick + 0.05));

      for (int i = 0; i < 3; i++) {
         b[i] -= a[i];
      }

      double n = CloverMoveCore.hypot(b);
      if (n != 0.0) {
         for (int i = 0; i < 3; i++) {
            b[i] /= n;
         }
      }

      return b;
   }

   private static double[] facing(CloverMoveMotion.Context ctx, double t) {
      double travel = ctx.beat("travel");
      double leave = travel + ctx.params().num("leave", 0.0) - ctx.start();
      double land = ctx.beat("impact") + ctx.params().num("late", 0.0) - ctx.start();
      double hang = travel + 8.0 - ctx.start();
      if (!(t < leave) && !(t > land)) {
         double x = Math.clamp((ctx.start() + t - travel - 3.0) / 8.0, 0.0, 1.0);
         double w = x * x * (3.0 - 2.0 * x);
         if (w >= 1.0) {
            return along(ctx, t, leave, land);
         } else {
            double[] a = along(ctx, leave + 0.05, leave, land);
            if (w <= 0.0) {
               return a;
            } else {
               double[] b = along(ctx, Math.max(t, hang + 0.1), leave, land);
               double angle = StrictMath.acos(Math.clamp(a[0] * b[0] + a[1] * b[1] + a[2] * b[2], -1.0, 1.0));
               double sin = StrictMath.sin(angle);
               if (sin < 1.0E-6) {
                  return b;
               } else {
                  double u = StrictMath.sin((1.0 - w) * angle) / sin;
                  double v = StrictMath.sin(w * angle) / sin;

                  for (int i = 0; i < 3; i++) {
                     b[i] = u * a[i] + v * b[i];
                  }

                  return b;
               }
            }
         }
      } else {
         return null;
      }
   }

   private static double[] bar(CloverMoveMotion.Context ctx, double tick) {
      CloverMoveDef.Params p = ctx.params();
      double hold = p.num("hold", 1.0);
      double lo = p.num("lo", 0.0);
      int slot = (int)Math.floor(tick / hold + 1.0E-9);
      int seed = (int)p.num("seed", 0.0);
      double[] angles = p.vec("ths", null);
      double angle = angles[(int)(CloverMoveCore.hash01(seed, slot, 1) * angles.length)];
      double y = lo + (p.num("hi", 0.0) - lo) * CloverMoveCore.hash01(seed, slot, 2);
      if (p.json().has("die")) {
         double front = 3.05 * (1.0 - (tick - ctx.beat("impact") - p.num("die", 0.0)) / 6.0);
         if (front < lo) {
            return null;
         }

         y = Math.min(y, front);
      }

      double radius = 1.25 * StrictMath.cos((Math.PI / 2) * StrictMath.pow(Math.clamp((y - 1.35) / 1.7999999999999998, 0.0, 1.0), 1.35)) + 0.06;
      radius += p.num("kick", 0.0) * (tick - slot * hold - hold + 1.0);
      double[] feet = ctx.anchor("target_feet", ctx.beat("impact"));
      return new double[]{feet[0] + radius * StrictMath.cos(angle), feet[1] + y, feet[2] + radius * StrictMath.sin(angle)};
   }
}
