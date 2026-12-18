package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveMotion;

public final class ScrollGlacierBreathMotion implements CloverMoveMotion {
   private static final double REACH = 8.0;
   private static final double HALF = 25.0;
   private static final double FLY = 10.0;
   private static final double POOL = 15.0;
   private static final double STEP = 1.0;
   private static final double CYCLE = 15.0;
   private static final double CHANNEL = 40.0;
   private static final double DECAL_Y = -0.011;
   private static final double RAD = Math.PI / 180.0;

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context c) {
      double k = c.start() + t;

      return switch (fn) {
         case "mouth" -> mouth(k, c);
         case "gust" -> gust(k, c);
         case "heading" -> heading(k, c);
         case "apex" -> new double[]{0.0, ground(c) + -0.011, 0.0};
         case "front" -> front(k, c);
         case "roll" -> roll(k, c);
         case "rollHigh" -> rollHigh(k, c);
         case "settle" -> settle(k, c);
         default -> throw new IllegalArgumentException("no motion function " + fn);
      };
   }

   private static double hash(double n, double s) {
      double x = StrictMath.sin(n * 127.1 + s * 311.7) * 43758.5453;
      return x - StrictMath.floor(x);
   }

   private static double clamp(double x) {
      return Math.max(0.0, Math.min(1.0, x));
   }

   private static double[] aimDir(CloverMoveMotion.Context c, double tick) {
      double yaw = c.env().aimYaw(tick);
      double[] t = c.anchor("target", tick);
      double[] eye = c.anchor("eye", tick);
      double py = t[1];
      double px;
      double pz;
      if (yaw != 0.0) {
         double cos = StrictMath.cos(yaw);
         double sin = StrictMath.sin(yaw);
         px = t[0] * cos + t[2] * sin;
         pz = -t[0] * sin + t[2] * cos;
      } else {
         px = t[0];
         pz = t[2];
      }

      double dx = px - eye[0];
      double dy = py - eye[1];
      double dz = pz - eye[2];
      double len = CloverMoveCore.hypot(dx, dy, dz);
      if (len == 0.0) {
         len = 1.0;
      }

      return new double[]{dx / len, dy / len, dz / len};
   }

   private static double[] line(CloverMoveMotion.Context c, double tick) {
      double clamped = Math.max(c.beat("emerge"), Math.min(c.beat("dissipate"), tick));
      double[] d = aimDir(c, clamped);
      double l = CloverMoveCore.hypot(d[0], d[2]);
      if (l == 0.0) {
         l = 1.0;
      }

      double fx = d[0] / l;
      double fz = d[2] / l;
      return new double[]{fx, fz, -fz, fx};
   }

   private static double ground(CloverMoveMotion.Context c) {
      return c.anchor("target_feet", c.beat("travel"))[1];
   }

   private static double[] lips(CloverMoveMotion.Context c, double tick) {
      double[] h = c.anchor("head", tick);
      double[] l = line(c, tick);
      return new double[]{h[0] + l[0] * 0.3, h[1] - 0.14, h[2] + l[1] * 0.3};
   }

   private static double[] mouth(double k, CloverMoveMotion.Context c) {
      return !(k < c.beat("emerge")) && !(k > c.beat("dissipate") + 2.0) ? lips(c, k) : null;
   }

   private static double outAt(double u) {
      return 8.0 * (1.0 - StrictMath.pow(1.0 - clamp(u), 1.35));
   }

   private static double[] gust(double k, CloverMoveMotion.Context c) {
      int j = (int)c.params().num("k", 0.0);
      double travel = c.beat("travel");
      double impact = c.beat("impact");
      double first = travel + j * 1.0;
      if (k < first) {
         return null;
      } else {
         double n = StrictMath.floor((k - first) / 15.0);
         double t0 = first + n * 15.0;
         double u = (k - t0) / 10.0;
         if (!(t0 > travel + 40.0 - 1.0) && !(u > 1.0)) {
            double baseYaw = (2.0 * hash(j + 7.0 * n, 1.0) - 1.0) * 22.0;
            double hy = 0.55 + 2.35 * hash(j + 7.0 * n, 2.0);
            double[] l = line(c, t0);
            double[] o = lips(c, t0);
            double s = outAt(u);
            double w = clamp(u * 3.0);
            double rawYaw = baseYaw;
            if (k >= impact && Math.abs(baseYaw) < 13.5) {
               double side = !(baseYaw < 0.0) && (baseYaw != 0.0 || (j & 1) == 0) ? 1.0 : -1.0;
               rawYaw = side * (14.5 + Math.abs(baseYaw) * 0.55);
            }

            double a = rawYaw * (Math.PI / 180.0);
            double ca = StrictMath.cos(a);
            double sa = StrictMath.sin(a);
            double dx = l[0] * ca + l[2] * sa;
            double dz = l[1] * ca + l[3] * sa;
            double lowMouth = o[1] - 0.32;
            double px = o[0] * (1.0 - w) + dx * s;
            double py = lowMouth + (ground(c) + hy - lowMouth) * StrictMath.pow(s / 8.0, 1.25);
            double pz = o[2] * (1.0 - w) + dz * s;
            if (k >= impact) {
               double[] tp = c.anchor("target_feet", k);
               double distXZ = CloverMoveCore.hypot(px - tp[0], pz - tp[2]);
               if (distXZ < 2.25 && py < tp[1] + 2.55) {
                  return null;
               }
            }

            return new double[]{px, py, pz};
         } else {
            return null;
         }
      }
   }

   private static double[] heading(double k, CloverMoveMotion.Context c) {
      double[] l = line(c, k);
      return new double[]{l[0], 0.0, l[1]};
   }

   private static double[] front(double k, CloverMoveMotion.Context c) {
      double travel = c.beat("travel");
      if (!(k < travel) && !(k > travel + 40.0) && !(k >= c.beat("impact"))) {
         double[] l = line(c, k);
         double s = Math.max(0.8, outAt((k - travel) / 10.0) - 1.15);
         return new double[]{l[0] * s, ground(c) + 0.14, l[1] * s};
      } else {
         return null;
      }
   }

   private static double[] roll(double k, CloverMoveMotion.Context c) {
      double travel = c.beat("travel");
      double rk = c.params().num("k", 0.0);
      if (k < travel + 2.0 || k > travel + 40.0 + 3.0) {
         return null;
      } else if (rk == 0.0 && k >= c.beat("impact")) {
         return null;
      } else {
         double[] l = line(c, k);
         double a = rk * 20.0 * (Math.PI / 180.0);
         double ca = StrictMath.cos(a);
         double sa = StrictMath.sin(a);
         double s = Math.max(1.4, outAt((k - travel) / 10.0) - 0.85);
         return new double[]{(l[0] * ca + l[2] * sa) * s, ground(c) + 0.85, (l[1] * ca + l[3] * sa) * s};
      }
   }

   private static double[] rollHigh(double k, CloverMoveMotion.Context c) {
      double travel = c.beat("travel");
      if (!(k < travel + 3.0) && !(k > travel + 40.0 + 3.0)) {
         double[] l = line(c, k);
         double a = c.params().num("k", 0.0) * 16.0 * (Math.PI / 180.0);
         double ca = StrictMath.cos(a);
         double sa = StrictMath.sin(a);
         double u = clamp((k - travel) / 10.0);
         double s = Math.max(1.8, outAt(u) - 1.05);
         double y = ground(c) + 1.45 + 1.25 * StrictMath.pow(u, 0.7);
         return new double[]{(l[0] * ca + l[2] * sa) * s, y, (l[1] * ca + l[3] * sa) * s};
      } else {
         return null;
      }
   }

   private static double[] settle(double k, CloverMoveMotion.Context c) {
      double[] l = line(c, k);
      return new double[]{l[0] * 8.0 * 0.6, ground(c) + 0.1, l[1] * 8.0 * 0.6};
   }
}
