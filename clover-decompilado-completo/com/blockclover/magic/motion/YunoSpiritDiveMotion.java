package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveMotion;

public final class YunoSpiritDiveMotion implements CloverMoveMotion {
   static final double[] ROOT = new double[]{-0.15625, 0.3125, 0.21875};
   static final double[] OUT = new double[]{-0.9322, 0.3522, 0.0829};
   static final double LENGTH = 2.25;
   static final double TAU = Math.PI * 2;
   static final double THROW = 35.0;
   static final double RISE = 0.09;
   static final double FALL = 0.006;
   public static final int LEAVES = 18;

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context ctx) {
      return switch (fn) {
         case "wingShed" -> wingShed(t, ctx);
         case "leaf" -> leaf(t, ctx);
         default -> throw new IllegalArgumentException("yuno_spirit_dive.motion.js exports no " + fn);
      };
   }

   static double[] wingShed(double t, CloverMoveMotion.Context ctx) {
      CloverMoveCore.Frame f = ctx.frame("chest", ctx.start() + t);
      double k = 2.25 * Math.max(0.0, 1.0 - (t + 2.0) / 12.0);
      double[] p = new double[]{ROOT[0] + OUT[0] * k, ROOT[1] + OUT[1] * k, ROOT[2] + OUT[2] * k};
      double[] out = new double[3];

      for (int i = 0; i < 3; i++) {
         out[i] = f.at()[i] + f.right()[i] * p[0] + f.up()[i] * p[1] - f.forward()[i] * p[2];
      }

      return out;
   }

   public static double part(double i, double k) {
      double v = (i + 1.0) * 0.6180339887 * (k + 1.0) + 0.37 * k;
      return v - Math.floor(v);
   }

   public static double leafUp(double i) {
      return 2.0 + 1.5 * i;
   }

   static double leafTop(double i) {
      return 0.7 + 1.6 * part(i, 3.0);
   }

   public static double leafLand(double i) {
      return 35.0 + (0.09 + StrictMath.sqrt(0.0081 + 0.024 * leafTop(i))) / 0.012;
   }

   static double[] leaf(double t, CloverMoveMotion.Context ctx) {
      double tick = ctx.start() + t;
      double i = ctx.params().num("i", Double.NaN);
      if (tick < leafUp(i)) {
         return null;
      } else if (!ctx.env().settleOnTerrain()) {
         return leafAt(i, tick, true);
      } else {
         double[] pickup = leafAt(i, leafUp(i), false);
         double base = YunoGroundMotion.surface(ctx, pickup[0], pickup[2], 0.0);
         if (tick <= 35.0) {
            double[] p = leafAt(i, tick, false);
            p[1] = Math.max(base + p[1], YunoGroundMotion.surface(ctx, p[0], p[2], base) + 0.04);
            return p;
         } else {
            double peak = 42.5;
            double previous = Math.min(tick, peak);
            double next = previous;
            double priorY = base + leafTop(i) + 0.33749999999999997;

            while (true) {
               double[] p = leafAt(i, next, false);
               p[1] += base;
               double floor = ctx.env().groundY(p[0], p[2], priorY);
               if (next >= peak && Double.isFinite(floor) && p[1] <= floor + 0.04) {
                  if (Math.abs(base - floor) < 1.0E-6) {
                     double[] flat = leafAt(i, tick, true);
                     flat[1] += base;
                     return flat;
                  }

                  double lo = previous;
                  double hi = next;

                  for (int k = 0; k < 9; k++) {
                     double mid = (lo + hi) / 2.0;
                     double[] q = leafAt(i, mid, false);
                     double g = ctx.env().groundY(q[0], q[2], priorY);
                     if (Double.isFinite(g) && base + q[1] <= g + 0.04) {
                        hi = mid;
                     } else {
                        lo = mid;
                     }
                  }

                  double[] rest = leafAt(i, hi, false);
                  rest[1] = YunoGroundMotion.surface(ctx, rest[0], rest[2], priorY) + 0.04;
                  return rest;
               }

               if (next >= tick) {
                  return p;
               }

               priorY = p[1];
               previous = next;
               next = Math.min(tick, next + 0.5);
            }
         }
      }
   }

   private static double[] leafAt(double i, double T, boolean labFloor) {
      double up = leafUp(i);
      double top = leafTop(i);
      double k = Math.min(1.0, (T - up) / (35.0 - up));
      double s = Math.max(0.0, T - 35.0);
      boolean air = !labFloor || T < leafLand(i);
      if (labFloor) {
         s = Math.min(s, leafLand(i) - 35.0);
      }

      double a = (Math.PI * 2) * part(i, 1.0) - (5.0 * k + 9.0 * k * k * k) * (35.0 - up) / 30.0 - 0.9 * (1.0 - StrictMath.exp(-s / 6.0));
      double r = 3.2
         + 0.5 * part(i, 2.0)
         + (0.9 + 0.5 * part(i, 4.0) - 3.2 - 0.5 * part(i, 2.0)) * StrictMath.pow(k, 1.3)
         + 3.4 * (0.8 + 0.4 * part(i, 5.0)) * (1.0 - StrictMath.exp(-s / 5.0));
      double y = T < 35.0 ? 0.06 + (top - 0.06) * StrictMath.pow(k, 1.6) + 0.05 * StrictMath.sin(1.7 * T + i) : top + 0.09 * s - 0.006 * s * s;
      return new double[]{
         r * StrictMath.cos(a) + (air ? 0.08 * StrictMath.sin(0.8 * s + i) : 0.0), labFloor && T >= 35.0 ? Math.max(0.04, y) : y, r * StrictMath.sin(a)
      };
   }
}
