package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.skill.SkillCueState;
import java.util.ArrayList;
import java.util.List;

public final class MagnaCinderStepFxMotion implements CloverMoveMotion {
   public static final double TRAVEL = 5.0;
   private static final double SHIN = 0.75;
   private static final double[] NONE = new double[]{0.0, 0.0, 0.0};

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context ctx) {
      return switch (fn) {
         case "ride" -> ride(t, ctx);
         case "rearBoot" -> boot(ctx, "right_leg", ctx.start() + t, 0.0, 1.5, -1.0);
         case "leadBoot" -> boot(ctx, "left_leg", ctx.start() + t, 0.0, 1.5, -1.0);
         case "toe" -> boot(ctx, "right_leg", ctx.start() + t, 0.0, 1.5, 2.5);
         case "launch" -> {
            double[] p = boot(ctx, "right_leg", ctx.beat("travel"), 0.0, 0.0, -1.5);
            yield new double[]{p[0], 0.06, p[2]};
         }
         case "feet" -> ground(ctx, ctx.start() + t, 0.04);
         case "wake" -> ground(ctx, ctx.start() + t - 0.6, 0.12);
         case "stop" -> stop(ctx);
         case "scorchAt" -> scorchAt(t, ctx);
         case "soloTrail" -> soloTrail(t, ctx);
         case "soloEmber" -> soloEmber(t, ctx);
         case "underEye" -> underEye(t, ctx);
         default -> throw new IllegalArgumentException("magna_cinder_step_fx.motion.js exports no " + fn);
      };
   }

   static double[] ride(double k, CloverMoveMotion.Context ctx) {
      double from = ctx.beat("travel");
      double to = ctx.beat("impact");
      double done = at(k, from, to);
      double length = 5.0 + Math.max(0.0, ctx.params().num("travel_add_blocks", 0.0));
      double turn = ctx.params().num("turn_deg", 0.0) * Math.PI / 180.0;
      if (Math.abs(turn) < 1.0E-9) {
         return new double[]{0.0, 0.0, -length * done};
      } else {
         double r = at(to - 4.0, from, to);
         double share = Math.min(done, r) / r;
         double bend = turn * share;
         double radius = length * r / turn;
         double rest = length * Math.max(0.0, done - r);
         return new double[]{radius * (1.0 - Math.cos(bend)) + rest * Math.sin(bend), 0.0, -radius * Math.sin(bend) - rest * Math.cos(bend)};
      }
   }

   private static double at(double t, double from, double to) {
      return 1.0 - Math.pow(1.0 - Math.max(0.0, Math.min(1.0, (t - from) / (to - from))), 2.2);
   }

   private static double[] carried(CloverMoveMotion.Context ctx, double tick) {
      double end = ctx.beat("impact");
      double[] r = ride(end, ctx);
      double[] g0 = gap(ctx, 0.0);
      double[] g1 = gap(ctx, end);
      return Math.hypot(g1[0] - g0[0] - r[0], g1[1] - g0[1] - r[2]) < 0.5 * Math.hypot(r[0], r[2]) ? ride(tick, ctx) : NONE;
   }

   private static double[] gap(CloverMoveMotion.Context ctx, double t) {
      double[] b = ctx.anchor("book", t);
      double[] c = ctx.frame("chest", t).at();
      return new double[]{b[0] - c[0], b[2] - c[2]};
   }

   private static double[] boot(CloverMoveMotion.Context ctx, String leg, double tick, double x, double y, double z) {
      CloverMoveCore.Frame f = ctx.frame(leg, tick);
      double[] c = carried(ctx, tick);
      double[] out = new double[3];

      for (int n = 0; n < 3; n++) {
         out[n] = f.at()[n] + c[n] + (f.right()[n] * x + f.up()[n] * y + f.forward()[n] * z) / 16.0 - f.up()[n] * 0.75;
      }

      return out;
   }

   private static double[] ground(CloverMoveMotion.Context ctx, double tick, double y) {
      double[] a = ctx.frame("left_leg", tick).at();
      double[] b = ctx.frame("right_leg", tick).at();
      double[] c = carried(ctx, tick);
      double x = (a[0] + b[0]) / 2.0 + c[0];
      double z = (a[2] + b[2]) / 2.0 + c[2];
      double floor = ctx.env().groundY(x, z, (a[1] + b[1]) / 2.0 - 0.75 + 0.5);
      return new double[]{x, floor + y, z};
   }

   private static double[] stop(CloverMoveMotion.Context ctx) {
      return ground(ctx, ctx.beat("impact"), 0.02);
   }

   private static double[] scorchAt(double t, CloverMoveMotion.Context ctx) {
      SkillCueState row = ctx.kitInstance();
      if (row == null) {
         return stop(ctx);
      } else {
         return "0".equals(row.text("floored", "1")) ? null : ctx.anchor("target_feet", ctx.start() + t);
      }
   }

   private static List<MagnaCinderStepFxMotion.Row> soloRows(CloverMoveMotion.Context ctx) {
      double end = ctx.beat("impact");
      double travel = ctx.beat("travel");
      double[] r = ride(end, ctx);
      double[] c = carried(ctx, end);
      List<MagnaCinderStepFxMotion.Row> rows = new ArrayList<>();
      if (c[0] == r[0] && c[2] == r[2]) {
         double[] a = ctx.frame("left_leg", travel).at();
         double[] b = ctx.frame("right_leg", travel).at();

         for (double i = travel; i < end; i++) {
            double[] p = soloAt(ctx, a, b, i);
            double[] q = soloAt(ctx, a, b, i + 1.0);
            double len = Math.hypot(q[0] - p[0], q[2] - p[2]);
            if (len > 1.0E-6) {
               rows.add(
                  new MagnaCinderStepFxMotion.Row(
                     i, new double[]{(p[0] + q[0]) / 2.0, (p[1] + q[1]) / 2.0, (p[2] + q[2]) / 2.0}, (q[0] - p[0]) / len, (q[2] - p[2]) / len, len
                  )
               );
            }
         }

         return rows;
      } else {
         return rows;
      }
   }

   private static double[] soloAt(CloverMoveMotion.Context ctx, double[] a, double[] b, double tick) {
      double[] p = ride(tick, ctx);
      return new double[]{(a[0] + b[0]) / 2.0 + p[0], 0.0, (a[2] + b[2]) / 2.0 + p[2]};
   }

   private static double[] soloTrail(double t, CloverMoveMotion.Context ctx) {
      List<MagnaCinderStepFxMotion.Row> rows = soloRows(ctx);
      int k = (int)ctx.params().num("k", -1.0);
      double along = ctx.params().num("along", 0.0);
      if (k >= 0 && k < rows.size()) {
         MagnaCinderStepFxMotion.Row row = rows.get(k);
         return ctx.start() + t >= row.from() + 0.5
            ? new double[]{row.pos()[0] + row.dirX() * along, row.pos()[1] + 0.02, row.pos()[2] + row.dirZ() * along}
            : null;
      } else {
         return null;
      }
   }

   private static double[] soloEmber(double t, CloverMoveMotion.Context ctx) {
      double tick = ctx.start() + t;
      int step = (int)Math.floor(4.0 * tick);
      List<MagnaCinderStepFxMotion.Row> rows = new ArrayList<>();
      double sum = 0.0;

      for (MagnaCinderStepFxMotion.Row r : soloRows(ctx)) {
         if (r.from() + 0.5 <= tick) {
            rows.add(r);
            sum += r.len();
         }
      }

      double at = CloverMoveCore.hash01(step, 7, 331) * sum;
      MagnaCinderStepFxMotion.Row pick = null;

      for (MagnaCinderStepFxMotion.Row rx : rows) {
         if (at < rx.len()) {
            pick = rx;
            break;
         }

         at -= rx.len();
      }

      if (pick == null) {
         return null;
      } else {
         double along = (CloverMoveCore.hash01(step, 11, 331) - 0.5) * pick.len();
         return new double[]{pick.pos()[0] + pick.dirX() * along, pick.pos()[1] + 0.1, pick.pos()[2] + pick.dirZ() * along};
      }
   }

   private static double[] underEye(double t, CloverMoveMotion.Context ctx) {
      double tick = ctx.start() + t;
      double[] at = ground(ctx, tick, 0.8);
      double[] f = ctx.frame("chest", tick).forward();
      double l = Math.hypot(f[0], f[2]);
      if (l == 0.0) {
         l = 1.0;
      }

      return new double[]{at[0] + 1.1 * f[0] / l, at[1], at[2] + 1.1 * f[2] / l};
   }

   private record Row(double from, double[] pos, double dirX, double dirZ, double len) {
   }
}
