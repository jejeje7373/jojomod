package com.blockclover.combat;

import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class StrikeExitBlend {
   static final int[] LEG_TICKS = new int[]{8, 7, 6};
   static final int[] UPPER_TICKS = new int[]{12, 11, 10};
   private static final String[] POINT_BONES = new String[]{
      "bipedHead",
      "bipedRightArm",
      "bipedLeftArm",
      "bipedRightForearm",
      "bipedLeftForearm",
      "bipedRightLeg",
      "bipedLeftLeg",
      "bipedRightShin",
      "bipedLeftShin",
      "bipedBody"
   };
   private static final float[][] POINTS = new float[][]{
      {0.0F, 30.0F, 0.0F},
      {6.0F, 18.0F, 0.0F},
      {-6.0F, 18.0F, 0.0F},
      {6.0F, 13.3F, 0.0F},
      {-6.0F, 13.3F, 0.0F},
      {2.0F, 6.0F, 0.0F},
      {-2.0F, 6.0F, 0.0F},
      {2.0F, 0.0F, 0.0F},
      {-2.0F, 0.0F, 0.0F},
      {0.0F, 21.0F, 0.0F}
   };

   private StrikeExitBlend() {
   }

   public static int legTicks(int gait) {
      return LEG_TICKS[gait];
   }

   public static int upperTicks(int gait) {
      return UPPER_TICKS[gait];
   }

   public static float legWeight(int gait, double ageTicks) {
      return smooth(ageTicks / LEG_TICKS[gait]);
   }

   public static float upperWeight(int gait, double ageTicks) {
      return smooth(ageTicks / UPPER_TICKS[gait]);
   }

   public static boolean done(int gait, double ageTicks) {
      return ageTicks >= UPPER_TICKS[gait];
   }

   public static ComboOneMotion.Pose sample(ComboOneMotion.Pose strike, ComboOneMotion.Pose gait, int kind, double ageTicks, ComboOneMotion.Arcs arcs) {
      return ComboOneMotion.layeredBlend(strike, gait, legWeight(kind, ageTicks), upperWeight(kind, ageTicks), arcs);
   }

   public static double[] jump(ComboOneMotion.Pose a, float yawA, ComboOneMotion.Pose b, float yawB) {
      double degrees = 0.0;
      double pixels = 0.0;
      double joint = -1.0;
      int stations = ComboOneMotion.spineHeights().length;

      for (int i = 0; i < 11 + stations; i++) {
         double d = i < 11 ? angle(a.boneRotation(i), b.boneRotation(i)) : angle(a.spineRotation(i - 11), b.spineRotation(i - 11));
         if (d > degrees) {
            degrees = d;
            joint = i;
         }
      }

      for (int ix = 0; ix <= POINTS.length; ix++) {
         pixels = Math.max(pixels, (double)point(a, yawA, ix).distance(point(b, yawB, ix)));
      }

      return new double[]{degrees, pixels, joint};
   }

   private static double angle(Quaternionf a, Quaternionf b) {
      return Math.toDegrees(2.0 * Math.acos(Math.min(1.0F, Math.abs(a.dot(b)))));
   }

   private static Vector3f point(ComboOneMotion.Pose pose, float yaw, int i) {
      Vector3f p;
      if (i == POINTS.length) {
         p = new Vector3f(0.0F, 0.0F, -25.0F);
         pose.sword(p, new Vector3f());
      } else {
         p = new Vector3f(POINTS[i][0], POINTS[i][1], POINTS[i][2]);
         pose.transform(POINT_BONES[i], p, new Vector3f());
      }

      return p.rotateY((float)Math.toRadians(-yaw));
   }

   static float smooth(double x) {
      float t = (float)Math.clamp(x, 0.0, 1.0);
      return t * t * (3.0F - 2.0F * t);
   }
}
