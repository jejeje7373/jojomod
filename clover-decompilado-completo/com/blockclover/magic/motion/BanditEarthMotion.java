package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveMotion;

public final class BanditEarthMotion implements CloverMoveMotion {
   private static final double REACH = 0.28;
   private static final double LINE = 9.0;
   private static final double SKIN = 0.3;
   private static final double POP = 0.1;
   private static final double DRIFT = 0.012;
   private static final double MARK_DROP = 0.5;
   private static final double AHEAD = 1.05;
   private static final double OFF = 0.16;
   private static final double TEAR = 1.0;
   private static final double RISE = 6.0;
   private static final double DEEP = 0.2;
   private static final double ORBIT = 0.3;
   private static final double SPIN = 14.0;
   private static final double FALL = 0.022;
   private static final double TELL_Y = -0.007;
   private static final double GROUND_Y = -0.011;
   private static final double[] AT = new double[]{1.9, 3.65, 5.4, 7.15};
   private static final double[] SIDE = new double[]{0.14, -0.16, 0.12, -0.08};
   private static final double STEP = 3.0;
   private static final double PALM = 0.24;

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context c) {
      double k = c.start() + t;
      return c.def().id().equals("bandit_earth_spikes") ? spikes(fn, k, c) : stone(fn, k, c);
   }

   private static double[] stone(String fn, double k, CloverMoveMotion.Context c) {
      return switch (fn) {
         case "heading" -> HedgeMagicMotion.heading(c);
         case "apex" -> HedgeMagicMotion.floor(c, 0.0, 0.0, -0.007);
         case "divot" -> HedgeMagicMotion.add(hole(c), new double[]{0.0, -0.011, 0.0}, 1.0);
         case "rock" -> rock(k, c);
         case "point" -> {
            double[] a = HedgeMagicMotion.palm(c, Math.min(k, c.beat("travel")), 0.28);
            yield HedgeMagicMotion.unit(HedgeMagicMotion.add(end(a, c), a, -1.0));
         }
         case "pebble" -> pebble(k, c);
         case "hit" -> {
            double g = k - c.beat("impact");
            if (g < -1.0) {
               yield null;
            } else {
               double[] a = HedgeMagicMotion.palm(c, c.beat("travel"), 0.28);
               double[] b = end(a, c);
               yield HedgeMagicMotion.add(b, HedgeMagicMotion.unit(HedgeMagicMotion.add(b, a, -1.0)), 0.012 * g);
            }
         }
         case "scuff" -> {
            double[] f = c.anchor("target_feet", c.beat("impact"));
            if (f[1] - c.env().groundY(f[0], f[2], f[1]) > 0.5) {
               yield null;
            } else {
               double[] b = end(HedgeMagicMotion.palm(c, c.beat("travel"), 0.28), c);
               yield HedgeMagicMotion.floor(c, b[0], b[2], -0.011);
            }
         }
         default -> throw new IllegalArgumentException(fn);
      };
   }

   private static double tear(CloverMoveMotion.Context c) {
      return c.beat("glow") + 1.0;
   }

   private static double[] hole(CloverMoveMotion.Context c) {
      double[] h = HedgeMagicMotion.heading(c);
      return HedgeMagicMotion.floor(c, h[0] * 1.05 - h[2] * 0.16, h[2] * 1.05 + h[0] * 0.16, 0.0);
   }

   private static double[] end(double[] a, CloverMoveMotion.Context c) {
      double[] t = c.anchor("target", c.beat("impact"));
      double flat = Math.hypot(t[0], t[2] + 0.3);
      double k0 = Math.min(1.0, 9.0 / (flat == 0.0 ? 1.0 : flat));
      double[] d = HedgeMagicMotion.add(new double[]{t[0] * k0, t[1], (t[2] + 0.3) * k0}, a, -1.0);
      double l = HedgeMagicMotion.length(d);
      return HedgeMagicMotion.add(a, d, Math.max(0.0, l - 0.1) / (l == 0.0 ? 1.0 : l));
   }

   private static double[] rock(double k, CloverMoveMotion.Context c) {
      double t0 = tear(c);
      double travel = c.beat("travel");
      if (k < t0) {
         return null;
      } else if (k < t0 + 6.0) {
         double s = (k - t0) / 6.0;
         double u = s * s * (3.0 - 2.0 * s);
         double[] a = hole(c);
         double[] b = HedgeMagicMotion.palm(c, k, 0.28);
         a[1] -= 0.2;
         return new double[]{a[0] + (b[0] - a[0]) * u * u, a[1] + (b[1] - a[1]) * u, a[2] + (b[2] - a[2]) * u * u};
      } else if (k <= travel) {
         return HedgeMagicMotion.palm(c, k, 0.28);
      } else {
         double[] a = HedgeMagicMotion.palm(c, travel, 0.28);
         return HedgeMagicMotion.add(a, HedgeMagicMotion.add(end(a, c), a, -1.0), Math.min(1.0, (k - travel) / (c.beat("impact") - travel)));
      }
   }

   private static double[] ring(double k, CloverMoveMotion.Context c) {
      double j = c.params().num("k", 0.0);
      double a = (Math.PI * 2) * ((k - tear(c)) / 14.0 + j / 3.0);
      double tilt = 0.5 * (j - 1.0);
      double r = 0.3 * Math.min(1.0, (k - tear(c)) / 6.0);
      return HedgeMagicMotion.add(
         rock(k, c), new double[]{r * Math.cos(a), r * Math.sin(a) * Math.sin(tilt) + 0.05 * (j - 1.0), r * Math.sin(a) * Math.cos(tilt)}, 1.0
      );
   }

   private static double[] pebble(double k, CloverMoveMotion.Context c) {
      double travel = c.beat("travel");
      if (k < tear(c)) {
         return null;
      } else if (k <= travel) {
         return ring(k, c);
      } else {
         double[] a = ring(travel, c);
         double[] v = HedgeMagicMotion.add(a, ring(travel - 1.0, c), -1.0);
         double g = k - travel;
         double[] p = new double[]{a[0] + v[0] * g, a[1] + v[1] * g - 0.022 * g * g, a[2] + v[2] * g};
         return p[1] < HedgeMagicMotion.floor(c, p[0], p[2], 0.03)[1] ? null : p;
      }
   }

   private static double[] spikes(String fn, double k, CloverMoveMotion.Context c) {
      return switch (fn) {
         case "heading" -> HedgeMagicMotion.heading(c);
         case "apex" -> HedgeMagicMotion.floor(c, 0.0, 0.0, -0.007);
         case "furrow" -> HedgeMagicMotion.floor(c, 0.0, 0.0, -0.011);
         case "wedge" -> {
            int w = (int)c.params().num("k", 0.0);
            yield k < erupt(w, c) ? null : foot(w, c);
         }
         case "front" -> {
            int w = AT.length - 1;

            while (w >= 0 && k < erupt(w, c)) {
               w--;
            }

            yield w < 0 ? null : foot(w, c);
         }
         case "palm" -> HedgeMagicMotion.palm(c, k, 0.24);
         case "slam" -> {
            if (k < c.beat("travel")) {
               yield null;
            } else {
               double[] p = HedgeMagicMotion.palm(c, c.beat("travel"), 0.24);
               yield HedgeMagicMotion.floor(c, p[0], p[2], 0.0);
            }
         }
         default -> throw new IllegalArgumentException(fn);
      };
   }

   private static double erupt(int k, CloverMoveMotion.Context c) {
      return c.beat("impact") - 3.0 * (AT.length - 1 - k);
   }

   private static double[] foot(int k, CloverMoveMotion.Context c) {
      double[] h = HedgeMagicMotion.heading(c);
      return HedgeMagicMotion.floor(c, h[0] * AT[k] - h[2] * SIDE[k], h[2] * AT[k] + h[0] * SIDE[k], 0.0);
   }
}
