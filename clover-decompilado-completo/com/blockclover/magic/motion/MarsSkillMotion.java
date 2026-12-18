package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;
import org.jspecify.annotations.Nullable;

public final class MarsSkillMotion {
   public static final double[] FACET_TIP = new double[]{0.192, 0.229, 0.153};

   private MarsSkillMotion() {
   }

   private static double[] unit(double x, double y, double z) {
      double l = CloverMoveCore.hypot(x, y, z);
      if (l == 0.0 || Double.isNaN(l)) {
         l = 1.0;
      }

      return new double[]{x / l, y / l, z / l};
   }

   public static double[] facetSeat(CloverMoveCore.Frame targetFrame) {
      return (double[])targetFrame.at().clone();
   }

   public static double[] facetInto(CloverMoveCore.Frame targetFrame) {
      return (double[])targetFrame.forward().clone();
   }

   public static double[] facetTip(CloverMoveCore.Frame f) {
      double[] d = f.forward();
      double n = CloverMoveCore.hypot(d[2], d[0]);
      if (n == 0.0) {
         n = 1.0;
      }

      double[] r = new double[]{-d[2] / n, 0.0, d[0] / n};
      double[] u = new double[]{r[1] * d[2] - r[2] * d[1], r[2] * d[0] - r[0] * d[2], r[0] * d[1] - r[1] * d[0]};
      double[] at = f.at();
      return new double[]{
         at[0] + r[0] * FACET_TIP[0] + u[0] * FACET_TIP[1] - d[0] * FACET_TIP[2],
         at[1] + r[1] * FACET_TIP[0] + u[1] * FACET_TIP[1] - d[1] * FACET_TIP[2],
         at[2] + r[2] * FACET_TIP[0] + u[2] * FACET_TIP[1] - d[2] * FACET_TIP[2]
      };
   }

   public static double impactRangeWeight(double[] chestOrigin, double[] contactAt) {
      double distance = CloverMoveCore.hypot(contactAt[0] - chestOrigin[0], contactAt[2] - chestOrigin[2]);
      return Math.max(0.0, Math.min(1.0, (distance - 2.5) / 3.5));
   }

   public static double[] facetSpall(double t, CloverMoveCore.Frame startTarget, double[] startChest, boolean branch, double side, int rank) {
      double[] at = startTarget.at();
      double[] fwd = startTarget.forward();
      double dx = at[0] - startChest[0];
      double dz = at[2] - startChest[2];
      double distance = CloverMoveCore.hypot(dx, dz);
      double[] right = distance > 0.001 ? new double[]{-dz / distance, 0.0, dx / distance} : new double[]{1.0, 0.0, 0.0};
      double age = Math.max(0.0, t);
      if (rank >= 0) {
         double run = 1.0 - StrictMath.exp(-0.32 * age);
         double spread = 0.4 + 0.6 * impactRangeWeight(startChest, at);
         double across = side * (1.45 + 0.52 * rank) * spread * run;
         double back = Math.min(6.0, Math.max(0.0, distance - 3.3)) * (0.88 - 0.17 * rank) * run;
         double lift = (0.48 + 0.32 * rank) * spread * StrictMath.sin(Math.PI * Math.min(age, 21.0) / 21.0);
         return new double[]{
            at[0] + right[0] * across - (distance > 0.001 ? dx / distance * back : 0.0),
            at[1] + lift,
            at[2] + right[2] * across - (distance > 0.001 ? dz / distance * back : 0.0)
         };
      } else {
         double u = 1.0 - age / (branch ? 15.0 : 14.0);
         double lift = (branch ? 1.12 : 0.86) * (1.0 - u * u);
         double across = side * (branch ? 1.48 : 1.12) * (1.0 - StrictMath.exp(-0.18 * age));
         double rebound = branch ? Math.min(3.2, Math.max(0.0, distance - 3.2) * 0.52) * (1.0 - StrictMath.exp(-0.12 * age)) : 0.0;
         double[] back = distance > 0.001 ? new double[]{-dx / distance, 0.0, -dz / distance} : new double[]{0.0, 0.0, 1.0};
         return new double[]{
            at[0] + right[0] * across + back[0] * rebound - fwd[0] * 0.16,
            at[1] + right[1] * across + back[1] * rebound - fwd[1] * 0.16 + lift,
            at[2] + right[2] * across + back[2] * rebound - fwd[2] * 0.16
         };
      }
   }

   public static double facetSpallScale(double[] startChest, double[] contactAt) {
      return 0.44 + 0.56 * impactRangeWeight(startChest, contactAt);
   }

