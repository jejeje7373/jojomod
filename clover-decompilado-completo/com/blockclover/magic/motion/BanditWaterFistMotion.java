package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveMotion;

public final class BanditWaterFistMotion implements CloverMoveMotion {
   private static final double RANGE = 8.0;
   private static final double BOTTOM = 1.25;
   private static final double HOVER = 3.9;
   private static final double WIND = 0.45;
   private static final double FORM = 11.0;
   private static final double DROP = 6.0;
   private static final double SINK = 2.0;
   private static final double BLOBS = 6.0;
   private static final double PERIOD = 7.0;
   private static final double STREAM_END = 16.0;
   private static final double TAIL_UP = 0.8;
   private static final double TELL_Y = -0.007;
   private static final double MARK_Y = -0.011;
   private static final double GRIP = 0.26;

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context c) {
      double k = c.start() + t;
      double travel = c.beat("travel");
      double impact = c.beat("impact");

      return switch (fn) {
         case "heading" -> HedgeMagicMotion.heading(c);
         case "tell" -> centre(c, -0.007);
         case "mark" -> centre(c, -0.011);
         case "field" -> centre(c, 0.0);
         case "gather" -> gather(c, k);
         case "fist" -> !(k < 11.0) && !(k > impact + 2.0) ? centre(c, height(c, k)) : null;
         case "palm" -> HedgeMagicMotion.palm(c, k, 0.26);
         case "stream" -> {
            double p = blob(c, k);
            if (Double.isNaN(p)) {
               yield null;
            } else {
               double[] a = HedgeMagicMotion.palm(c, k, 0.26);
               double[] b = gather(c, k);
               double[] side = HedgeMagicMotion.heading(c);
               double e = p * p * (3.0 - 2.0 * p);
               double sway = 0.22 * Math.sin(Math.PI * p) * Math.sin(2.4 * c.params().num("k", 0.0));
               yield new double[]{
                  a[0] + (b[0] - a[0]) * e - side[2] * sway, a[1] + (b[1] - a[1]) * p + 0.9 * Math.sin(Math.PI * p), a[2] + (b[2] - a[2]) * e + side[0] * sway
               };
            }
         }
         case "tail" -> !(k < travel + 6.0) && !(k > impact + 2.0) ? centre(c, height(c, k) + 0.8) : null;
         default -> throw new IllegalArgumentException(fn);
      };
   }

   @Override
   public double scale(String fn, double t, CloverMoveMotion.Context c) {
      double k = c.start() + t;
      double travel = c.beat("travel");
      double impact = c.beat("impact");

      return switch (fn) {
         case "fistScale" -> (0.3 + 0.7 * smooth((k - 11.0) / (travel - 3.0 - 11.0)))
            * (1.0 + 0.07 * Math.sin(Math.PI * Math.clamp((k - travel) / 4.0, 0.0, 1.0)));
         case "streamScale" -> {
            double p = blob(c, k);
            yield Double.isNaN(p) ? 0.0 : 0.7 + 0.55 * Math.sin(Math.PI * Math.min(1.0, p * 1.3));
         }
         case "tailScale" -> (0.25 + 0.75 * smooth((k - travel - 6.0) / (impact - travel - 6.0 - 1.0))) * (1.0 - smooth((k - impact + 1.0) / 3.0));
         default -> throw new IllegalArgumentException(fn);
      };
   }

   static double smooth(double x) {
      double t = Math.clamp(x, 0.0, 1.0);
      return t * t * (3.0 - 2.0 * t);
   }

   private static double[] centre(CloverMoveMotion.Context c, double lift) {
      double[] g = c.anchor("target_feet", c.beat("release"));
      double d = Math.hypot(g[0], g[2]);
      double k = d > 8.0 ? 8.0 / d : 1.0;
      return HedgeMagicMotion.floor(c, g[0] * k, g[2] * k, lift);
   }

   private static double height(CloverMoveMotion.Context c, double tick) {
      double release = c.beat("release");
      double travel = c.beat("travel");
      double go = travel + 6.0;
      if (tick <= travel) {
         return 3.9 + 0.06 * Math.sin(0.45 * (tick - release));
      } else {
         double top = 3.9 + 0.06 * Math.sin(0.45 * (travel - release)) + 0.45;
         if (tick <= go) {
            return top - 0.45 * (1.0 - smooth((tick - travel) / 6.0));
         } else {
            double u = (tick - go) / (c.beat("impact") - go);
            return u <= 1.0 ? top + (1.25 - top) * u * u : 1.25 - (top - 1.25) * 2.0 * (u - 1.0);
         }
      }
   }

   private static double[] gather(CloverMoveMotion.Context c, double k) {
      return centre(c, height(c, Math.min(k, c.beat("travel"))));
   }

   private static double blob(CloverMoveMotion.Context c, double tick) {
      double start = c.beat("release") + 4.0;
      double k = c.params().num("k", 0.0) / 6.0;
      double q = (tick - start) / 7.0 - k;
      return !(q < 0.0) && !((Math.floor(q) + k) * 7.0 + start > 16.0) ? q - Math.floor(q) : Double.NaN;
   }
}
