package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;

public final class LuckBootsMotion implements CloverMoveMotion {
   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context ctx) {
      if (LuckSkillMotion.handlesPath(fn)) {
         return LuckSkillMotion.skillPath(fn, t, ctx);
      } else {
         return switch (fn) {
            case "ground" -> ground(t, ctx);
            case "print" -> print(t, ctx);
            case "sole" -> sole(t, ctx);
            case "shinR" -> onLeg(ctx, "right_leg", ctx.start() + t, 0.5);
            case "shinL" -> onLeg(ctx, "left_leg", ctx.start() + t, 0.5);
            case "trail" -> trail(t, ctx);
            default -> throw new IllegalArgumentException("luck_thunder_god_boots.motion.js exports no " + fn);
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

   private static double[] onLeg(CloverMoveMotion.Context ctx, String leg, double tick, double down) {
      CloverMoveCore.Frame f = ctx.frame(leg, tick);
      return new double[]{f.at()[0] - f.up()[0] * down, f.at()[1] - f.up()[1] * down, f.at()[2] - f.up()[2] * down};
   }

   private static double travel(CloverMoveDef.Params p, double tick) {
      double stop = p.num("stop", 0.0);
      double until = p.num("until", 0.0);
      double from = p.num("from", 0.0);
      double v = p.num("v", 0.0);
      double u = stop > 0.0 ? Math.min(1.0, Math.max(0.0, (tick - until) / stop)) : 0.0;
      return v * Math.max(0.0, Math.min(tick, until) - from) + v * stop * 0.5 * (1.0 - (1.0 - u) * (1.0 - u));
   }

   private static double[] ground(double t, CloverMoveMotion.Context ctx) {
      return new double[]{0.0, 0.0, travel(ctx.params(), ctx.start() + t)};
   }

   private static double[] print(double t, CloverMoveMotion.Context ctx) {
      CloverMoveDef.Params p = ctx.params();
      double tick = ctx.start() + t;
      double at = p.num("at", 0.0);
      double until = p.num("until", 0.0);
      if (!(tick < at) && !(tick >= until)) {
         double age = (tick - at) % p.num("period", 1.0);
         return age >= p.num("life", 0.0) ? null : new double[]{p.num("x", 0.0), 0.035, p.num("z", 0.0) + p.num("v", 0.0) * age};
      } else {
         return null;
      }
   }

   private static double[] sole(double t, CloverMoveMotion.Context ctx) {
      CloverMoveDef.Params p = ctx.params();
      double[] s = onLeg(ctx, p.str("leg", "right_leg"), ctx.start() + t, 0.75);
      return s[1] > p.num("lift", 0.0) ? null : new double[]{s[0], Math.max(0.03, s[1]), s[2]};
   }

   private static double[] trail(double t, CloverMoveMotion.Context ctx) {
      CloverMoveDef.Params p = ctx.params();
      double tick = ctx.start() + t;
      double from = p.num("from", 0.0);
      double step = p.num("step", 1.0);
      return new double[]{0.0, 0.0, travel(p, tick) - travel(p, from + step * Math.floor((tick - from) / step))};
   }
}
