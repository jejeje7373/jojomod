package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveMotion;

public final class BanditFlameRopeMotion implements CloverMoveMotion {
   private static final double START = 1.0;
   private static final double REACH = 7.0;
   private static final double HALF = 0.6;
   private static final double N = 64.0;
   private static final double WRAP = 5.0;
   private static final double HOLD = 30.0;
   private static final double FRAY = 8.0;
   private static final double LIE = 4.0;
   private static final double LASH = 3.0;
   private static final double TELL_Y = -0.007;
   private static final double DECAL_Y = -0.011;
   private static final double GRIP = 0.3;
   private static final double BODY = 0.35;
   private static final double COIL_R = 0.5;
   private static final double TURNS = 2.0;
   private static final double COIL_Y0 = 0.7;
   private static final double COIL_Y1 = 1.42;
   private static final double WHIRL = 1.75;
   private static final double SPIN = 1.6;
   private static final double RING = 0.36;
   private static final double LIFT = 0.1;
   private static final double DRIFT = 1.0E-4;

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context c) {
      double k = c.start() + t;
      double[] f = HedgeMagicMotion.heading(c);

      return switch (fn) {
         case "heading" -> f;
         case "apex" -> HedgeMagicMotion.floor(c, 0.0, 0.0, -0.007);
         case "bead" -> k >= goes(c, piece(c)) ? null : rope(c, k, (piece(c) + 0.5) / 64.0);
         case "tip" -> k >= goes(c, 63.0) ? null : rope(c, k, 1.0);
         case "bind" -> {
            if (!caught(c)) {
               yield null;
            } else {
               double[] p = feet(c, Math.max(c.beat("impact"), k));
               yield new double[]{p[0], p[1] + 1.06, p[2]};
            }
         }
         case "whip" -> caught(c) ? null : ground(c, f, 7.0 + 1.0E-4 * k, 0.1);
         case "streak" -> caught(c) ? null : ground(c, f, 5.5, -0.011);
         default -> throw new IllegalArgumentException(fn);
      };
   }

   @Override
   public double scale(String fn, double t, CloverMoveMotion.Context c) {
      if (!fn.equals("beadScale")) {
         throw new IllegalArgumentException(fn);
      } else {
         double k = c.start() + t;
         double release = c.beat("release");
         double impact = c.beat("impact");
         double j = piece(c);
         double u = (j + 0.5) / 64.0;
         double grow = 0.45 + 0.55 * BanditWaterFistMotion.smooth((k - release) / (c.beat("travel") - release - 2.0));
         double cinch = caught(c)
            ? 0.18 * BanditWaterFistMotion.smooth((k - impact) / 5.0) * (1.0 - BanditWaterFistMotion.smooth((k - impact - 5.0) / 6.0))
            : 0.0;
         return Math.max(0.0, grow * (1.05 - 0.25 * u + cinch) * Math.min(1.0, (goes(c, j) - k) / 3.0));
      }
   }

   private static boolean caught(CloverMoveMotion.Context c) {
      Boolean bound = c.env().bound();
      if (bound != null) {
         return bound;
      } else {
         double[] f = HedgeMagicMotion.heading(c);
         double[] p = c.anchor("target_feet", c.beat("impact"));
         double along = p[0] * f[0] + p[2] * f[2];
         double across = p[2] * f[0] - p[0] * f[2];
         return along >= 0.65 && along <= 7.35 && Math.abs(across) <= 0.95 && Math.abs(p[1] - c.anchor("target_feet", c.beat("release"))[1]) < 1.0;
      }
   }

   private static double[] feet(CloverMoveMotion.Context c, double tick) {
      double[] live = c.env().boundFeet();
      return live != null ? live : c.anchor("target_feet", tick);
   }

   private static double[] ground(CloverMoveMotion.Context c, double[] f, double s, double lift) {
      return HedgeMagicMotion.floor(c, f[0] * s, f[2] * s, lift);
   }

   private static double[] mix(double[] a, double[] b, double k) {
      return new double[]{a[0] + (b[0] - a[0]) * k, a[1] + (b[1] - a[1]) * k, a[2] + (b[2] - a[2]) * k};
   }

   private static double dist(double[] a, double[] b) {
      return HedgeMagicMotion.length(HedgeMagicMotion.add(a, b, -1.0));
   }

   private static double[] loop(double[] f, double[] p, double s, double r) {
      double th = s / 0.5;
      double y = 0.7 + 0.72 * s / (Math.PI * 2);
      return new double[]{p[0] + r * (-f[2] * Math.cos(th) + f[0] * Math.sin(th)), p[1] + y, p[2] + r * (f[0] * Math.cos(th) + f[2] * Math.sin(th))};
   }

   private static double[] wound(double[] f, double[] h, double u, double a) {
      double ang = (Math.PI * 2) * (1.75 * Math.pow(Math.max(0.0, a), 1.6) - 1.6 * u);
      double rad = (0.05 + 0.36 * u) * BanditWaterFistMotion.smooth(a / 0.7);
      return new double[]{
         h[0] + rad * (f[0] * Math.cos(ang) - f[2] * Math.sin(ang)),
         h[1] + 0.1 + Math.sqrt(u) * 0.58 + 0.1 * u * Math.sin(ang),
         h[2] + rad * (f[2] * Math.cos(ang) + f[0] * Math.sin(ang))
      };
   }

   private static double[] rope(CloverMoveMotion.Context c, double k, double u) {
      double release = c.beat("release");
      double travel = c.beat("travel");
      double impact = c.beat("impact");
      if (k < release) {
         return null;
      } else {
         double[] f = HedgeMagicMotion.heading(c);
         double[] h = HedgeMagicMotion.palm(c, k, 0.3);
         double a = (k - release) / (travel - release);
         if (k < travel) {
            return wound(f, h, u, a);
         } else {
            boolean hit = caught(c);
            if (k < impact) {
               double v = (k - travel) / (impact - travel);
               double e = 1.0 - (1.0 - v) * (1.0 - v);
               double[] q = mix(h, hit ? loop(f, feet(c, impact), 0.0, 0.75) : ground(c, f, 7.0, 0.1), e);
               double wave = 0.3 * Math.sin((Math.PI * 2) * (1.5 * u - 1.2 * v)) * Math.sin(Math.PI * u) * (1.0 - v);
               double[] p = mix(h, q, u);
               p[0] -= f[2] * wave;
               p[1] += 0.13 * dist(h, q) * Math.sin(Math.PI * u) * (1.0 - v * v * v * v);
               p[2] += f[0] * wave;
               return mix(wound(f, h, u, a), p, BanditWaterFistMotion.smooth(v / 0.35 + 0.4 * u));
            } else {
               double g = k - impact;
               if (hit) {
                  double[] p = feet(c, k);
                  double w = BanditWaterFistMotion.smooth(g / 5.0);
                  double r = 0.5 * (1.0 + 0.5 * (1.0 - w)) * (1.0 + 0.05 * Math.sin(0.6 * g) * w);
                  double[] e0 = loop(f, p, 0.0, r);
                  double lt = dist(h, e0);
                  double s = u * (lt + (Math.PI * 2) * w);
                  if (s >= lt) {
                     return loop(f, p, s - lt, r);
                  } else {
                     double q = s / (lt == 0.0 ? 1.0 : lt);
                     double[] at = mix(h, e0, q);
                     at[1] -= 0.16 * Math.sin(Math.PI * q) * (0.6 + 0.4 * Math.sin(0.5 * g));
                     return at;
                  }
               } else {
                  double[] end = ground(c, f, 7.0, 0.1);
                  double[] knee = ground(c, f, 4.0, 0.1);
                  double d1 = dist(h, knee);
                  double s = u * (d1 + 3.0);
                  double[] laid = s < d1 ? mix(h, knee, s / d1) : mix(knee, end, Math.min(1.0, (s - d1) / 3.0));
                  return mix(mix(h, end, u), laid, BanditWaterFistMotion.smooth((g + 1.0) / 2.0));
               }
            }
         }
      }
   }

   private static double goes(CloverMoveMotion.Context c, double j) {
      double impact = c.beat("impact");
      double scatter = j * 0.618 - Math.floor(j * 0.618);
      return caught(c) ? impact + 30.0 + 1.0 + 7.0 * scatter : impact + 4.0 + 1.0 + 5.0 * scatter;
   }

   private static double piece(CloverMoveMotion.Context c) {
      return c.params().num("j0", 0.0) + c.params().num("dj", 0.0) * c.params().num("k", 0.0);
   }
}
