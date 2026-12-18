package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.YunoSkillRules;
import com.blockclover.skill.SkillBuild;

public final class YunoToweringTornadoMotion implements CloverMoveMotion {
   public static final double HGT = 7.5;
   public static final double RISE = 7.0;
   public static final double T_OUT = 30.0;
   public static final double T_LIFE = 44.0;
   static final double GRAV = 0.06;
   private static final double[] PICKUP = new double[]{3.0, 5.4, 7.8, 10.2, 12.6, 4.5, 5.0, 10.5};
   private static final double[] RELEASE = new double[]{28.0, 29.0, 30.0, 31.0, 32.0, 11.5, 19.5, 26.5};
   private static final double[] ARRIVE = new double[]{9.5, 11.0, 11.5, 12.5, 14.5, 16.5, 18.5, 19.0, 19.5, 22.0, 24.0, 25.5, 26.0, 26.5, 28.5, 30.5};
   private static final double[] OUTER = new double[]{3.0, 3.6, 4.4, 3.9, 4.6, 5.2, 4.3, 5.6, 4.9, 5.4, 4.5, 5.8, 5.0, 4.2, 5.5, 4.7};
   private static final double[] LEVELS = new double[]{0.8, 2.3, 3.9, 5.4, 6.8};

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context ctx) {
      if (YunoTreeMotion.isCuePath(fn)) {
         return YunoTreeMotion.evalCuePath(fn, t, ctx);
      } else if (fn.startsWith("in")) {
         return inflow(Integer.parseInt(fn.substring(2)), t, ctx);
      } else if (fn.startsWith("air")) {
         double[] p = foot(ctx);
         p[1] += LEVELS[Integer.parseInt(fn.substring(3))];
         return p;
      } else {
         return switch (fn) {
            case "foot" -> foot(ctx);
            case "yw_base_funnel_foot" -> wideScale(ctx) > 1.0 ? null : foot(ctx);
            case "yw_wide_foot" -> wideScale(ctx) > 1.0 ? foot(ctx) : null;
            case "yw_tell_ring" -> tellRing(ctx);
            case "palm" -> palm(t, ctx);
            case "debris" -> debris(t, ctx);
            default -> throw new IllegalArgumentException("yuno_towering_tornado.motion.js exports no " + fn);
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

   private static double wideScale(CloverMoveMotion.Context ctx) {
      SkillBuild skills = ctx.skills();
      return skills != null && skills.active("shepherds_wind") ? YunoSkillRules.tornadoRadiusScale(YunoSkillRules.Resolved.of(skills), true) : 1.0;
   }

   private static double[] tellRing(CloverMoveMotion.Context ctx) {
      boolean wantWide = YunoTreeMotion.boolParam(ctx, "wide");
      if (wideScale(ctx) > 1.0 != wantWide) {
         return null;
      } else {
         double[] g = foot(ctx);
         double clearance = ctx.params().num("groundClearance", 0.028);
         return new double[]{g[0], g[1] + clearance, g[2]};
      }
   }

   public static double radius(double p) {
      return 0.55 + 0.45 * p + 0.9 * p * p;
   }

   public static double[] axis(double y, double t) {
      double k = y / 7.5;
      return new double[]{0.32 * k * StrictMath.sin(0.9 * y - 0.45 * t), 0.32 * k * StrictMath.cos(0.7 * y - 0.35 * t + 1.0)};
   }

   static double[] foot(CloverMoveMotion.Context ctx) {
      double[] g = ctx.anchor("target_feet", ctx.beat("travel"));
      g[1] = YunoGroundMotion.surface(ctx, g[0], g[2], ctx.env().standY(g[1]));
      return g;
   }

   static double[] palm(double t, CloverMoveMotion.Context ctx) {
      CloverMoveCore.Frame f = ctx.frame("hand", ctx.start() + t);
      double hover = 0.12;
      double reach = 0.3;
      return new double[]{f.at()[0] - f.up()[0] * reach, f.at()[1] + hover - f.up()[1] * reach, f.at()[2] - f.up()[2] * reach};
   }

   private static double pickup(double i) {
      return PICKUP[(int)i];
   }

   private static double letGo(double i) {
      return RELEASE[(int)i];
   }

   private static double[] carried(double i, double tt) {
      double p = Math.max(0.0, Math.min(1.0, (tt - pickup(i)) / 30.0));
      double y = 0.15 + 6.0 * p;
      double a = 2.5 * i + 0.62 * (tt - pickup(i));
      double[] ax = axis(y, tt);
      double r = 1.15 * radius(y / 7.5) + 0.15;
      return new double[]{ax[0] + r * StrictMath.cos(a), y, ax[1] + r * StrictMath.sin(a)};
   }

   static double[] debris(double t, CloverMoveMotion.Context ctx) {
      double[] g = foot(ctx);
      double s = wideScale(ctx);
      int i = (int)ctx.params().num("i", 0.0);
      double age = ctx.start() + t - ctx.beat("travel");
      double go = letGo(i);
      double[] p = carried(i, Math.min(age, go));
      if (age <= go) {
         return new double[]{g[0] + p[0] * s, g[1] + p[1], g[2] + p[2] * s};
      } else {
         double[] q = carried(i, go - 0.5);
         return YunoGroundMotion.flight(
            ctx,
            new double[]{g[0] + p[0] * s, g[1] + p[1], g[2] + p[2] * s},
            new double[]{1.1 * (p[0] - q[0]) * s, 2.0 * (p[1] - q[1]), 1.1 * (p[2] - q[2]) * s},
            0.06,
            0.15,
            age - go,
            g[1]
         );
      }
   }

   private static double[] inflow(int j, double t, CloverMoveMotion.Context c) {
      double outer = OUTER[j];
      double duration = 2.5 * outer;
      double age = c.start() + t - c.beat("travel") - (ARRIVE[j] - duration);
      if (!(age < 0.0) && !(age > duration)) {
         double r = outer - (outer - (1.04 * radius(0.0) + 0.12)) * Math.pow(Math.max(0.0, age) / duration, 1.4);
         if (r < 1.8) {
            return null;
         } else {
            double a = 2.39996 * j + 1.6 * Math.log(outer / r) + 0.35 * (1.0 / r - 1.0 / outer);
            double s = wideScale(c);
            double[] g = foot(c);
            double x = g[0] + r * s * Math.cos(a);
            double z = g[2] + r * s * Math.sin(a);
            return new double[]{x, YunoGroundMotion.surface(c, x, z, g[1]) + 0.12, z};
         }
      } else {
         return null;
      }
   }
}
