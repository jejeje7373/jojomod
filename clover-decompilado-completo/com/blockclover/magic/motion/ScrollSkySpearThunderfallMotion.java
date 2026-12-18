package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.relic.spell.SkySpearThunderfallRules;

public final class ScrollSkySpearThunderfallMotion implements CloverMoveMotion {
   private static final double DECAL_Y = 0.02;

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context ctx) {
      double k = ctx.start() + t;
      SkySpearEnv live = ctx.env() instanceof SkySpearEnv e ? e : null;
      double cloud = live != null ? live.skySpearCloudY() : 11.0;

      return switch (fn) {
         case "spot" -> at(k, ctx, live);
         case "tell" -> !(k < 20.0) && !(k > 40.0) ? lift(at(k, ctx, live), 0.014) : null;
         case "light" -> lift(at(k, ctx, live), 0.006);
         case "scorch" -> lift(at(k, ctx, live), 0.02);
         case "ring" -> lift(at(k, ctx, live), 0.028);
         case "air" -> lift(at(k, ctx, live), 0.15);
         case "sky" -> lift(at(k, ctx, live), cloud + 1.2);
         case "eye" -> lift(at(k, ctx, live), cloud);
         case "spear" -> {
            double u = (k - 38.0) / 2.0;
            yield !(u < 0.0) && !(k > 52.0) ? lift(at(k, ctx, live), cloud * Math.pow(1.0 - Math.min(1.0, u), 1.6)) : null;
         }
         default -> throw new IllegalArgumentException("no motion function " + fn);
      };
   }

   @Override
   public CloverMoveMotion.Span span(String fn, double t, CloverMoveMotion.Context ctx) {
      SkySpearEnv live = ctx.env() instanceof SkySpearEnv e ? e : null;
      double cloud = live != null ? live.skySpearCloudY() : 11.0;

      return switch (fn) {
         case "skyLine" -> new CloverMoveMotion.Span(new double[]{0.0, 0.0, 0.0}, new double[]{0.0, cloud, 0.0}, Double.NaN);
         case "callLine" -> new CloverMoveMotion.Span(new double[]{0.0, 0.1, 0.0}, new double[]{0.0, 6.1, 0.0}, Double.NaN);
         default -> throw new IllegalArgumentException("no span function " + fn);
      };
   }

   private static double[] at(double tick, CloverMoveMotion.Context ctx, SkySpearEnv live) {
      if (live != null) {
         double[] p = live.skySpearSpot();
         if (p != null) {
            return p;
         }
      }

      double k = Math.min(tick, 32.0);
      double[] now = ctx.anchor("target_feet", k);
      double[] before = ctx.anchor("target_feet", k - 3.0);
      return SkySpearThunderfallRules.inRange(new double[]{0.0, 0.0, 0.0}, SkySpearThunderfallRules.led(now, before));
   }

   private static double[] lift(double[] p, double dy) {
      return new double[]{p[0], p[1] + dy, p[2]};
   }
}
