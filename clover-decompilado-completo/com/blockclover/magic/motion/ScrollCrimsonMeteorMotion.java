package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveMotion;

public final class ScrollCrimsonMeteorMotion implements CloverMoveMotion {
   private static final double RANGE = 24.0;
   private static final double LOCK_BEFORE_IMPACT = 10.0;
   private static final double RING_TICKS = 24.0;
   private static final double FALL_TICKS = 24.0;
   private static final double[] START = new double[]{0.0, 14.0, 5.0};
   private static final double[] SKY = new double[]{0.0, 14.0, 3.9};
   private static final double REST_Y = 0.55;
   private static final double[][] CHUNKS = new double[][]{
      {0.35, 8.2, 6.4, 19.0},
      {1.25, 10.6, 8.2, 23.0},
      {2.05, 7.2, 5.0, 16.0},
      {2.85, 11.4, 7.2, 22.0},
      {3.6, 8.8, 8.8, 24.0},
      {4.4, 7.6, 5.6, 17.0},
      {5.15, 11.0, 7.6, 22.0},
      {5.9, 6.4, 4.4, 15.0},
      {0.95, 5.6, 7.4, 20.0},
      {2.5, 9.4, 6.0, 19.0},
      {4.0, 6.0, 7.8, 21.0},
      {5.5, 9.2, 4.9, 17.0}
   };
   private static final double CHUNK_HOLD = 46.0;
   private static final double CHUNK_SINK = 14.0;

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context c) {
      double k = c.start() + t;

      return switch (fn) {
         case "heading" -> heading(k, c);
         case "spot" -> spot(k, c);
         case "tell" -> k < c.beat("impact") - 24.0 ? null : place(new double[]{0.0, 0.012, 0.0}, k, c);
         case "light" -> place(new double[]{0.0, 0.006, 0.0}, k, c);
         case "crater" -> place(new double[]{0.0, 0.02, 0.0}, k, c);
         case "sky" -> place(SKY, k, c);
         case "rift" -> place(START, k, c);
         case "meteor" -> {
            double u = (k - c.beat("travel")) / 24.0;
            yield !(u < 0.0) && !(u > 1.0) ? place(fallLocal(u), k, c) : null;
         }
         case "chunk" -> {
            int i = (int)c.params().num("k", 0.0);
            double s = k - c.beat("impact");
            double[] l = s >= CHUNKS[i][3] && s <= CHUNKS[i][3] + 46.0 ? chunkLocal(i, s) : null;
            yield l == null ? null : place(new double[]{l[0], l[1] + 0.25, l[2]}, k, c);
         }
         default -> throw new IllegalArgumentException("no motion function " + fn);
      };
   }

   private static double[] spot(double tick, CloverMoveMotion.Context c) {
      double k = Math.min(tick, c.beat("impact") - 10.0);
      double[] p = c.anchor("target", k);
      double[] g = c.anchor("target_feet", k);
      double d = Math.hypot(p[0], p[2]);
      double s = d > 24.0 ? 24.0 / d : 1.0;
      return new double[]{p[0] * s, g[1], p[2] * s};
   }

   private static double[] heading(double tick, CloverMoveMotion.Context c) {
      double[] s = spot(tick, c);
      double d = Math.hypot(s[0], s[2]);
      return d > 1.0E-6 ? new double[]{s[0] / d, 0.0, s[2] / d} : new double[]{0.0, 0.0, -1.0};
   }

   private static double[] place(double[] l, double tick, CloverMoveMotion.Context c) {
      double[] s = spot(tick, c);
      double[] h = heading(tick, c);
      return new double[]{s[0] - h[2] * l[0] - h[0] * l[2], s[1] + l[1], s[2] + h[0] * l[0] - h[2] * l[2]};
   }

   public static double[] fallLocal(double u) {
      double e = 0.35 * u + 0.65 * u * u;
      double r = 1.0 - e;
      return new double[]{0.0, 0.55 + (START[1] - 0.55) * r, START[2] * Math.pow(r, 1.45)};
   }

   static double[] chunkLocal(int i, double t) {
      double a = CHUNKS[i][0];
      double land = CHUNKS[i][1];
      double apex = CHUNKS[i][2];
      double fly = CHUNKS[i][3];
      if (!(t < 0.0) && !(t > fly + 46.0 + 14.0)) {
         double u = Math.min(1.0, t / fly);
         double hop = t > fly && t < fly + 5.0 ? 0.35 * Math.sin(Math.PI * (t - fly) / 5.0) : 0.0;
         double r = 0.8 + (land - 0.8) * u + (t > fly ? 0.3 * Math.min(1.0, (t - fly) / 5.0) : 0.0);
         double sink = Math.max(0.0, t - fly - 46.0) / 14.0;
         return new double[]{Math.sin(a) * r, 0.22 + 4.0 * apex * u * (1.0 - u) + hop - 0.5 * sink, Math.cos(a) * r};
      } else {
         return null;
      }
   }
}
