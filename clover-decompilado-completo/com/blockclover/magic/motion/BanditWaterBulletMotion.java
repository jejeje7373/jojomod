package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveMotion;

public final class BanditWaterBulletMotion implements CloverMoveMotion {
   private static final double[] LAG = new double[]{1.1, 1.9, 2.6};
   private static final double[] SIZE = new double[]{0.5, 0.38, 0.27};

   private static double[] end(CloverMoveMotion.Context c) {
      double[] f = HedgeMagicMotion.heading(c);
      double[] target = c.anchor("target", c.beat("impact"));
      double reach = Math.clamp(target[0] * f[0] + target[2] * f[2] - 0.3, 0.5, 9.0);
      return new double[]{f[0] * reach, target[1], f[2] * reach};
   }

   private static double[] flight(double k, CloverMoveMotion.Context c) {
      double travel = c.beat("travel");
      if (k <= travel) {
         return HedgeMagicMotion.palm(c, k, 0.24);
      } else {
         double[] a = HedgeMagicMotion.palm(c, travel, 0.24);
         double u = Math.min(1.0, (k - travel) / (c.beat("impact") - travel));
         double[] p = HedgeMagicMotion.add(a, HedgeMagicMotion.add(end(c), a, -1.0), u);
         double[] f = HedgeMagicMotion.heading(c);
         double w = 0.055 * Math.sin(Math.PI * u);
         double angle = (Math.PI * 3) * u;
         return new double[]{p[0] - f[2] * w * Math.sin(angle), p[1] + 0.7 * w * (Math.cos(angle) - 1.0), p[2] + f[0] * w * Math.sin(angle)};
      }
   }

   @Override
   public double[] path(String fn, double local, CloverMoveMotion.Context c) {
      double k = c.start() + local;
      double travel = c.beat("travel");
      double impact = c.beat("impact");

      return switch (fn) {
         case "ball" -> k > impact ? null : flight(k, c);
         case "ballDir" -> {
            double t = Math.clamp(k, travel + 0.05, impact - 0.05);
            yield HedgeMagicMotion.unit(HedgeMagicMotion.add(flight(t + 0.05, c), flight(t - 0.05, c), -1.0));
         }
         case "bead" -> {
            int i = (int)c.params().num("k", 0.0);
            double at = k - LAG[i];
            if (!(at < travel + 0.4) && !(at > impact)) {
               double[] p = flight(at, c);
               p[1] -= 0.035 * (i + 1);
               yield p;
            } else {
               yield null;
            }
         }
         case "hit", "hitDir" -> {
            double[] b = end(c);
            double[] dir = HedgeMagicMotion.unit(HedgeMagicMotion.add(b, HedgeMagicMotion.palm(c, travel, 0.24), -1.0));
            yield fn.equals("hitDir") ? dir : (k < impact ? null : HedgeMagicMotion.add(b, dir, 0.02 * (k - impact)));
         }
         case "ground", "past" -> {
            boolean past = fn.equals("past");
            double[] p = HedgeMagicMotion.add(end(c), HedgeMagicMotion.heading(c), past ? 1.0 : 0.0);
            yield HedgeMagicMotion.floor(c, p[0], p[2], past ? 0.05 : 0.0);
         }
         case "origin" -> HedgeMagicMotion.floor(c, 0.0, 0.0, 0.0);
         case "lineDir" -> HedgeMagicMotion.heading(c);
         default -> throw new IllegalArgumentException(fn);
      };
   }

   @Override
   public double scale(String fn, double local, CloverMoveMotion.Context c) {
      if (!fn.equals("beadScale")) {
         throw new IllegalArgumentException(fn);
      } else {
         return SIZE[(int)c.params().num("k", 0.0)];
      }
   }
}
