package com.jojo.mod.stand.theworld;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public final class TheWorldRoadRollerMotion {
   private TheWorldRoadRollerMotion() {
   }

   public static Vec3 roadRollerPosition(TheWorldRoadRollerMotion.MotionPlan plan, float age) {
      if (plan == null) {
         return Vec3.ZERO;
      } else {
         Vec3 impactOrigin = initialImpactRoadRollerPosition(plan);
         if (age < 250.0F) {
            return roadRollerForPlayerFeet(plan, flightPlayerPosition(plan, age, impactOrigin), age);
         } else if (age < 260.0F) {
            return impactOrigin;
         } else if (age < 310.0F) {
            return impactOrigin.add(0.0, -rushCompression(age), 0.0);
         } else if (age < 350.0F) {
            double contactY = contactOriginY(plan);
            float slamStart = 340.0F;
            if (age < slamStart) {
               return withY(impactOrigin, contactY - 0.0);
            } else {
               float t = progress(age, slamStart, 350.0F);
               double y = lerp(contactY - 0.0, contactY - 0.0, (double)easeOutCubic(t));
               return withY(impactOrigin, y);
            }
         } else {
            return withY(impactOrigin, contactOriginY(plan) - 0.0);
         }
      }
   }

   public static Vec3 playerPosition(TheWorldRoadRollerMotion.MotionPlan plan, float age) {
      if (plan == null) {
         return Vec3.ZERO;
      } else {
         Vec3 impactOrigin = initialImpactRoadRollerPosition(plan);
         return age < 250.0F ? flightPlayerPosition(plan, age, impactOrigin) : playerOnRoller(plan, roadRollerPosition(plan, age), age);
      }
   }

   private static Vec3 flightPlayerPosition(TheWorldRoadRollerMotion.MotionPlan plan, float age, Vec3 impactOrigin) {
      Vec3 start = plan.start();
      Vec3 impactPlayer = playerOnRoller(plan, impactOrigin, 250.0F);
      Vec3 apexPlayer = new Vec3(impactPlayer.x, plan.apexY(), impactPlayer.z);
      if (age <= 16.0F) {
         return start;
      } else if (age < 120.0F) {
         float t = progress(age, 16.0F, 120.0F);
         float launched = launchRise(t);
         return lerp(start, apexPlayer, (double)launched);
      } else if (age < 250.0F) {
         float fallProgress = stagedImpactFall(age);
         return lerp(apexPlayer, impactPlayer, (double)fallProgress);
      } else {
         return impactPlayer;
      }
   }

   private static Vec3 initialImpactRoadRollerPosition(TheWorldRoadRollerMotion.MotionPlan plan) {
      Vec3 impactPlayerOffset = RoadRollerRigTransform.playerToWorld(Vec3.ZERO, plan.yaw(), 250.0F);
      return new Vec3(plan.start().x - impactPlayerOffset.x, contactOriginY(plan) - 0.0, plan.start().z - impactPlayerOffset.z);
   }

   private static double contactOriginY(TheWorldRoadRollerMotion.MotionPlan plan) {
      Vec3 target = TheWorldRoadRollerTuning.offsetTarget(plan.target(), plan.yaw());
      return target.y - TheWorldRoadRollerTuning.renderedModelMinimumY(250.0F);
   }

   private static Vec3 roadRollerForPlayerFeet(TheWorldRoadRollerMotion.MotionPlan plan, Vec3 playerFeetPosition, float age) {
      return roadRollerForPlayerFeetAtYaw(plan, playerFeetPosition, age, plan.yaw());
   }

   public static Vec3 roadRollerForPlayerFeetAtYaw(TheWorldRoadRollerMotion.MotionPlan plan, Vec3 playerFeetPosition, float age, float visualYaw) {
      Vec3 attachmentOffset = RoadRollerRigTransform.playerToWorld(Vec3.ZERO, visualYaw, age);
      return playerFeetPosition.subtract(attachmentOffset);
   }

   public static Vec3 playerOnRoller(TheWorldRoadRollerMotion.MotionPlan plan, Vec3 roadRollerPosition, float age) {
      return RoadRollerRigTransform.playerToWorld(roadRollerPosition, plan.yaw(), age);
   }

   public static float playerBodyYaw(TheWorldRoadRollerMotion.MotionPlan plan) {
      return plan == null ? 0.0F : playerBodyYaw(plan.yaw());
   }

   public static float playerBodyYaw(float baseYaw) {
      return Mth.wrapDegrees(baseYaw + 180.0F);
   }

   public static Vec3 forwardFromYaw(float yawDegrees) {
      float radians = yawDegrees * 0.017453292F;
      return new Vec3((double)(-Mth.sin(radians)), 0.0, (double)Mth.cos(radians));
   }

   private static double rushCompression(float age) {
      double depth = 0.0;
      depth += compressionPulse(age, 268.0F, 276.0F, 0.1);
      depth += compressionPulse(age, 280.0F, 288.0F, 0.1);
      depth += compressionPulse(age, 292.0F, 300.0F, 0.1);
      depth += compressionPulse(age, 302.0F, 310.0F, 0.1);
      return Math.max(0.0, depth);
   }

   private static double compressionPulse(float age, float start, float end, double amount) {
      if (age <= start) {
         return 0.0;
      } else {
         return age >= end ? amount : amount * (double)easeOutCubic(progress(age, start, end));
      }
   }

   private static float progress(float value, float start, float end) {
      return end <= start ? 1.0F : Mth.clamp((value - start) / (end - start), 0.0F, 1.0F);
   }

   private static float launchRise(float t) {
      float clamped = Mth.clamp(t, 0.0F, 1.0F);
      float punch = 0.55F;
      return Mth.clamp((1.0F + punch) * clamped - punch * clamped * clamped, 0.0F, 1.0F);
   }

   private static float stagedImpactFall(float age) {
      if (age <= 120.0F) {
         return 0.0F;
      } else if (age < 180.0F) {
         float t = progress(age, 120.0F, 180.0F);
         return Mth.lerp(t, 0.0F, 0.78F);
      } else if (age < 230.0F) {
         float t = progress(age, 180.0F, 230.0F);
         return Mth.lerp(t, 0.78F, 0.92F);
      } else {
         float t = progress(age, 230.0F, 250.0F);
         float accelerated = t * t;
         return Mth.lerp(accelerated, 0.92F, 1.0F);
      }
   }

   private static float easeOutCubic(float t) {
      float clamped = Mth.clamp(t, 0.0F, 1.0F);
      float inverse = 1.0F - clamped;
      return 1.0F - inverse * inverse * inverse;
   }

   private static Vec3 lerp(Vec3 start, Vec3 end, double t) {
      return new Vec3(lerp(start.x, end.x, t), lerp(start.y, end.y, t), lerp(start.z, end.z, t));
   }

   private static Vec3 withY(Vec3 value, double y) {
      return new Vec3(value.x, y, value.z);
   }

   private static double lerp(double start, double end, double t) {
      return start + (end - start) * t;
   }

   public static record MotionPlan(Vec3 start, Vec3 target, double leapY, double apexY, double revealRollerY, float yaw) {
      public MotionPlan(Vec3 start, Vec3 target, double leapY, double apexY, double revealRollerY, float yaw) {
         start = start == null ? Vec3.ZERO : start;
         target = target == null ? Vec3.ZERO : target;
         this.start = start;
         this.target = target;
         this.leapY = leapY;
         this.apexY = apexY;
         this.revealRollerY = revealRollerY;
         this.yaw = yaw;
      }
   }
}
