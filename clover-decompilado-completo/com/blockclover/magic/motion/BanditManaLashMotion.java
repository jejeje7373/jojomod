package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveMotion;
import java.util.function.DoubleFunction;
import org.jspecify.annotations.Nullable;

public final class BanditManaLashMotion implements CloverMoveMotion {
   static final double REACH = 7.0;
   static final double MIN_REACH = 2.0;
   static final double START = 0.5;
   static final double HOLD = 3.0;
   static final double BACK = 6.0;
   private static final int THICK = 12;
   private static final double SP_THICK = 0.25;
   private static final double SP_THIN = 0.1875;
   private static final double DECAL_Y = -0.011;
   private static final double GRIP = 0.3;
   private static final double LIFT = 0.16;
   private static final double LEAD = 2.4;
   private static final double STEM = 1.0;
   private static final double STEM_UP = 0.87;
   private static final double RING = 0.72;
   private static final double TURNS = 2.1;
   private static final double SPIN = 1.5;
   private static final double PAY = 0.55;
   private static final double BACK_UP = 2.27;
   private static final double LAG = 0.45;
   private static final double H = 0.0625;
   private static final double DRIFT = 1.0E-4;

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context ctx) {
      return switch (fn) {
         case "bead" -> bead(t, ctx);
         case "tip" -> tip(t, ctx);
         case "crack" -> crack(t, ctx);
         case "tile" -> tile(t, ctx);
         default -> throw new IllegalArgumentException("bandit_mana_lash.motion.js exports no " + fn);
      };
   }

   private static double smooth(double x) {
      double t = Math.max(0.0, Math.min(1.0, x));
      return t * t * (3.0 - 2.0 * t);
   }

   private static double[] add(double[] a, double[] b, double k) {
      return new double[]{a[0] + b[0] * k, a[1] + b[1] * k, a[2] + b[2] * k};
   }

   private static double length(double[] v) {
      double l = CloverMoveCore.hypot(v[0], v[1], v[2]);
      return l == 0.0 ? 1.0 : l;
   }

   private static double[] unit(double[] v) {
      double l = length(v);
      return new double[]{v[0] / l, v[1] / l, v[2] / l};
   }

   private static BanditManaLashMotion.Line line(CloverMoveMotion.Context ctx) {
      double[] g = ctx.anchor("target_feet", ctx.beat("release"));
      double d = CloverMoveCore.hypot(g[0], g[2], 0.0);
      double y = ctx.env().standY(g[1]);
      double[] f = d > 1.0E-6 ? new double[]{g[0] / d, 0.0, g[2] / d} : new double[]{0.0, 0.0, -1.0};
      double len = Math.max(2.0, Math.min(7.0, d));
      return new BanditManaLashMotion.Line(f, new double[]{-f[2], 0.0, f[0]}, len, y, new double[]{f[0] * len, y, f[2] * len});
   }

   private static double[] grip(CloverMoveMotion.Context ctx, double tick) {
      CloverMoveCore.Frame p = ctx.frame("hand", tick);
      return add(p.at(), p.up(), -0.3);
   }

   private static BanditManaLashMotion.Laid laid(BanditManaLashMotion.Line l, double[] h) {
      double lead = Math.min(2.4, l.len() / 2.0);
      double[] v = add(add(new double[]{0.0, l.y() + 0.16, 0.0}, l.f(), lead), h, -1.0);
      double d1 = length(v);
      return new BanditManaLashMotion.Laid(new double[]{v[0] / d1, v[1] / d1, v[2] / d1}, d1, d1 + l.len() - lead);
   }

   @Nullable
   private static BanditManaLashMotion.Cord cord(CloverMoveMotion.Context ctx, double tick) {
      double release = ctx.beat("release");
      double travel = ctx.beat("travel");
      double impact = ctx.beat("impact");
      BanditManaLashMotion.Line l = line(ctx);
      if (!(tick < release) && !(tick >= impact + 3.0 + 6.0)) {
         double[] h = grip(ctx, tick);
         if (tick >= impact) {
            BanditManaLashMotion.Laid end = laid(l, h);
            double back = smooth((tick - impact - 3.0) / 6.0);
            return new BanditManaLashMotion.Cord(h, end.length() * (1.0 - back * back), s -> s < end.d1() ? end.down() : l.f(), l.y());
         } else {
            BanditManaLashMotion.Laid end = laid(l, grip(ctx, impact));
            double a = (tick - release) / (travel - release);
            double v = (tick - travel) / (impact - travel);
            double yaw0 = Math.PI - 13.194689145077131 * (1.0 - StrictMath.pow(Math.min(1.0, a), 1.5)) + (a > 1.0 ? 19.792033717615695 * (a - 1.0) : 0.0);
            DoubleFunction<double[]> wound = s -> {
               double b = smooth((s - 1.0 + 0.3) / 0.6);
               double yaw = yaw0 - b * Math.PI / 2.0 - Math.max(0.0, s - 1.0) / (0.72 + 0.03 * s);
               double up = 0.87 * (1.0 - b) + 0.16 * b * StrictMath.sin(yaw);
               double c = StrictMath.cos(up);
               double cy = StrictMath.cos(yaw);
               double sy = StrictMath.sin(yaw);
               return new double[]{(l.f()[0] * cy + l.r()[0] * sy) * c, StrictMath.sin(up), (l.f()[2] * cy + l.r()[2] * sy) * c};
            };
            if (v <= 0.0) {
               return new BanditManaLashMotion.Cord(h, end.length() * smooth(a / 0.55), wound, l.y());
            } else {
               double backFlat = StrictMath.cos(0.8715926535897931);
               double[] back = new double[]{-l.f()[0] * backFlat, StrictMath.sin(2.27), -l.f()[2] * backFlat};
               DoubleFunction<double[]> dir = s -> {
                  double q = Math.max(0.0, Math.min(1.0, (v - 0.45 * s / end.length()) / 0.55));
                  double e = q * q * (3.0 - 2.0 * q);
                  double[] to = s < end.d1() ? end.down() : l.f();
                  double om = StrictMath.acos(Math.max(-1.0, Math.min(1.0, back[0] * to[0] + back[1] * to[1] + back[2] * to[2])));
                  double so = StrictMath.sin(om);
                  double k = so < 1.0E-4 ? 0.0 : StrictMath.sin((1.0 - e) * om) / so;
                  double[] sw = so < 1.0E-4 ? to : add(new double[]{back[0] * k, back[1] * k, back[2] * k}, to, StrictMath.sin(e * om) / so);
                  double w = smooth(q / 0.3);
                  double[] m = add(add(new double[3], wound.apply(s), 1.0 - w), sw, w);
                  return CloverMoveCore.hypot(m[0], m[1], m[2]) < 0.001 ? sw : unit(m);
               };
               return new BanditManaLashMotion.Cord(h, end.length(), dir, l.y());
            }
         }
      } else {
         return null;
      }
   }

   private static double[] pointAt(BanditManaLashMotion.Cord c, double s) {
      double[] p = c.h();

      for (double a = 0.0; a < s; a += 0.0625) {
         double step = Math.min(0.0625, s - a);
         p = add(p, c.dir().apply(a + step / 2.0), step);
      }

      return new double[]{p[0], Math.max(c.y() + 0.16, p[1]), p[2]};
   }

   @Nullable
   private static double[] bead(double t, CloverMoveMotion.Context ctx) {
      BanditManaLashMotion.Cord c = cord(ctx, ctx.start() + t);
      double j = ctx.params().num("j0", 0.0) + ctx.params().num("dj", 0.0) * ctx.params().num("k", 0.0);
      double s = j < 12.0 ? (j + 0.5) * 0.25 : 3.0 + (j - 12.0 + 0.5) * 0.1875;
      return c != null && !(s > c.out() - 0.12) ? pointAt(c, s) : null;
   }

   @Nullable
   private static double[] tip(double t, CloverMoveMotion.Context ctx) {
      BanditManaLashMotion.Cord c = cord(ctx, ctx.start() + t);
      return c == null ? null : pointAt(c, c.out());
   }

   private static double[] crack(double t, CloverMoveMotion.Context ctx) {
      BanditManaLashMotion.Line l = line(ctx);
      return add(new double[]{l.end()[0], l.y() + 0.16, l.end()[2]}, l.f(), 1.0E-4 * (ctx.start() + t));
   }

   @Nullable
   private static double[] tile(double t, CloverMoveMotion.Context ctx) {
      BanditManaLashMotion.Line l = line(ctx);
      double k = ctx.params().num("k0", 0.0) + ctx.params().num("k", 0.0);
      double c = l.len() - 0.5 - k;
      return c <= 1.0E-6 ? null : add(new double[]{0.0, l.y() + -0.011 + 0.0015 * k, 0.0}, l.f(), Math.max(c, 1.0) + 1.0E-4 * (ctx.start() + t));
   }

   private record Cord(double[] h, double out, DoubleFunction<double[]> dir, double y) {
   }

   private record Laid(double[] down, double d1, double length) {
   }

   private record Line(double[] f, double[] r, double len, double y, double[] end) {
   }
}
