package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveMotion;

public final class ScrollDesertCoffinMotion implements CloverMoveMotion {
   private static final double RANGE = 16.0;
   private static final double RADIUS = 3.0;
   private static final double ROOT_TICKS = 30.0;
   private static final double DOWN = 1.0;
   private static final double UP = 1.0;
   private static final double CRUMBLE = 12.0;
   private static final double[][] CLODS = new double[][]{
      {0.2, 4.1, 1.6, 12.0},
      {0.85, 3.7, 2.2, 13.0},
      {1.5, 4.4, 1.4, 11.0},
      {2.2, 3.9, 2.0, 13.0},
      {2.95, 4.3, 1.7, 12.0},
      {3.6, 3.6, 2.4, 14.0},
      {4.3, 4.5, 1.5, 11.0},
      {5.0, 3.8, 2.1, 13.0},
      {5.65, 4.2, 1.8, 12.0},
      {1.15, 3.4, 2.6, 14.0}
   };
   private static final double CLOD_HOLD = 18.0;
   private static final double CLOD_SINK = 8.0;

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context c) {
      double k = c.start() + t;

      return switch (fn) {
         case "heading" -> headingAt(k, c);
         case "spot" -> spotAt(k, c);
         case "light" -> place(new double[]{0.0, 0.006, 0.0}, k, c);
         case "decal" -> place(new double[]{0.0, 0.014, 0.0}, k, c);
         case "tell" -> !(k < c.beat("release")) && !(k >= c.beat("impact")) ? place(new double[]{0.0, 0.028, 0.0}, k, c) : null;
         case "mound" -> {
            double cl = c.beat("impact");
            if (!(k < cl) && !(k > cl + 30.0 + 12.0)) {
               double[] centre = spotAt(cl, c);
               double[] f = c.anchor("target_feet", cl);
               yield caught(centre, f) ? new double[]{f[0], centre[1], f[2]} : null;
            } else {
               yield null;
            }
         }
         case "clod" -> {
            int i = (int)c.params().num("k", 0.0);
            double s = k - c.beat("impact");
            double[] l = s >= CLODS[i][3] + 18.0 - 1.0 && s <= CLODS[i][3] + 18.0 + 8.0 ? clodLocal(i, s) : null;
            yield l == null ? null : place(new double[]{l[0], 0.1, l[2]}, k, c);
         }
         default -> throw new IllegalArgumentException("no motion function " + fn);
      };
   }

   private static double[] spotAt(double tick, CloverMoveMotion.Context c) {
      double k = Math.min(tick, c.beat("release"));
      double[] p = c.anchor("target", k);
      double[] g = c.anchor("target_feet", k);
      double d = Math.hypot(p[0], p[2]);
      double s = d > 16.0 ? 16.0 / d : 1.0;
      return new double[]{p[0] * s, g[1], p[2] * s};
   }

   private static double[] headingAt(double tick, CloverMoveMotion.Context c) {
      double[] s = spotAt(tick, c);
      double d = Math.hypot(s[0], s[2]);
      return d > 1.0E-6 ? new double[]{s[0] / d, 0.0, s[2] / d} : new double[]{0.0, 0.0, -1.0};
   }

   private static double[] place(double[] l, double tick, CloverMoveMotion.Context c) {
      double[] s = spotAt(tick, c);
      double[] h = headingAt(tick, c);
      return new double[]{s[0] - h[2] * l[0] - h[0] * l[2], s[1] + l[1], s[2] + h[0] * l[0] - h[2] * l[2]};
   }

   private static boolean caught(double[] centre, double[] feet) {
      double dy = feet[1] - centre[1];
      return Math.hypot(feet[0] - centre[0], feet[2] - centre[2]) <= 3.000000001 && dy >= -1.000000001 && dy <= 1.000000001;
   }

   static double[] clodLocal(int i, double t) {
      double a = CLODS[i][0];
      double land = CLODS[i][1];
      double apex = CLODS[i][2];
      double fly = CLODS[i][3];
      if (!(t < 0.0) && !(t > fly + 18.0 + 8.0)) {
         double u = Math.min(1.0, t / fly);
         double r = 2.2 + (land - 2.2) * u;
         double sink = Math.max(0.0, t - fly - 18.0) / 8.0;
         return new double[]{Math.sin(a) * r, 0.5 + 4.0 * apex * u * (1.0 - u) - 0.4 * u - 0.25 * sink, Math.cos(a) * r};
      } else {
         return null;
      }
   }
}
