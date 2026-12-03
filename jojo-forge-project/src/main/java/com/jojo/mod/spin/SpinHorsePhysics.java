package com.jojo.mod.spin;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public final class SpinHorsePhysics {
   public static final double WALK_SPEED = 0.165;
   public static final double SPRINT_SPEED = 0.395;
   public static final double REVERSE_SPEED = 0.105;
   private static final double FORWARD_ACCELERATION = 0.0175;
   private static final double SPRINT_ACCELERATION = 0.014;
   private static final double REVERSE_ACCELERATION = 0.013;
   private static final double COAST_DECELERATION = 0.026;
   private static final double DIRECTION_CHANGE_DECELERATION = 0.045;
   private static final float LOW_SPEED_TURN_DEGREES = 7.2F;
   private static final float HIGH_SPEED_TURN_DEGREES = 3.45F;
   private static final float INPUT_DEAD_ZONE = 0.04F;

   private SpinHorsePhysics() {
   }

   public static SpinHorsePhysics.StepResult step(
      float currentYaw, double currentSpeed, float rawForward, float rawStrafe, boolean sprintRequested, int stamina
   ) {
      float forward = applyDeadZone(Mth.clamp(rawForward, -1.0F, 1.0F));
      float strafe = applyDeadZone(Mth.clamp(rawStrafe, -1.0F, 1.0F));
      boolean sprinting = sprintRequested && forward > 0.0F && stamina > 0;
      double targetSpeed;
      double acceleration;
      if (forward > 0.0F) {
         targetSpeed = (double)forward * (sprinting ? 0.395 : 0.165);
         acceleration = sprinting ? 0.014 : 0.0175;
      } else if (forward < 0.0F) {
         targetSpeed = (double)forward * 0.105;
         acceleration = 0.013;
      } else {
         targetSpeed = 0.0;
         acceleration = 0.026;
      }

      if (currentSpeed != 0.0 && targetSpeed != 0.0 && Math.signum(currentSpeed) != Math.signum(targetSpeed)) {
         targetSpeed = 0.0;
         acceleration = 0.045;
      }

      double nextSpeed = approach(currentSpeed, targetSpeed, acceleration);
      if (Math.abs(nextSpeed) < 0.0015 && Math.abs(targetSpeed) < 0.0015) {
         nextSpeed = 0.0;
      }

      double speedRatio = Mth.clamp(Math.abs(nextSpeed) / 0.395, 0.0, 1.0);
      float turnRate = Mth.lerp((float)speedRatio, 7.2F, 3.45F);
      if (nextSpeed < -0.001) {
         turnRate = -turnRate;
      }

      float nextYaw = Mth.wrapDegrees(currentYaw - strafe * turnRate);
      return new SpinHorsePhysics.StepResult(nextYaw, nextSpeed, sprinting);
   }

   public static double projectedSignedSpeed(Vec3 velocity, float yawDegrees) {
      if (velocity == null) {
         return 0.0;
      } else {
         float radians = yawDegrees * 0.017453292F;
         Vec3 forward = new Vec3((double)(-Mth.sin(radians)), 0.0, (double)Mth.cos(radians));
         return Mth.clamp(velocity.x * forward.x + velocity.z * forward.z, -0.105, 0.395);
      }
   }

   public static float movementInput(double signedSpeed) {
      if (signedSpeed > 0.001) {
         return 1.0F;
      } else {
         return signedSpeed < -0.001 ? -1.0F : 0.0F;
      }
   }

   public static float movementSpeed(double signedSpeed) {
      return (float)Math.abs(signedSpeed);
   }

   public static int sprintStaminaDrain(double signedSpeed) {
      double ratio = Mth.clamp((Math.abs(signedSpeed) - 0.165) / 0.23, 0.0, 1.0);
      return 2 + Mth.floor(ratio * 4.0);
   }

   public static double collisionBrake(double signedSpeed) {
      return signedSpeed * 0.28;
   }

   private static float applyDeadZone(float value) {
      return Math.abs(value) < 0.04F ? 0.0F : value;
   }

   private static double approach(double current, double target, double amount) {
      if (current < target) {
         return Math.min(current + amount, target);
      } else {
         return current > target ? Math.max(current - amount, target) : target;
      }
   }

   public static record StepResult(float yaw, double signedSpeed, boolean sprinting) {
   }
}
