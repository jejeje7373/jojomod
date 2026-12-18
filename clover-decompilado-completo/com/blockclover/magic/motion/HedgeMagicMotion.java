package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveMotion;

public final class HedgeMagicMotion implements CloverMoveMotion {
   private static final double[][] GUSTS = new double[][]{
      {0.0, 1.08, 0.0}, {-17.0, 1.2, 0.25}, {17.0, 0.98, 0.25}, {-30.0, 1.0, 0.5}, {30.0, 1.16, 0.5}, {-7.0, 0.5, 0.75}, {8.0, 1.68, 0.75}
   };

   static double[] add(double[] a, double[] b, double k) {
      return new double[]{a[0] + k * b[0], a[1] + k * b[1], a[2] + k * b[2]};
   }

   static double length(double[] v) {
      return Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
   }

   static double[] unit(double[] v) {
      double n = length(v);
      return n == 0.0 ? v : new double[]{v[0] / n, v[1] / n, v[2] / n};
   }

   static double[] heading(CloverMoveMotion.Context c) {
      double[] feet = c.anchor("target_feet", c.beat("release"));
      return Math.hypot(feet[0], feet[2]) < 1.0E-6 ? new double[]{0.0, 0.0, -1.0} : unit(new double[]{feet[0], 0.0, feet[2]});
   }

   static double[] palm(CloverMoveMotion.Context c, double k, double reach) {
      CloverMoveCore.Frame hand = c.frame("hand", k);
      return add(hand.at(), hand.up(), -reach);
   }

   static double[] floor(CloverMoveMotion.Context c, double x, double z, double lift) {
      return new double[]{x, c.env().groundY(x, z, c.env().feetY()) + lift, z};
   }

   private static double[] palms(CloverMoveMotion.Context c, double k, double ahead) {
      double[] a = c.anchor("hand", k);
      return add(add(a, add(c.anchor("offhand", k), a, -1.0), 0.5), heading(c), ahead);
   }

   @Override
   public double[] path(String fn, double local, CloverMoveMotion.Context c) {
      double k = c.start() + local;
      double launch = c.beat("travel");
      double impact = c.beat("impact");
      String var11 = c.def().id();

      return switch (var11) {
         case "mage_ember_bolt" -> ember(fn, k, c, 0.3, 8.0, 0.15, 0.012);
         case "mage_blaze_lance" -> ember(fn, k, c, 0.34, 13.0, 0.18, 0.015);
         case "mage_flame_ring" -> {
            switch (fn) {
               case "palm":
                  yield k > launch + 0.5 ? null : palm(c, k, 0.28);
               case "slap":
                  double[] h = c.anchor("hand", launch);
                  yield floor(c, h[0], h[2], 0.0);
               default:
                  throw new IllegalArgumentException(fn);
            }
         }
         case "mage_cinder_burst" -> {
            switch (fn) {
               case "palm":
                  yield k > launch + 0.5 ? null : palm(c, k, 0.32);
               case "slap":
                  double[] h = c.anchor("hand", launch);
                  yield floor(c, h[0], h[2], 0.0);
               default:
                  throw new IllegalArgumentException(fn);
            }
         }
         case "mage_inferno_wave" -> infernoWave(fn, k, c);
         case "mage_gale_fan" -> gale(fn, k, c);
         case "mage_gust_push" -> {
            switch (fn) {
               case "centre":
                  yield floor(c, 0.0, 0.0, -0.011);
               case "palms":
                  yield !(k < c.beat("release")) && !(k > impact + 1.0) ? palms(c, Math.min(k, impact), 0.3) : null;
               case "slam":
                  double[] h = c.anchor("hand", impact);
                  yield floor(c, h[0], h[2], 0.06);
               case "spoke":
                  yield spoke(k - impact, c);
               case "shove":
                  yield add(c.anchor("target", impact), heading(c), 0.4 * (k - impact));
               default:
                  throw new IllegalArgumentException(fn);
            }
         }
         default -> throw new IllegalArgumentException(c.def().id());
      };
   }

