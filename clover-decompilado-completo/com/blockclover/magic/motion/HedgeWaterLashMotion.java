package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveMotion;
import java.util.function.DoubleFunction;

public final class HedgeWaterLashMotion implements CloverMoveMotion {
   private static HedgeWaterLashMotion.Stream stream(CloverMoveMotion.Context c, double k) {
      double launch = c.beat("travel");
      double impact = c.beat("impact");
      if (!(k < launch) && !(k > impact + 3.0)) {
         double[] f = HedgeMagicMotion.heading(c);
         double[] h = HedgeMagicMotion.palm(c, k, 0.28);
         double[] v = HedgeMagicMotion.add(HedgeMagicMotion.floor(c, f[0] * 2.3, f[2] * 2.3, 0.13), h, -1.0);
         double drop = Math.max(HedgeMagicMotion.length(v), 1.0E-9);
         double total = drop + 7.0 - 2.3;
         double[] down = HedgeMagicMotion.unit(v);
         if (k >= impact) {
            return new HedgeWaterLashMotion.Stream(h, total, drop, f, s -> s < drop ? down : f);
         } else {
            double u = (k - launch) / (impact - launch);
            double shown = total * Math.pow(Math.min(1.0, u / 0.8), 0.85);
            double[] jet = new double[]{f[0] * Math.cos(0.6), Math.sin(0.6), f[2] * Math.cos(0.6)};
            return new HedgeWaterLashMotion.Stream(
               h,
               shown,
               drop,
               f,
               s -> {
                  double q = Math.clamp((u - 0.35 * s / total) / 0.65, 0.0, 1.0);
                  double ease = q * q * (3.0 - 2.0 * q);
                  double[] to = s < drop ? down : f;
                  double angle = Math.acos(Math.clamp(jet[0] * to[0] + jet[1] * to[1] + jet[2] * to[2], -1.0, 1.0));
                  double sine = Math.sin(angle);
                  if (sine < 1.0E-4) {
                     return to;
                  } else {
                     double left = Math.sin((1.0 - ease) * angle) / sine;
                     return HedgeMagicMotion.unit(
                        HedgeMagicMotion.add(new double[]{jet[0] * left, jet[1] * left, jet[2] * left}, to, Math.sin(ease * angle) / sine)
                     );
                  }
               }
            );
         }
      } else {
         return null;
      }
   }

   @Override
   public double[] path(String fn, double local, CloverMoveMotion.Context c) {
      double k = c.start() + local;
      double impact = c.beat("impact");
      if (fn.equals("orb")) {
         return k > impact + 1.0 ? null : HedgeMagicMotion.palm(c, k, 0.28);
      } else if (fn.equals("lineDir")) {
         return HedgeMagicMotion.heading(c);
      } else if (fn.equals("origin")) {
         return HedgeMagicMotion.floor(c, 0.0, 0.0, 0.0);
      } else if (!fn.equals("tip") && !fn.matches("s[1-7]")) {
         HedgeWaterLashMotion.Stream stream = stream(c, Math.min(k, impact + 3.0));
         if (!fn.equals("head") && !fn.equals("headDir")) {
            boolean facing = fn.equals("beadDir");
            if (!facing && !fn.equals("bead")) {
               throw new IllegalArgumentException(fn);
            } else {
               double[] hidden = facing ? new double[]{0.0, 0.0, -1.0} : null;
               if (stream == null) {
                  return hidden;
               } else {
                  double s = stream.pieceLength(c);
                  if (!(s > stream.out - 0.1) && (!(k >= impact) || !(s > stream.dropLength + 0.15))) {
                     double[] dir = stream.direction.apply(s);
                     double[] pos = stream.point(c, s);
                     double fall = k - impact - 3.0 - 1.5 * (1.0 - s / stream.dropLength);
                     if (!(k <= impact + 3.0) && !(fall <= 0.0)) {
                        pos[0] += 0.04 * fall * dir[0];
                        pos[1] -= 0.0225 * fall * fall;
                        pos[2] += 0.04 * fall * dir[2];
                        if (!(pos[1] < HedgeMagicMotion.floor(c, pos[0], pos[2], 0.05)[1]) && !(fall > 7.0)) {
                           return facing ? HedgeMagicMotion.unit(new double[]{dir[0], dir[1] - 0.045 * fall, dir[2]}) : pos;
                        } else {
                           return hidden;
                        }
                     } else {
                        return facing ? dir : pos;
                     }
                  } else {
                     return hidden;
                  }
               }
            }
         } else {
            boolean visible = k < impact && stream != null && stream.out > 0.15;
            return fn.equals("head")
               ? (visible ? stream.point(c, stream.out) : null)
               : (visible ? stream.direction.apply(stream.out) : HedgeMagicMotion.heading(c));
         }
      } else {
         double d = fn.equals("tip") ? 6.65 : fn.charAt(1) - '0' - 0.3;
         double[] f = HedgeMagicMotion.heading(c);
         return HedgeMagicMotion.floor(c, f[0] * d, f[2] * d, 0.05);
      }
   }

   @Override
   public double scale(String fn, double local, CloverMoveMotion.Context c) {
      if (!fn.equals("beadScale")) {
         throw new IllegalArgumentException(fn);
      } else {
         double k = c.start() + local;
         HedgeWaterLashMotion.Stream stream = stream(c, Math.min(k, c.beat("impact") + 3.0));
         if (stream == null) {
            return 1.0;
         } else {
            double s = stream.pieceLength(c);
            double u = s / (stream.dropLength + 7.0 - 2.3);
            double swell = 0.1 * Math.sin((Math.PI * 2) * s / 1.3 + 0.8) + 0.16 * Math.sin((Math.PI * 2) * s / 3.4 + 2.1);
            double m = ((s - 1.4 * (k - c.beat("travel"))) % 1.9 + 1.9) % 1.9 - 0.95;
            return Math.max(0.55, (1.0 + swell + 0.42 * Math.exp(-m * m / 0.0968)) * (0.82 + 0.3 * u));
         }
      }
   }

   private record Stream(double[] hand, double out, double dropLength, double[] forward, DoubleFunction<double[]> direction) {
      double pieceLength(CloverMoveMotion.Context c) {
         double j = c.params().num("j0", 0.0) + c.params().num("dj", 0.0) * c.params().num("k", 0.0);
         return (j + 0.5) * (this.dropLength + 7.0 - 2.3) / 30.0;
      }

      double[] point(CloverMoveMotion.Context c, double s) {
         double[] p = this.hand;

         for (double a = 0.0; a < s; a += 0.0625) {
            double step = Math.min(0.0625, s - a);
            p = HedgeMagicMotion.add(p, this.direction.apply(a + step / 2.0), step);
         }

         p[1] = Math.max(HedgeMagicMotion.floor(c, p[0], p[2], 0.13)[1], p[1]);
         return p;
      }
   }
}
