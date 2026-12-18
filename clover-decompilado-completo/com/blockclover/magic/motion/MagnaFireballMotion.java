package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.skill.SkillCueState;

public final class MagnaFireballMotion implements CloverMoveMotion {
   static final double CHUNK_G = 0.06;
   static final double CHUNK_REST = 0.14;
   static final double SHED_G = 0.034;
   static final double SHED_DRAG = 4.0;

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context ctx) {
      return switch (fn) {
         case "ball" -> ball(t, ctx);
         case "chunk" -> chunk(t, ctx);
         case "shed" -> shed(t, ctx);
         case "heelDirection" -> heelDirection(ctx);
         default -> throw new IllegalArgumentException("magna_exploding_fireball.motion.js exports no " + fn);
      };
   }

   public static double[] heelDirection(CloverMoveMotion.Context ctx) {
      SkillCueState cue = ctx.kitInstance();
      if (cue == null) {
         return new double[]{0.0, 0.0, -1.0};
      } else {
         double dx = cue.number("dirX", 0.0);
         double dz = cue.number("dirZ", -1.0);
         double len = Math.hypot(dx, dz);
         return len > 1.0E-6 ? new double[]{dx / len, 0.0, dz / len} : new double[]{0.0, 0.0, -1.0};
      }
   }

   public static double fireFront(double age) {
      return 1.0 + 3.7 * (1.0 - StrictMath.exp(-Math.max(0.0, age) / 7.0));
   }

   static double[] ball(double t, CloverMoveMotion.Context ctx) {
      double hover = ctx.params().num("hover", 0.3);
      double travel = ctx.beat("travel");
      double impact = ctx.beat("impact");
      double span = Math.max(1.0, impact - travel);
      double reach = ctx.params().num("reach", 0.0);
      double[] a0 = held(travel, ctx, hover, reach);
      double[] b = ctx.anchor("target", impact);
      double y0 = a0[1];
      double tick = ctx.start() + t;
      if (tick <= travel) {
         return held(tick, ctx, hover, reach);
      } else {
         double u = Math.min(1.0, (tick - travel) / span);
         return new double[]{
            a0[0] + (b[0] - a0[0]) * u, y0 + (b[1] - y0) * u + 4.0 * u * (1.0 - u) * ctx.params().num("arc", 0.15), a0[2] + (b[2] - a0[2]) * u
         };
      }
   }

   private static double[] held(double at, CloverMoveMotion.Context ctx, double hover, double reach) {
      CloverMoveCore.Frame f = ctx.frame("hand", at);
      return new double[]{f.at()[0] - f.up()[0] * reach, f.at()[1] + hover - f.up()[1] * reach, f.at()[2] - f.up()[2] * reach};
   }

   public static double arcLand(CloverMoveDef.Params p) {
      double vy = p.num("vy", 0.0);
      double y0 = p.num("y0", 0.0);
      return (vy + StrictMath.sqrt(vy * vy + 0.12 * (y0 - 0.14))) / 0.06;
   }

   public static double[] arc(double t, CloverMoveDef.Params p) {
      double a = p.num("a", 0.0);
      double v = p.num("v", 0.0);
      double vy = p.num("vy", 0.0);
      double y0 = p.num("y0", 0.0);
      double tt = Math.max(0.0, Math.min(t, arcLand(p)));
      return new double[]{StrictMath.cos(a) * v * tt, Math.max(0.14, y0 + vy * tt - 0.03 * tt * tt), StrictMath.sin(a) * v * tt};
   }

   static double[] chunk(double t, CloverMoveMotion.Context ctx) {
      double tick = ctx.start() + t;
      double[] f = ctx.anchor("target_feet", tick);
      double[] o = arc(tick - ctx.beat("impact"), ctx.params());
      return new double[]{f[0] + o[0], f[1] + o[1], f[2] + o[2]};
   }

   static double[] shed(double t, CloverMoveMotion.Context ctx) {
      double[] a = ball(0.0, ctx);
      double[] b = ball(0.25, ctx);
      double[] v = new double[]{(b[0] - a[0]) * 4.0, (b[1] - a[1]) * 4.0, (b[2] - a[2]) * 4.0};
      double sp = CloverMoveCore.hypot(v[0], v[1], v[2]);
      if (sp == 0.0 || Double.isNaN(sp)) {
         sp = 1.0;
      }

      double[] d = new double[]{v[0] / sp, v[1] / sp, v[2] / sp};
      double hl = CloverMoveCore.hypot(d[0], d[2]);
      if (hl == 0.0 || Double.isNaN(hl)) {
         hl = 1.0;
      }

      double side = ctx.params().num("side", 0.0);
      double up = ctx.params().num("up", 0.0);
      double tt = Math.max(0.0, t);
      double g = 4.0 * (1.0 - StrictMath.exp(-tt / 4.0));
      double carry = Math.min(0.25 * sp, 0.6);
      double floor = ctx.anchor("target_feet", ctx.start() + tt)[1] + 0.1;
      return new double[]{
         a[0] + (d[0] * carry - d[2] / hl * side) * g,
         Math.max(floor, a[1] + (d[1] * carry + up) * g - 0.017 * tt * tt),
         a[2] + (d[2] * carry + d[0] / hl * side) * g
      };
   }
}