   private static double[] ember(String fn, double k, CloverMoveMotion.Context c, double reach, double line, double pop, double drift) {
      if (fn.equals("apex")) {
         return floor(c, 0.0, 0.0, -0.007);
      } else if (fn.equals("heading")) {
         return heading(c);
      } else {
         double launch = c.beat("travel");
         double impact = c.beat("impact");
         if (fn.equals("bolt") && k <= launch) {
            return palm(c, k, reach);
         } else {
            double[] a = palm(c, launch, reach);
            double[] chest = c.anchor("target", impact);
            double cap = Math.min(1.0, line / Math.max(1.0E-9, Math.hypot(chest[0], chest[2] + 0.3)));
            double[] dir = add(new double[]{chest[0] * cap, chest[1], (chest[2] + 0.3) * cap}, a, -1.0);
            double[] b = add(a, unit(dir), Math.max(0.0, length(dir) - pop));

            return switch (fn) {
               case "bolt" -> add(a, add(b, a, -1.0), Math.min(1.0, (k - launch) / (impact - launch)));
               case "hit" -> k < impact - 1.0 ? null : add(b, unit(add(b, a, -1.0)), drift * (k - impact));
               case "ground" -> {
                  double[] feet = c.anchor("target_feet", impact);
                  yield feet[1] - c.env().groundY(feet[0], feet[2], feet[1]) > 0.5 ? null : floor(c, b[0], b[2], 0.0);
               }
               default -> throw new IllegalArgumentException(fn);
            };
         }
      }
   }

   private static double[] infernoWave(String fn, double k, CloverMoveMotion.Context c) {
      double launch = c.beat("travel");

      return switch (fn) {
         case "palm" -> k > launch + 0.5 ? null : palm(c, k, 0.36);
         case "slap" -> {
            double[] h = c.anchor("hand", launch);
            yield floor(c, h[0], h[2], 0.0);
         }
         case "heading" -> heading(c);
         case "apex" -> floor(c, 0.0, 0.0, 0.0);
         case "crest" -> {
            double g = k - launch;
            if (!(g < 0.0) && !(g > 10.0)) {
               double[] f = heading(c);
               double r = 0.8 + 7.8 * (1.0 - Math.exp(-g / 2.6));
               yield floor(c, f[0] * r, f[2] * r, 0.35);
            } else {
               yield null;
            }
         }
         default -> throw new IllegalArgumentException(fn);
      };
   }

   private static double out(double u) {
      return 7.0 * (1.0 - Math.pow(1.0 - Math.clamp(u, 0.0, 1.0), 1.3));
   }

   private static double[] gale(String fn, double k, CloverMoveMotion.Context c) {
      double launch = c.beat("travel");
      double impact = c.beat("impact");
      double[] f = heading(c);

      return switch (fn) {
         case "heading" -> f;
         case "apex" -> floor(c, 0.0, 0.0, -0.011);
         case "orb" -> !(k < c.beat("release")) && !(k > launch + 2.0) ? palms(c, Math.min(launch, k), 0.28) : null;
         case "cut" -> add(c.anchor("target", impact), f, 0.55 * (k - impact));
         case "front" -> {
            double u = (k - launch) / 5.0;
            double distance = Math.max(0.6, out(u));
            yield !(u < 0.0) && !(u > 1.0) ? floor(c, f[0] * distance, f[2] * distance, 0.08) : null;
         }
         case "gust" -> {
            double[] row = GUSTS[(int)c.params().num("k", 0.0)];
            double u = (k - launch - row[2]) / (5.0 - row[2]);
            if (!(u < 0.0) && !(u > 1.25)) {
               double yaw = Math.toRadians(row[0]);
               double s = out(u) + 1.4 * Math.max(0.0, u - 1.0);
               double[] origin = add(palms(c, launch, 0.28), f, 0.6);
               double x = origin[0] * (1.0 - Math.min(1.0, u)) + (f[0] * Math.cos(yaw) - f[2] * Math.sin(yaw)) * s;
               double z = origin[2] * (1.0 - Math.min(1.0, u)) + (f[2] * Math.cos(yaw) + f[0] * Math.sin(yaw)) * s;
               double y = c.env().groundY(x, z, c.env().feetY()) + row[1];
               yield new double[]{x, origin[1] + (y - origin[1]) * Math.min(1.0, u * 1.6), z};
            } else {
               yield null;
            }
         }
         default -> throw new IllegalArgumentException(fn);
      };
   }

   private static double[] spoke(double g, CloverMoveMotion.Context c) {
      if (!(g < 0.0) && !(g > 8.0)) {
         double i = c.params().num("k", 0.0);
         double a = (Math.PI * 2) * (i + 0.175 * (i % 2.0)) / 12.0;
         double r = 0.45 + 3.05 * (1.0 - Math.exp(-Math.min(g, 3.0) / 1.2)) / (1.0 - Math.exp(-2.5)) + 0.2 * Math.max(0.0, g - 3.0);
         double[] f = heading(c);
         return floor(c, (f[0] * Math.cos(a) - f[2] * Math.sin(a)) * r, (f[2] * Math.cos(a) + f[0] * Math.sin(a)) * r, 0.32 + 0.1 * (i % 3.0));
      } else {
         return null;
      }
   }
}