   public static double[] fractureFacing(double[] startChest, double[] contactAt) {
      double dx = contactAt[0] - startChest[0];
      double dz = contactAt[2] - startChest[2];
      double length = CloverMoveCore.hypot(dx, dz);
      return length > 0.001 ? new double[]{dx / length, 0.0, dz / length} : new double[]{0.0, 0.0, -1.0};
   }

   public static double fractureScale(double[] startChest, double[] contactAt) {
      return 0.25 + 0.75 * impactRangeWeight(startChest, contactAt);
   }

   public static double[] facetSpallFacing(double t, double[] startForward, boolean branch, double side) {
      double twist = side * (branch ? -1.0 : 1.0) * (0.42 + t * 0.045);
      double c = StrictMath.cos(twist);
      double s = StrictMath.sin(twist);
      return unit(startForward[0] * c - startForward[2] * s, -(0.72 - t * 0.043), startForward[2] * c + startForward[0] * s);
   }

   public static double[] coverFeet(@Nullable MarsSkillMotion.WearerPose wearer) {
      return wearer != null ? new double[]{wearer.pos()[0], wearer.groundY(), wearer.pos()[2]} : new double[]{0.0, 0.0, 0.0};
   }

   public static double[] coverFacing(@Nullable MarsSkillMotion.WearerPose wearer) {
      return wearer != null ? new double[]{-StrictMath.sin(wearer.yawRad()), 0.0, -StrictMath.cos(wearer.yawRad())} : new double[]{0.0, 0.0, -1.0};
   }

   public static double[] onBone(CloverMoveCore.Frame f, double side, double out, double up, double forward) {
      double[] at = f.at();
      double[] r = f.right();
      double[] u = f.up();
      double[] fw = f.forward();
      return new double[]{
         at[0] + r[0] * side * out + u[0] * up + fw[0] * forward,
         at[1] + r[1] * side * out + u[1] * up + fw[1] * forward,
         at[2] + r[2] * side * out + u[2] * up + fw[2] * forward
      };
   }

   public static double[] glintPlateR(CloverMoveCore.Frame upperArm) {
      return onBone(upperArm, 1.0, 0.36, 0.25, 0.0);
   }

   public static double[] glintPlateL(CloverMoveCore.Frame offUpperArm) {
      return onBone(offUpperArm, -1.0, 0.36, 0.25, 0.0);
   }

   public static double[] glintFistR(CloverMoveCore.Frame hand) {
      return onBone(hand, 1.0, 0.0, -0.15, 0.0);
   }

   public static double[] glintFistL(CloverMoveCore.Frame offhand) {
      return onBone(offhand, -1.0, 0.0, -0.15, 0.0);
   }

   public static double[] peelPlate(double t, double duration, CloverMoveCore.Frame upperArm) {
      double p = Math.min(1.0, Math.max(0.0, t / Math.max(1.0, duration)));
      double out = 0.42 + 0.22 * p;
      double up = 0.3 + 0.08 * StrictMath.sin(Math.PI * p) - 0.24 * p * p;
      double[] at = upperArm.at();
      double[] r = upperArm.right();
      double[] u = upperArm.up();
      double[] fw = upperArm.forward();
      return new double[]{
         at[0] + r[0] * out + u[0] * up + fw[0] * 0.04, at[1] + r[1] * out + u[1] * up + fw[1] * 0.04, at[2] + r[2] * out + u[2] * up + fw[2] * 0.04
      };
   }

   public static double[] peelFist(double t, double duration, CloverMoveCore.Frame wrist, CloverMoveCore.Frame eye) {
      double p = Math.min(1.0, Math.max(0.0, t / Math.max(1.0, duration)));
      double[] wAt = wrist.at();
      double[] eAt = eye.at();
      double[] eR = eye.right();
      double[] eU = eye.up();
      double tx = eAt[0] - wAt[0];
      double ty = eAt[1] - wAt[1];
      double tz = eAt[2] - wAt[2];
      double distance = CloverMoveCore.hypot(tx, ty, tz);
      double skin = Math.min(0.15, Math.max(0.0, distance - 0.42)) / Math.max(0.001, distance);
      double rOff = 0.028 + 0.075 * p;
      double uOff = 0.17 + 0.075 * StrictMath.sin(Math.PI * p) - 0.055 * p;
      return new double[]{
         wAt[0] + tx * skin + eR[0] * rOff + eU[0] * uOff, wAt[1] + ty * skin + eR[1] * rOff + eU[1] * uOff, wAt[2] + tz * skin + eR[2] * rOff + eU[2] * uOff
      };
   }

   public record WearerPose(double[] pos, double groundY, double yawRad) {
   }
}
