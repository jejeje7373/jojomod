package com.blockclover.magic;

public final class CloverSekkePaths {
   public static final CloverMoveMotion MOTION = CloverSampledPaths.MOTION;

   private CloverSekkePaths() {
   }

   public static double[] sample(String move, int layer, String fn, double tick, boolean first) {
      return CloverSampledPaths.sample(move, layer, fn, tick, first);
   }

   public static void preload(String id) {
      CloverSampledPaths.preload(id);
   }

   public static double[] whipFaceAnchor(int lash) {
      int snap = CloverSekkeKit.page("sekke_mana_whip").lashes().get(lash).contact();
      return sample("sekke_mana_whip", -1, "line32", snap, false);
   }

   public static double[] retarget(double[] point, double[] bakedHand, double[] bakedTarget, double[] hand, double[] target, boolean direction, double limit) {
      double[] old = delta(bakedTarget, bakedHand);
      double[] aim = delta(target, hand);
      double length = length(old);
      double reach = length(aim);
      if (!(length < 1.0E-7) && !(reach < 1.0E-7)) {
         for (int i = 0; i < 3; i++) {
            old[i] /= length;
            aim[i] /= reach;
         }

         double scale = Math.min(limit, reach) / length;
         double lateral = Double.isFinite(limit) && !direction ? scale : 1.0;
         double[] delta = direction ? point : delta(point, bakedHand);
         double[] right = right(old);
         double[] newRight = right(aim);
         double[] up = cross(right, old);
         double[] newUp = cross(newRight, aim);
         double x = dot(delta, right) * lateral;
         double y = dot(delta, up) * lateral;
         double z = dot(delta, old) * (direction ? 1.0 : scale);
         return new double[]{
            (direction ? 0.0 : hand[0]) + x * newRight[0] + y * newUp[0] + z * aim[0],
            (direction ? 0.0 : hand[1]) + x * newRight[1] + y * newUp[1] + z * aim[1],
            (direction ? 0.0 : hand[2]) + x * newRight[2] + y * newUp[2] + z * aim[2]
         };
      } else {
         return direction ? (double[])point.clone() : (double[])hand.clone();
      }
   }

   private static double[] right(double[] d) {
      double h = Math.hypot(d[0], d[2]);
      return h < 1.0E-7 ? new double[]{1.0, 0.0, 0.0} : new double[]{-d[2] / h, 0.0, d[0] / h};
   }

   private static double[] delta(double[] a, double[] b) {
      return new double[]{a[0] - b[0], a[1] - b[1], a[2] - b[2]};
   }

   private static double dot(double[] a, double[] b) {
      return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
   }

   private static double length(double[] a) {
      return Math.sqrt(dot(a, a));
   }

   private static double[] cross(double[] a, double[] b) {
      return new double[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
   }
}
