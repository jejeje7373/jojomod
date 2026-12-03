package com.jojo.mod.stand.theworld;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public final class RoadRollerRigTransform {
   private RoadRollerRigTransform() {
   }

   public static Vec3 rigPivotLocal() {
      return new Vec3(0.0, 3.475, 0.6);
   }

   public static Vec3 roadRollerChildPoint(Vec3 rawModelPoint) {
      return rawModelPoint.add(0.0, 1.6, 0.6);
   }

   public static Vec3 playerChildPoint() {
      Vec3 legacyPlayer = new Vec3(0.0, 3.375, -0.375);
      Vec3 legacyPivot = new Vec3(0.0, 1.875, 0.0);
      Vec3 relative = legacyPlayer.subtract(legacyPivot);
      relative = rotateX(relative, -34.0F);
      relative = rotateZ(relative, 0.0F);
      Vec3 legacyReferencePosition = legacyPivot.add(relative);
      Vec3 rigPivot = rigPivotLocal();
      Vec3 rigRelative = legacyReferencePosition.subtract(rigPivot);
      rigRelative = rotateZ(rigRelative, -0.0F);
      rigRelative = rotateX(rigRelative, 34.0F);
      return rigPivot.add(rigRelative);
   }

   public static Vec3 transformChildLocal(Vec3 childPoint, float age) {
      Vec3 pivot = rigPivotLocal();
      Vec3 relative = childPoint.subtract(pivot);
      relative = rotateX(relative, rootPitchDegrees(age));
      relative = rotateZ(relative, rootRollDegrees(age));
      return pivot.add(relative);
   }

   public static Vec3 childToWorld(Vec3 rigOrigin, float authoredYaw, Vec3 childPoint, float age) {
      Vec3 transformed = transformChildLocal(childPoint, age);
      return rigOrigin.add(rotateY(transformed, rootRenderYawDegrees(authoredYaw)));
   }

   public static Vec3 playerToWorld(Vec3 rigOrigin, float authoredYaw, float age) {
      return childToWorld(rigOrigin, authoredYaw, playerChildPoint(), age);
   }

   public static Vec3 roadRollerModelPointToWorld(Vec3 rigOrigin, float authoredYaw, Vec3 rawModelPoint, float age) {
      return childToWorld(rigOrigin, authoredYaw, roadRollerChildPoint(rawModelPoint), age);
   }

   public static Vec3 transformedRoadRollerModelPointLocal(Vec3 rawModelPoint, float age) {
      return transformChildLocal(roadRollerChildPoint(rawModelPoint), age);
   }

   public static double renderedModelMinimumY(float age) {
      double minimum = 1.0 / 0.0;

      for (double x : new double[]{-1.6875, 1.6875}) {
         for (double y : new double[]{0.25, 3.78125}) {
            for (double z : new double[]{-2.625, 3.1875}) {
               minimum = Math.min(minimum, transformedRoadRollerModelPointLocal(new Vec3(x, y, z), age).y);
            }
         }
      }

      return minimum;
   }

   public static double renderedModelMaximumY(float age) {
      double maximum = -1.0 / 0.0;

      for (double x : new double[]{-1.6875, 1.6875}) {
         for (double y : new double[]{0.25, 3.78125}) {
            for (double z : new double[]{-2.625, 3.1875}) {
               maximum = Math.max(maximum, transformedRoadRollerModelPointLocal(new Vec3(x, y, z), age).y);
            }
         }
      }

      return maximum;
   }

   public static float rootPitchDegrees(float age) {
      return TheWorldRoadRollerTuning.modelPitchDegrees(age);
   }

   public static float rootRollDegrees(float age) {
      return 0.0F;
   }

   public static float rootRenderYawDegrees(float authoredYaw) {
      return TheWorldRoadRollerTuning.modelRenderYawDegrees(authoredYaw);
   }

   public static float playerOuterPitchDegrees(float age) {
      return -rootPitchDegrees(age);
   }

   private static Vec3 rotateX(Vec3 value, float degrees) {
      float radians = degrees * 0.017453292F;
      double cos = (double)Mth.cos(radians);
      double sin = (double)Mth.sin(radians);
      return new Vec3(value.x, value.y * cos - value.z * sin, value.y * sin + value.z * cos);
   }

   private static Vec3 rotateZ(Vec3 value, float degrees) {
      float radians = degrees * 0.017453292F;
      double cos = (double)Mth.cos(radians);
      double sin = (double)Mth.sin(radians);
      return new Vec3(value.x * cos - value.y * sin, value.x * sin + value.y * cos, value.z);
   }

   private static Vec3 rotateY(Vec3 value, float degrees) {
      float radians = degrees * 0.017453292F;
      double cos = (double)Mth.cos(radians);
      double sin = (double)Mth.sin(radians);
      return new Vec3(value.x * cos + value.z * sin, value.y, -value.x * sin + value.z * cos);
   }
}
