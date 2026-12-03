package com.jojo.mod.stand.theworld;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public final class TheWorldRoadRollerTuning {
   public static final float ASCENT_LAUNCH_PUNCH = 0.55F;
   public static final float DESCENT_PROGRESS_AT_9_SECONDS = 0.78F;
   public static final float DESCENT_PROGRESS_AT_11_5_SECONDS = 0.92F;
   public static final double TARGET_SIDE_OFFSET = 0.0;
   public static final double TARGET_FORWARD_OFFSET = 0.0;
   public static final double TARGET_UP_OFFSET = 0.0;
   public static final float MODEL_YAW_OFFSET_DEGREES = 180.0F;
   public static final float AIR_MODEL_PITCH_DEGREES = -70.0F;
   public static final float PLAYER_ATTACHMENT_REFERENCE_PITCH_DEGREES = -34.0F;
   public static final float PLAYER_ATTACHMENT_REFERENCE_ROLL_DEGREES = 0.0F;
   public static final float GROUND_MODEL_PITCH_DEGREES = 0.0F;
   public static final float LEVEL_START_TICK = 240.0F;
   public static final float LEVEL_END_TICK = 250.0F;
   public static final float MODEL_ROLL_DEGREES = 0.0F;
   public static final double MODEL_OFFSET_X = 0.0;
   public static final double MODEL_OFFSET_Y = 1.6;
   public static final double MODEL_OFFSET_Z = 0.6;
   public static final double MODEL_PIVOT_X = 0.0;
   public static final double MODEL_PIVOT_Y = 1.875;
   public static final double MODEL_PIVOT_Z = 0.0;
   public static final double MODEL_MIN_X = -1.6875;
   public static final double MODEL_MAX_X = 1.6875;
   public static final double MODEL_MIN_Y = 0.25;
   public static final double MODEL_MAX_Y = 3.78125;
   public static final double MODEL_MIN_Z = -2.625;
   public static final double MODEL_MAX_Z = 3.1875;
   public static final double PLAYER_LOCAL_X = 0.0;
   public static final double PLAYER_LOCAL_Y = 3.375;
   public static final double PLAYER_LOCAL_Z = -0.375;
   public static final double PLAYER_GROUND_CLEARANCE = 0.0;
   public static final float PLAYER_BODY_YAW_OFFSET_DEGREES = 180.0F;
   public static final double INITIAL_BURY_DEPTH = 0.0;
   public static final double RUSH_BURY_DEPTH = 0.0;
   public static final double FINAL_BURY_DEPTH = 0.0;

   private TheWorldRoadRollerTuning() {
   }

   public static float modelPitchDegrees(float age) {
      if (age <= 240.0F) {
         return -70.0F;
      } else if (age >= 250.0F) {
         return 0.0F;
      } else {
         float t = Mth.clamp((age - 240.0F) / 10.0F, 0.0F, 1.0F);
         return Mth.lerp(t, -70.0F, 0.0F);
      }
   }

   public static Vec3 playerLocalPoint(float age) {
      return RoadRollerRigTransform.playerChildPoint();
   }

   public static double modelMinimumY(float age) {
      double minimum = 1.0 / 0.0;

      for (double x : new double[]{-1.6875, 1.6875}) {
         for (double y : new double[]{0.25, 3.78125}) {
            for (double z : new double[]{-2.625, 3.1875}) {
               minimum = Math.min(minimum, transformGeometryPoint(new Vec3(x, y, z), age).y);
            }
         }
      }

      return minimum;
   }

   public static double modelMaximumY(float age) {
      double maximum = -1.0 / 0.0;

      for (double x : new double[]{-1.6875, 1.6875}) {
         for (double y : new double[]{0.25, 3.78125}) {
            for (double z : new double[]{-2.625, 3.1875}) {
               maximum = Math.max(maximum, transformGeometryPoint(new Vec3(x, y, z), age).y);
            }
         }
      }

      return maximum;
   }

   public static double renderedModelMinimumY(float age) {
      return RoadRollerRigTransform.renderedModelMinimumY(age);
   }

   public static double renderedModelMaximumY(float age) {
      return RoadRollerRigTransform.renderedModelMaximumY(age);
   }

   public static Vec3 transformGeometryPoint(Vec3 point, float age) {
      Vec3 relative = point.subtract(0.0, 1.875, 0.0);
      relative = rotateX(relative, modelPitchDegrees(age));
      relative = rotateZ(relative, 0.0F);
      return relative.add(0.0, 1.875, 0.0);
   }

   public static Vec3 transformModelPoint(Vec3 point, float age) {
      return RoadRollerRigTransform.transformedRoadRollerModelPointLocal(point, age);
   }

   public static float modelRenderYawDegrees(float authoredYaw) {
      return Mth.wrapDegrees(180.0F - (authoredYaw + 180.0F));
   }

   public static Vec3 modelPointToWorld(Vec3 entityPosition, float authoredYaw, Vec3 localPoint, float age) {
      return RoadRollerRigTransform.childToWorld(entityPosition, authoredYaw, localPoint, age);
   }

   public static Vec3 renderedModelPointToWorld(Vec3 entityPosition, float authoredYaw, Vec3 localPoint, float age) {
      return RoadRollerRigTransform.roadRollerModelPointToWorld(entityPosition, authoredYaw, localPoint, age);
   }

   public static Vec3 offsetTarget(Vec3 target, float authoredYaw) {
      Vec3 forward = TheWorldRoadRollerMotion.forwardFromYaw(authoredYaw);
      Vec3 right = new Vec3(forward.z, 0.0, -forward.x);
      return target.add(right.scale(0.0)).add(forward.scale(0.0)).add(0.0, 0.0, 0.0);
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
