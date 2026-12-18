package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveMotion;

public final class ScrollFallingBellMotion implements CloverMoveMotion {
   public static final double RANGE = 16.0;
   public static final double RADIUS = 2.5;
   public static final double DAMAGE = 16.0;
   public static final double TOLL_RADIUS = 5.0;
   public static final int STAGGER = 10;
   public static final int IMMUNE = 40;
   public static final int SHADOW_LEAD = 24;
   public static final int LOCK_LEAD = 8;
   public static final int FALL = 18;
   public static final int TOLL_DELAY = 10;
   public static final int TOLL_TELL = 10;
   public static final int STAND = 60;
   public static final double BELL_H = 5.0;
   public static final double BELL_R = 2.0;
   public static final double SKY_Y = 10.8;
   public static final double SINK = 0.16;
   public static final int TIP = 7;
   public static final int PIECES_LIE = 30;

   private static double lockTick(CloverMoveMotion.Context ctx) {
      return ctx.beat("impact") - 8.0;
   }

   public static double shadowTick(double impact) {
      return impact - 24.0;
   }

   public static double fallTick(double impact) {
      return impact - 18.0;
   }

   public static double tollTick(double impact) {
      return impact + 10.0;
   }

   public static double breakTick(double impact) {
      return impact + 60.0;
   }

   private static double skyHeight(CloverMoveMotion.Context ctx) {
      if (ctx.env() instanceof FallingBellEnv env) {
         double h = env.bellSkyHeight();
         if (Double.isFinite(h) && h > 0.0) {
            return h;
         }
      }

      return 10.8;
   }

   public static double[] spotAt(double tick, CloverMoveMotion.Context ctx) {
      if (ctx.env() instanceof FallingBellEnv env) {
         double[] spot = env.bellSpot();
         if (spot != null) {
            return new double[]{spot[0], spot[1], spot[2]};
         }
      }

      double k = Math.min(tick, lockTick(ctx));
      double[] p = ctx.anchor("target_feet", k);
      double d = Math.hypot(p[0], p[2]);
      double s = d > 16.0 ? 16.0 / d : 1.0;
      return new double[]{p[0] * s, 0.0, p[2] * s};
   }

   private static double[] headingAt(double tick, CloverMoveMotion.Context ctx) {
      if (ctx.env() instanceof FallingBellEnv env) {
         double[] h = env.bellHeading();
         if (h != null) {
            return new double[]{h[0], 0.0, h[1]};
         }
      }

      double[] c = spotAt(tick, ctx);
      double d = Math.hypot(c[0], c[2]);
      return d > 1.0E-6 ? new double[]{c[0] / d, 0.0, c[2] / d} : new double[]{0.0, 0.0, -1.0};
   }

   private static double[] lift(double tick, CloverMoveMotion.Context ctx, double y) {
      double[] c = spotAt(tick, ctx);
      return new double[]{c[0], c[1] + y, c[2]};
   }

   public static double bellY(double tick, double impact, double skyH) {
      double shadow = shadowTick(impact);
      double fall = fallTick(impact);
      if (tick < shadow) {
         return Double.NaN;
      } else if (tick < fall) {
         return skyH + 0.12 * Math.sin((tick - shadow) * 0.9);
      } else if (tick < impact) {
         double u = (tick - fall) / 18.0;
         return skyH * (1.0 - u * u);
      } else {
         double a = tick - impact;
         return a < 1.0 ? -0.256 * a : (a < 3.0 ? -0.16 * (1.6 - 0.3 * (a - 1.0)) : -0.16);
      }
   }

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context ctx) {
      double tick = ctx.start() + t;
      double impact = ctx.beat("impact");

      return switch (fn) {
         case "heading" -> headingAt(tick, ctx);
         case "spot" -> spotAt(tick, ctx);
         case "tell" -> lift(tick, ctx, 0.016);
         case "tollTell" -> lift(tick, ctx, 0.019);
         case "shadow" -> lift(tick, ctx, 0.012);
         case "crater" -> lift(tick, ctx, 0.009);
         case "bell" -> {
            double y = bellY(tick, impact, skyHeight(ctx));
            yield Double.isNaN(y) ? null : lift(tick, ctx, y);
         }
         case "sky" -> lift(tick, ctx, skyHeight(ctx) + 3.0);
         case "crown" -> !(tick < fallTick(impact)) && !(tick >= impact) ? lift(tick, ctx, bellY(tick, impact, skyHeight(ctx)) + 5.0) : null;
         case "waist" -> lift(tick, ctx, 2.3);
         case "lip" -> lift(tick, ctx, 0.08);
         default -> throw new IllegalArgumentException("no scroll_falling_bell motion function " + fn);
      };
   }
}
