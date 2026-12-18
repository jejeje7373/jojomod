package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveMotion;
import org.jspecify.annotations.Nullable;

public final class ScrollCrimsonBloodthornMotion implements CloverMoveMotion {
   public static final double RADIUS = 1.4;
   public static final double EMERGE = 12.0;
   public static final double RELEASE = 14.0;
   public static final double LOCK = 20.0;
   public static final double ERUPT = 32.0;
   public static final double DECAL_Y = -0.011;
   public static final double TELL_Y = -0.007;
   public static final double[][] EXTRA = new double[][]{{3.1, -1.5}, {-2.7, 2.1}};
   public static final int VEIN_PIECES = 16;
   public static final double VEIN_STEP = 1.0;
   public static final int GLOBS = 8;
   public static final double FLOW = 14.0;
   public static final double HEAL_FROM = 34.0;
   private static final double TAU = Math.PI * 2;

   private static double smooth(double x) {
      double t = Math.max(0.0, Math.min(1.0, x));
      return t * t * (3.0 - 2.0 * t);
   }

   private static double[] mix(double[] a, double[] b, double k) {
      return new double[]{a[0] + (b[0] - a[0]) * k, a[1] + (b[1] - a[1]) * k, a[2] + (b[2] - a[2]) * k};
   }

   private static int which(CloverMoveMotion.Context ctx) {
      return (int)ctx.params().num("v", 0.0);
   }

   @Nullable
   private static BloodthornEnv liveEnv(CloverMoveMotion.Context ctx) {
      return ctx.env() instanceof BloodthornEnv env && env.hasBloodthornState() ? env : null;
   }

   private static double casterGroundY(CloverMoveMotion.Context ctx) {
      BloodthornEnv env = liveEnv(ctx);
      return env != null ? env.bloodthornCasterGroundY() : 0.0;
   }

   @Nullable
   private static double[] ringAt(int v, double tick, CloverMoveMotion.Context ctx) {
      BloodthornEnv env = liveEnv(ctx);
      if (env != null) {
         return env.bloodthornRing(v);
      } else {
         double[] f = ctx.anchor("target_feet", Math.min(tick, 20.0));
         return v > 0 && v - 1 < EXTRA.length ? new double[]{f[0] + EXTRA[v - 1][0], f[1], f[2] + EXTRA[v - 1][1]} : new double[]{f[0], f[1], f[2]};
      }
   }

   @Nullable
   private static ScrollCrimsonBloodthornMotion.VeinLine veinLine(int v, double tick, CloverMoveMotion.Context ctx) {
      double[] c = ringAt(v, tick, ctx);
      if (c == null) {
         return null;
      } else {
         double h = Math.hypot(c[0], c[2]);
         double far = h != 0.0 ? h : 1.0;
         double dx = c[0] / far;
         double dz = c[2] / far;
         double cy = casterGroundY(ctx);
         double[] a = new double[]{dx * 1.1, cy + 0.02, dz * 1.1};
         double[] b = new double[]{c[0], c[1] + 0.02, c[2]};
         double len = Math.max(0.5, far - 1.1);
         double amp = Math.min(0.55, 0.07 * len);
         double freq = 1.4 + 0.35 * v;
         double ph = 1.9 * v + 0.6;
         int count = Math.max(2, Math.min(16, (int)Math.ceil(len / 1.0)));
         return new ScrollCrimsonBloodthornMotion.VeinLine(a, b, dx, dz, len, amp, freq, ph, count, liveEnv(ctx));
      }
   }

   @Nullable
   private static ScrollCrimsonBloodthornMotion.VeinPiece veinPiece(double tick, CloverMoveMotion.Context ctx) {
      int v = which(ctx);
      int k = (int)ctx.params().num("k", 0.0);
      ScrollCrimsonBloodthornMotion.VeinLine line = veinLine(v, tick, ctx);
      if (line != null && k < line.count && !(tick < 14.0)) {
         double s = (k + 0.5) / line.count;
         double front = 1.08 * smooth((tick - 14.0) / 4.0);
         double drain = 1.08 * smooth((tick - 37.0) / 16.0);
         double shown = Math.min(smooth((front - s) * line.count + 0.5), smooth((s - drain) * line.count + 0.5));
         return shown <= 0.02 ? null : new ScrollCrimsonBloodthornMotion.VeinPiece(line, s, shown);
      } else {
         return null;
      }
   }

   private static double globU(double tick, CloverMoveMotion.Context ctx) {
      double dissipate = ctx.beat("dissipate");
      double age = tick - 34.0;
      if (!(age < 0.0) && !(tick > dissipate + 6.0)) {
         double k = ctx.params().num("k", 0.0);
         double u = (k / 8.0 + age / 14.0 + 0.31 * which(ctx)) % 1.0;
         return !(u > age / 14.0) && !(u < (tick - (dissipate - 14.0 + 6.0)) / 14.0) ? u : -1.0;
      } else {
         return -1.0;
      }
   }

