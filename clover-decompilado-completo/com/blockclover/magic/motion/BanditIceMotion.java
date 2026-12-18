package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveMotion;

public final class BanditIceMotion implements CloverMoveMotion {
   private static final double[] DISTANCE = new double[]{1.7, 3.1, 4.45};
   private static final double[] SIDE = new double[]{0.1, -0.13, 0.07};

   @Override
   public double[] path(String fn, double local, CloverMoveMotion.Context c) {
      double k = c.start() + local;

      return switch (fn) {
         case "heading" -> HedgeMagicMotion.heading(c);
         case "apex" -> HedgeMagicMotion.floor(c, 0.0, 0.0, -0.007);
         case "rime" -> HedgeMagicMotion.floor(c, 0.0, 0.0, -0.011);
         case "palm" -> HedgeMagicMotion.palm(c, k, 0.24);
         case "shard", "point", "hit", "fleck" -> shard(fn, k, c);
         case "icicle", "front" -> {
            int i = fn.equals("icicle") ? (int)c.params().num("k", 0.0) : Math.min(2, (int)Math.floor(k - c.beat("impact") + 4.0));
            if (i >= 0 && !(k < c.beat("impact") - 4.0 + i)) {
               double[] h = HedgeMagicMotion.heading(c);
               yield HedgeMagicMotion.floor(c, h[0] * DISTANCE[i] - h[2] * SIDE[i], h[2] * DISTANCE[i] + h[0] * SIDE[i], 0.0);
            } else {
               yield null;
            }
         }
         case "patch", "field", "tell", "gust" -> patch(fn, k, c);
         default -> throw new IllegalArgumentException(fn);
      };
   }

   private static double[] shard(String fn, double k, CloverMoveMotion.Context c) {
      double travel = c.beat("travel");
      double impact = c.beat("impact");
      if (fn.equals("shard") && k <= travel) {
         return HedgeMagicMotion.palm(c, k, 0.26);
      } else {
         double[] a = HedgeMagicMotion.palm(c, fn.equals("point") ? Math.min(k, travel) : travel, 0.26);
         double[] target = c.anchor("target", impact);
         double flat = Math.hypot(target[0], target[2] + 0.3);
         double scale = Math.min(1.0, 10.0 / Math.max(1.0E-12, flat));
         double[] delta = HedgeMagicMotion.add(new double[]{target[0] * scale, target[1], (target[2] + 0.3) * scale}, a, -1.0);
         double[] b = HedgeMagicMotion.add(a, HedgeMagicMotion.unit(delta), Math.max(0.0, HedgeMagicMotion.length(delta) - 0.1));

         return switch (fn) {
            case "shard" -> HedgeMagicMotion.add(a, HedgeMagicMotion.add(b, a, -1.0), Math.min(1.0, (k - travel) / (impact - travel)));
            case "point" -> HedgeMagicMotion.unit(HedgeMagicMotion.add(b, a, -1.0));
            case "hit" -> k < impact - 1.0 ? null : HedgeMagicMotion.add(b, HedgeMagicMotion.unit(HedgeMagicMotion.add(b, a, -1.0)), 0.012 * (k - impact));
            case "fleck" -> {
               double[] feet = c.anchor("target_feet", impact);
               yield feet[1] - c.env().groundY(feet[0], feet[2], feet[1]) > 0.5 ? null : HedgeMagicMotion.floor(c, b[0], b[2], 0.0);
            }
            default -> throw new IllegalArgumentException(fn);
         };
      }
   }

   private static double[] patch(String fn, double k, CloverMoveMotion.Context c) {
      double[] target = c.anchor("target_feet", c.beat("release"));
      double scale = Math.min(1.0, 8.0 / Math.max(1.0E-12, Math.hypot(target[0], target[2])));
      double[] centre = HedgeMagicMotion.floor(c, target[0] * scale, target[2] * scale, 0.0);

      return switch (fn) {
         case "field" -> centre;
         case "patch", "tell" -> HedgeMagicMotion.add(centre, new double[]{0.0, 1.0, 0.0}, fn.equals("patch") ? -0.003 : -0.007);
         case "gust" -> {
            if (!(k < 14.0) && !(k > 19.0)) {
               double[] a = HedgeMagicMotion.palm(c, 14.0, 0.24);
               double[] near = HedgeMagicMotion.add(centre, HedgeMagicMotion.heading(c), -2.5);
               double y = HedgeMagicMotion.floor(c, near[0], near[2], 0.12)[1];
               double u = (k - 14.0) / 5.0;
               double ease = 1.0 - (1.0 - u) * (1.0 - u);
               yield new double[]{a[0] + (near[0] - a[0]) * u, a[1] + (y - a[1]) * ease, a[2] + (near[2] - a[2]) * u};
            } else {
               yield null;
            }
         }
         default -> throw new IllegalArgumentException(fn);
      };
   }
}
