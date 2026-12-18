package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveMotion;

public final class HageManaBoltMotion implements CloverMoveMotion {
   static final double REACH = 0.34;
   static final double DRIFT = 0.012;
   static final double MARK_DROP = 0.5;
   static final double POP = 0.2;
   static final double SKIN = 0.3;

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context ctx) {
      return switch (fn) {
         case "bolt" -> bolt(t, ctx);
         case "hit" -> hit(t, ctx);
         case "ground" -> ground(ctx);
         default -> throw new IllegalArgumentException("hage_three_leaf_mana_bolt.motion.js exports no " + fn);
      };
   }

   private static double[] end(double[] a, CloverMoveMotion.Context ctx) {
      double[] c = ctx.anchor("target", ctx.beat("impact"));
      double[] d = new double[]{c[0] - a[0], c[1] - a[1], c[2] + 0.3 - a[2]};
      double l = length(d);
      double k = Math.max(0.0, l - 0.2) / l;
      return new double[]{a[0] + d[0] * k, a[1] + d[1] * k, a[2] + d[2] * k};
   }

   private static double length(double[] d) {
      double l = CloverMoveCore.hypot(d[0], d[1], d[2]);
      return l == 0.0 ? 1.0 : l;
   }

   private static double[] palm(CloverMoveMotion.Context ctx, double tick) {
      CloverMoveCore.Frame f = ctx.frame("hand", tick);
      return new double[]{f.at()[0] - f.up()[0] * 0.34, f.at()[1] - f.up()[1] * 0.34, f.at()[2] - f.up()[2] * 0.34};
   }

   static double[] bolt(double t, CloverMoveMotion.Context ctx) {
      double k = ctx.start() + t;
      double travel = ctx.beat("travel");
      if (k <= travel) {
         return palm(ctx, k);
      } else {
         double[] a = palm(ctx, travel);
         double[] b = end(a, ctx);
         double u = Math.min(1.0, (k - travel) / (ctx.beat("impact") - travel));
         return new double[]{a[0] + (b[0] - a[0]) * u, a[1] + (b[1] - a[1]) * u, a[2] + (b[2] - a[2]) * u};
      }
   }

   static double[] hit(double t, CloverMoveMotion.Context ctx) {
      double g = ctx.start() + t - ctx.beat("impact");
      if (g < -1.0) {
         return null;
      } else {
         double[] a = palm(ctx, ctx.beat("travel"));
         double[] b = end(a, ctx);
         double[] d = new double[]{b[0] - a[0], b[1] - a[1], b[2] - a[2]};
         double l = length(d);
         return new double[]{b[0] + d[0] / l * 0.012 * g, b[1] + d[1] / l * 0.012 * g, b[2] + d[2] / l * 0.012 * g};
      }
   }

   static double[] ground(CloverMoveMotion.Context ctx) {
      double[] f = ctx.anchor("target_feet", ctx.beat("impact"));
      return f[1] > 0.5 ? null : new double[]{f[0], 0.0, f[2] + 0.3};
   }
}