   @Nullable
   private static double[] healAt(int v, double u, double tick, CloverMoveMotion.Context ctx) {
      double[] c = ringAt(v, 20.0, ctx);
      if (c == null) {
         return null;
      } else {
         double[] src = new double[]{c[0], c[1] + 1.7, c[2]};
         double[] dst = ctx.anchor("chest", tick);
         double dx = dst[0] - src[0];
         double dz = dst[2] - src[2];
         double h = Math.hypot(dx, dz);
         double far = h != 0.0 ? h : 1.0;
         double arc = Math.sin(Math.PI * u);
         double side = v == 1 ? -1.0 : 1.0;
         double[] p = mix(src, dst, u * u * (3.0 - 2.0 * u) * 0.35 + 0.65 * u);
         double bow = side * (0.5 + 0.03 * far) * arc + 0.1 * arc * Math.sin((Math.PI * 3) * u - 0.35 * tick);
         return new double[]{p[0] - dz / far * bow, p[1] + (0.55 + 0.04 * far) * arc, p[2] + dx / far * bow};
      }
   }

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context ctx) {
      double tick = ctx.start() + t;
      double dissipate = ctx.beat("dissipate");

      return switch (fn) {
         case "sigil" -> new double[]{0.0, casterGroundY(ctx) + -0.011, 0.0};
         case "sigilLight" -> tick > dissipate + 10.0 ? null : new double[]{0.0, casterGroundY(ctx) + 0.034, 0.0};
         case "slam" -> {
            double[] h = ctx.anchor("hand", 14.0);
            yield new double[]{h[0], casterGroundY(ctx) + 0.04, h[2]};
         }
         case "ring" -> {
            double[] c = ringAt(which(ctx), tick, ctx);
            yield c == null ? null : new double[]{c[0], c[1] + -0.007, c[2]};
         }
         case "mark" -> ringAt(which(ctx), 20.0, ctx);
         case "pool" -> {
            double[] c = ringAt(which(ctx), 20.0, ctx);
            yield c == null ? null : new double[]{c[0], c[1] + -0.011, c[2]};
         }
         case "crown" -> {
            double[] c = ringAt(which(ctx), 20.0, ctx);
            yield c == null ? null : new double[]{c[0], c[1] + 1.5, c[2]};
         }
         case "burstLight" -> {
            double[] c = ringAt(which(ctx), 20.0, ctx);
            yield c == null ? null : new double[]{c[0], c[1] + 0.036, c[2]};
         }
         case "vein" -> {
            ScrollCrimsonBloodthornMotion.VeinPiece p = veinPiece(tick, ctx);
            yield p == null ? null : p.line.at(p.s);
         }
         case "veinDir" -> {
            int v = which(ctx);
            int k = (int)ctx.params().num("k", 0.0);
            ScrollCrimsonBloodthornMotion.VeinLine line = veinLine(v, tick, ctx);
            if (line == null) {
               yield new double[]{0.0, 0.0, -1.0};
            } else {
               double s = (Math.min(k, line.count - 1) + 0.5) / line.count;
               double[] a = line.at(s - 0.02);
               double[] b = line.at(s + 0.02);
               yield new double[]{b[0] - a[0], 0.0, b[2] - a[2]};
            }
         }
         case "glob" -> {
            double u = globU(tick, ctx);
            yield u < 0.0 ? null : healAt(which(ctx), u, tick, ctx);
         }
         case "healTrail" -> {
            double age = tick - 34.0;
            if (!(age < 0.0) && !(tick > dissipate)) {
               int v = which(ctx);
               yield healAt(v, (age / 14.0 + 0.5 * v) % 1.0, tick, ctx);
            } else {
               yield null;
            }
         }
         case "chest" -> !(tick < 46.0) && !(tick > dissipate + 8.0) ? ctx.anchor("chest", tick) : null;
         default -> throw new IllegalArgumentException("no scroll_crimson_bloodthorn motion function " + fn);
      };
   }

   @Override
   public double scale(String fn, double t, CloverMoveMotion.Context ctx) {
      double tick = ctx.start() + t;
      double dissipate = ctx.beat("dissipate");

      return switch (fn) {
         case "sigilLightScale" -> {
            double s = Math.max(0.0, Math.sin((Math.PI * 2) * tick / 10.0));
            double beat = 0.1 * s * s * s;
            yield (0.2 + 0.8 * smooth((tick - 12.0) / 8.0))
               * (1.0 + beat)
               * (1.0 - 0.75 * smooth((tick - 32.0 - 4.0) / 16.0))
               * (1.0 - smooth((tick - dissipate) / 10.0));
         }
         case "burstLightScale" -> (0.3 + 0.9 * smooth((tick - 29.0) / 4.0))
            * (1.0 - 0.45 * smooth((tick - 32.0 - 3.0) / 14.0))
            * (1.0 - smooth((tick - (dissipate - 6.0)) / 14.0));
         case "veinScale" -> {
            ScrollCrimsonBloodthornMotion.VeinPiece p = veinPiece(tick, ctx);
            if (p == null) {
               yield 0.0;
            } else {
               double period = tick < 20.0 ? 10.0 : 6.0;
               double wave = Math.sin((Math.PI * 2) * (tick / period - 0.22 * p.s * p.line.count));
               double pulse = Math.max(0.0, wave);
               yield p.shown * (0.9 + 0.2 * pulse * pulse);
            }
         }
         case "globScale" -> {
            double u = globU(tick, ctx);
            yield u < 0.0 ? 0.0 : (1.0 - 0.4 * u) * smooth(u / 0.1 + 0.25) * smooth((1.0 - u) / 0.06 + 0.2);
         }
         default -> throw new IllegalArgumentException("no scroll_crimson_bloodthorn scale function " + fn);
      };
   }

   private record VeinLine(
      double[] a, double[] b, double dx, double dz, double len, double amp, double freq, double ph, int count, @Nullable BloodthornEnv live
   ) {
      double[] at(double s) {
         double[] p = ScrollCrimsonBloodthornMotion.mix(this.a, this.b, s);
         double w = this.amp * Math.sin(Math.PI * s) * Math.sin((Math.PI * 2) * this.freq * s + this.ph);
         double px = p[0] - this.dz * w;
         double pz = p[2] + this.dx * w;
         double py = this.live != null ? this.live.bloodthornGroundY(px, pz, p[1]) + 0.02 : p[1];
         return new double[]{px, py, pz};
      }
   }

   private record VeinPiece(ScrollCrimsonBloodthornMotion.VeinLine line, double s, double shown) {
   }
}
