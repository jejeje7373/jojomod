package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveMotion;

final class YunoGroundMotion {
   private YunoGroundMotion() {
   }

   static double surface(CloverMoveMotion.Context c, double x, double z, double base) {
      if (!c.env().settleOnTerrain()) {
         return base;
      } else {
         double floor = c.env().groundY(x, z, base);
         return Double.isFinite(floor) ? floor : base;
      }
   }

   static double[] flight(CloverMoveMotion.Context c, double[] p, double[] v, double gravity, double rest, double age, double base) {
      if (!c.env().settleOnTerrain()) {
         double landing = (v[1] + Math.sqrt(v[1] * v[1] + 2.0 * gravity * (p[1] - base - rest))) / gravity;
         return point(p, v, gravity, Math.min(age, landing));
      } else {
         double[] last = p;
         double step = 0.5;

         while (true) {
            double t = Math.min(age, step);
            double[] next = point(p, v, gravity, t);
            double floor = c.env().groundY(next[0], next[2], last[1]);
            if (Double.isFinite(floor) && next[1] <= floor + rest && (v[1] - gravity * t <= 0.0 || floor + rest > last[1] + 0.03)) {
               double begin = Math.max(0.0, step - 0.5);
               double end = t;

               for (int i = 0; i < 9; i++) {
                  double mid = (begin + end) / 2.0;
                  double[] q = point(p, v, gravity, mid);
                  double g = c.env().groundY(q[0], q[2], last[1]);
                  if (Double.isFinite(g) && q[1] <= g + rest) {
                     end = mid;
                  } else {
                     begin = mid;
                  }
               }

               double[] q = point(p, v, gravity, end);
               q[1] = surface(c, q[0], q[2], floor) + rest;
               return q;
            }

            if (t >= age) {
               return next;
            }

            last = next;
            step += 0.5;
         }
      }
   }

   private static double[] point(double[] p, double[] v, double gravity, double t) {
      return new double[]{p[0] + v[0] * t, p[1] + v[1] * t - 0.5 * gravity * t * t, p[2] + v[2] * t};
   }
}
