package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveMotion;

public final class ScrollVeilOfNightMotion implements CloverMoveMotion {
   public static final double RADIUS = 5.0;
   public static final int EMERGE = 12;
   public static final int POUR = 14;
   public static final int RISE = 24;
   public static final int CLOSED = 38;
   public static final int FALL = 158;
   public static final int FALL_TICKS = 16;
   public static final int GONE = 188;
   public static final double BLIND = 3.0;
   public static final double DECAL_Y = -0.011;

   private static double clamp01(double x) {
      return Math.max(0.0, Math.min(1.0, x));
   }

   private static double smooth(double x) {
      double t = clamp01(x);
      return t * t * (3.0 - 2.0 * t);
   }

   public static double wallShare(double tick) {
      double up = clamp01((tick - 24.0) / 14.0);
      double down = clamp01((tick - 158.0) / 16.0);
      return up * up * (3.0 - 2.0 * up) * (1.0 - down * down);
   }

   public static double glowScale(double tick) {
      double beat = 0.08 * Math.max(0.0, 1.0 - Math.abs(tick - 40.0) / 6.0);
      return (0.55 + 0.45 * smooth((tick - 24.0) / 14.0)) * (1.0 - beat - 0.0125 * (1.0 + Math.sin(tick / 7.0))) * (1.0 - 0.6 * smooth((tick - 158.0) / 16.0));
   }

   private static double[] atAnchor(CloverMoveMotion.Context ctx, double ox, double oy, double oz) {
      if (ctx.env() instanceof VeilOfNightEnv ve) {
         double[] a = ve.veilAnchor();
         if (a != null) {
            return new double[]{a[0] + ox, a[1] + oy, a[2] + oz};
         }
      }

      return new double[]{ox, oy, oz};
   }

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context ctx) {
      double tick = ctx.start() + t;

      return switch (fn) {
         case "ground" -> atAnchor(ctx, 0.0, -0.011, 0.0);
         case "dome" -> atAnchor(ctx, 0.0, 0.0, 0.0);
         case "feet" -> atAnchor(ctx, 0.0, 0.06, 0.0);
         case "crown" -> atAnchor(ctx, 0.0, 4.9, 0.0);
         case "dusk" -> atAnchor(ctx, 0.0, 1.5, 0.0);
         case "middle" -> atAnchor(ctx, 0.0, 1.2, 0.0);
         case "low" -> atAnchor(ctx, 0.0, 0.4, 0.0);
         case "front" -> {
            double s = wallShare(tick);
            yield atAnchor(ctx, 0.0, 5.0 * Math.sin((Math.PI / 2) * s), 0.0);
         }
         case "glow" -> tick > 188.0 ? null : atAnchor(ctx, 0.0, 0.036, 0.0);
         case "blind" -> {
            if (!(tick < 38.0) && !(tick >= 158.0)) {
               if (ctx.env() instanceof VeilOfNightEnv ve) {
                  yield ve.veilBlindEye();
               } else {
                  double[] h = ctx.anchor("target_head", tick);
                  yield h[0] * h[0] + h[1] * h[1] + h[2] * h[2] <= 25.0 ? h : null;
               }
            } else {
               yield null;
            }
         }
         default -> throw new IllegalArgumentException("no scroll_veil_of_night motion function " + fn);
      };
   }

   @Override
   public double scale(String fn, double t, CloverMoveMotion.Context ctx) {
      if ("glowScale".equals(fn)) {
         return glowScale(ctx.start() + t);
      } else {
         throw new IllegalArgumentException("no scroll_veil_of_night scale function " + fn);
      }
   }
}
