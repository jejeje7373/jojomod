package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveMotion;

public final class YunoSwiftWhiteHawkMotion implements CloverMoveMotion {
   static final double RAKE_PAST = 2.0;
   public static final double HOVER = 2.5;
   static final double RISE = 5.0;
   static final double CIRCLE = 15.0;
   private static final double ORBIT = 2.2;
   private static final double TOP = 1.3;
   private static final double AHEAD = 0.7;
   private static final double A0 = -Math.PI * 7.0 / 12.0;
   private static final double EASE = 1.5;
   private static final double MID = 0.9;
   private static final double TILT = 0.5;
   private static final double HIGH = -Math.PI / 6;
   private static final double CLIMB_AT = 0.76;
   private static final double LIFT = 3.0;
   private static final double DIVE = 1.07;
   private static final double[] NEST = new double[]{0.1, 1.05, 0.25};
   private static final double[] DRIFT = new double[]{0.12, 0.25, 0.4};
   private static final double SLIP = 0.07;
   private static final double SNAP = 2.5;
   private static final double STEP = 1.0E-4;
   private static final double[] C0 = circle(0.0);
   private static final double[] C1 = circle(1.0E-4);
   private static final double[] CZ = circle(0.9999);
   private static final double[] APEX = circle(1.0);
   private static final double[] KICK = kick();
   private static final double[] ENTER = new double[]{
      (C1[0] - C0[0]) / 1.0E-4 * 1.5 / 15.0, (C1[1] - C0[1]) / 1.0E-4 * 1.5 / 15.0, (C1[2] - C0[2]) / 1.0E-4 * 1.5 / 15.0
   };
   private static final double[][] TORN = new double[][]{
      {-0.35, 1.2, 0.0, -0.1, 0.42, -0.24},
      {0.3, 2.0, 1.0, 0.13, 0.5, -0.27},
      {0.0, 3.2, 1.0, -0.04, 0.46, -0.33},
      {-0.5, 2.6, 2.0, -0.17, 0.38, -0.2},
      {0.45, 4.0, 2.0, 0.09, 0.41, -0.25}
   };
   private static final double[] TEAR = new double[]{1.0, 2.6, 4.2};

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context ctx) {
      if (YunoTreeMotion.isCuePath(fn)) {
         return YunoTreeMotion.evalCuePath(fn, t, ctx);
      } else {
         return switch (fn) {
            case "hawk" -> hawk(t, ctx);
            case "apex" -> raised(APEX, ctx, ctx.env().hawkLiftCorrection(ctx.beat("travel")));
            case "rake" -> ground(ctx, 0.0, 2.0);
            case "ground" -> ground(ctx, 0.0, 0.0);
            case "tear0", "tear1", "tear2" -> ground(ctx, 0.0, TEAR[fn.charAt(4) - '0']);
            case "heading" -> {
               double at = ctx.beat("impact") - ctx.start();
               double[] a = hawk(at - 0.25, ctx);
               double[] b = hawk(at, ctx);
               double x = b[0] - a[0];
               double z = b[2] - a[2];
               double l = Math.hypot(x, z);
               yield l > 1.0E-9 ? new double[]{x / l, 0.0, z / l} : new double[]{0.0, 0.0, -1.0};
            }
            case "chunk" -> {
               double[] v = TORN[(int)ctx.params().num("i", 0.0)];
               double[] g = ground(ctx, v[0], v[1]);
               yield YunoGroundMotion.flight(
                  ctx,
                  new double[]{g[0], g[1] + 0.12, g[2]},
                  new double[]{v[3], v[4], v[5]},
                  0.06,
                  0.12,
                  Math.max(0.0, ctx.start() + t - ctx.beat("impact") - v[2]),
                  g[1]
               );
            }
            default -> throw new IllegalArgumentException("yuno_swift_white_hawk.motion.js exports no " + fn);
         };
      }
   }

   @Override
   public double scale(String fn, double t, CloverMoveMotion.Context ctx) {
      return YunoTreeMotion.evalCueScale(fn, t, ctx);
   }

   @Override
   public CloverMoveMotion.Look look(String fn, double t, CloverMoveMotion.Context ctx) {
      return YunoTreeMotion.evalCueLook(fn, t, ctx);
   }

   private static double[] kick() {
      double[] d = new double[]{APEX[0] - CZ[0], APEX[1] - CZ[1], APEX[2] - CZ[2]};
      double n = CloverMoveCore.hypot(d[0], d[1], d[2]);
      return new double[]{d[0] / n, d[1] / n, d[2] / n};
   }

   private static double[] bez(double[] a, double[] b, double[] c, double[] d, double u) {
      double v = 1.0 - u;
      double[] out = new double[3];

      for (int i = 0; i < 3; i++) {
         out[i] = v * v * v * a[i] + 3.0 * v * v * u * b[i] + 3.0 * v * u * u * c[i] + u * u * u * d[i];
      }

      return out;
   }

   private static double clamp01(double v) {
      return Math.min(1.0, Math.max(0.0, v));
   }

   private static double base(double x) {
      return 0.9 + 0.5 * StrictMath.cos((-Math.PI * 7.0 / 12.0) + (Math.PI * 2) * x - (-Math.PI / 6));
   }

   private static double[] circle(double w) {
      double a = (-Math.PI * 7.0 / 12.0) + (Math.PI * 2) * w;
      double v = clamp01((w - 0.85) / 0.15);
      double c = clamp01((w - 0.76) / 0.24);
      double r = 2.2 - 0.9000000000000001 * v * v * (2.0 - v);
      double y = 2.5 + base(w) + (3.0 - base(1.0)) * (c * c * (3.0 - 2.0 * c) - 1.07 * (c * c * c - c * c));
      return new double[]{-r * StrictMath.sin(a), y, -0.7 - r * StrictMath.cos(a)};
   }

   private static double[] raised(double[] p, CloverMoveMotion.Context ctx, double correction) {
      return new double[]{p[0], p[1] + ctx.env().feetY() + correction, p[2]};
   }

   static double[] hawk(double t, CloverMoveMotion.Context ctx) {
      double tick = ctx.start() + t;
      double travel = ctx.beat("travel");
      double impact = ctx.beat("impact");
      double e = travel - 15.0;
      double f = e - 5.0;
      if (tick <= f) {
         double u = (f - tick) / (f - ctx.beat("release"));
         double k = u * u;
         return raised(new double[]{NEST[0] - DRIFT[0] * k, NEST[1] - DRIFT[1] * k, NEST[2] - DRIFT[2] * k}, ctx, 0.0);
      } else if (tick <= e) {
         double q = (tick - f) / 5.0;
         double k = 0.8333333333333334;
         return raised(
            bez(
               NEST,
               new double[]{NEST[0] + 0.5, NEST[1] + 0.3, NEST[2] + 1.5},
               new double[]{C0[0] - ENTER[0] * k, C0[1] - ENTER[1] * k, C0[2] - ENTER[2] * k},
               C0,
               q * q
            ),
            ctx,
            q * q * ctx.env().hawkLiftCorrection(tick)
         );
      } else if (tick <= travel) {
         return raised(circle(1.0 - StrictMath.pow(1.0 - (tick - e) / 15.0, 1.5)), ctx, ctx.env().hawkLiftCorrection(tick));
      } else {
         double[] g = ctx.anchor("target", travel);
         double[] a = raised(APEX, ctx, ctx.env().hawkLiftCorrection(travel));
         double s = Math.min(1.0, (tick - travel) / (impact - travel));
         double u = 0.07 * s + 0.9299999999999999 * StrictMath.pow(s, 2.5);
         double l = CloverMoveCore.hypot(g[0] - a[0], g[1] - a[1], g[2] - a[2]);
         return bez(
            a,
            new double[]{a[0] + 0.3 * l * KICK[0], a[1] + 0.3 * l * KICK[1], a[2] + 0.3 * l * KICK[2]},
            new double[]{g[0], g[1] + 0.02 * l + 0.9 * Math.max(0.0, 1.2 - g[1]), g[2] + 0.5 * l},
            g,
            u
         );
      }
   }

   private static double[] ground(CloverMoveMotion.Context c, double across, double past) {
      double[] p = c.anchor("target_feet", c.beat("travel"));
      double x = p[0] + across;
      double z = p[2] - past;
      return new double[]{x, YunoGroundMotion.surface(c, x, z, c.env().standY(p[1])), z};
   }
}
