package com.jojo.mod.client.spin;

import com.jojo.mod.client.cinematic.RaceCinematicClientState;
import com.jojo.mod.spin.SpinHorsePhysics;
import com.jojo.mod.spin.SpinMountedRiderPoseMath;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

public final class SpinHorseClientController {
   private static UUID controlledHorseUuid;
   private static float steeringYaw = 0.0F / 0.0F;
   private static double signedSpeed;
   private static double mountedViewWorldYaw;
   private static double mountedHorseYawUnwrapped;
   private static float lastRenderedHorseYaw = 0.0F / 0.0F;
   private static boolean mountedViewInitialized;
   private static int mountedViewLimitSide;

   private SpinHorseClientController() {
   }

   public static boolean prepareRiddenTick(Horse horse, LivingEntity rider) {
      if (rider instanceof LocalPlayer player && isControlledHorse(horse, player)) {
         if (!horse.getUUID().equals(controlledHorseUuid)) {
            controlledHorseUuid = horse.getUUID();
            steeringYaw = horse.getYRot();
            signedSpeed = SpinHorsePhysics.projectedSignedSpeed(horse.getDeltaMovement(), steeringYaw);
            initializeMountedView(horse.getYRot(), player.getYRot());
         } else {
            float difference = Mth.wrapDegrees(horse.getYRot() - steeringYaw);
            if (Math.abs(difference) > 38.0F) {
               steeringYaw = horse.getYRot();
            } else if (Math.abs(difference) > 5.0F) {
               steeringYaw = Mth.wrapDegrees(steeringYaw + difference * 0.12F);
            }
         }

         Minecraft minecraft = Minecraft.getInstance();
         RaceCinematicClientState.ActiveView view = RaceCinematicClientState.getActiveView();
         boolean act2Cinematic = view != null && view.sceneId() == 8 && player.getId() == view.entityId0();
         float forward;
         float strafe;
         boolean sprint;
         int stamina = SpinClientData.getHorseStamina();
         if (act2Cinematic) {
            Vec3 travel = view.anchorB();
            if (travel != null && travel.horizontalDistanceSqr() > 1.0E-5) {
               steeringYaw = (float)(Mth.atan2(-travel.x, travel.z) * 57.2957763671875);
            }
            forward = horse.horizontalCollision ? 0.0F : 1.0F;
            strafe = 0.0F;
            sprint = !horse.horizontalCollision;
            stamina = 1000;
         } else {
            boolean acceptsInput = minecraft.screen == null;
            forward = acceptsInput ? player.input.forwardImpulse : 0.0F;
            strafe = acceptsInput ? player.input.leftImpulse : 0.0F;
            sprint = acceptsInput && minecraft.options.keySprint.isDown();
         }

         SpinHorsePhysics.StepResult step = SpinHorsePhysics.step(
            Float.isFinite(steeringYaw) ? steeringYaw : horse.getYRot(), signedSpeed, forward, strafe, sprint, stamina
         );
         steeringYaw = step.yaw();
         signedSpeed = horse.horizontalCollision ? SpinHorsePhysics.collisionBrake(step.signedSpeed()) : step.signedSpeed();
         double observedSpeed = SpinHorsePhysics.projectedSignedSpeed(horse.getDeltaMovement(), steeringYaw);
         if (Math.abs(observedSpeed - signedSpeed) > 0.085) {
            signedSpeed = Mth.lerp(0.28, signedSpeed, observedSpeed);
         }

         horse.setSprinting(step.sprinting() && Math.abs(signedSpeed) > 0.165);
         lockBody(horse, player, steeringYaw);
         return true;
      }

      return false;
   }

   public static Vec3 riddenInput() {
      return new Vec3(0.0, 0.0, (double)SpinHorsePhysics.movementInput(signedSpeed));
   }

   public static Vec2 riddenRotation(Horse horse) {
      return new Vec2(0.0F, Float.isFinite(steeringYaw) ? steeringYaw : horse.getYRot());
   }

   public static float riddenSpeed() {
      return SpinHorsePhysics.movementSpeed(signedSpeed);
   }

   public static float mountedRelativeViewYaw(Horse horse, LocalPlayer player) {
      if (!isControlledHorse(horse, player)) {
         return SpinMountedRiderPoseMath.relativeViewYaw(horse == null ? 0.0F : horse.getYRot(), player == null ? 0.0F : player.getYRot());
      } else {
         ensureMountedView(horse.getYRot(), player.getYRot());
         return SpinMountedRiderPoseMath.clampRelativeViewYaw((float)(mountedViewWorldYaw - mountedHorseYawUnwrapped));
      }
   }

   public static boolean isControlledHorse(Horse horse, LivingEntity rider) {
      if (rider instanceof LocalPlayer player && isControlledHorse(horse, player)) {
         return true;
      }

      return false;
   }

   public static void clear() {
      controlledHorseUuid = null;
      steeringYaw = 0.0F / 0.0F;
      signedSpeed = 0.0;
      mountedViewWorldYaw = 0.0;
      mountedHorseYawUnwrapped = 0.0;
      lastRenderedHorseYaw = 0.0F / 0.0F;
      mountedViewInitialized = false;
      mountedViewLimitSide = 0;
   }

   private static boolean isControlledHorse(Horse horse, LocalPlayer player) {
      return horse != null && player != null && SpinClientData.isSpinUser() && horse.getControllingPassenger() == player;
   }

   public static void finishMountedViewTurn(Horse horse, LocalPlayer player, float yawBeforeTurn) {
      if (horse != null && player != null && isControlledHorse(horse, player)) {
         ensureMountedView(horse.getYRot(), player.getYRot());
         float mouseYawDelta = Mth.wrapDegrees(player.getYRot() - yawBeforeTurn);
         mountedViewWorldYaw += (double)mouseYawDelta;
         updateLimitSideAndClamp();
         if (mountedViewLimitSide != 0) {
            applyMountedView(player);
         }
      }
   }

   public static void updateRiderViewFrame(Horse horse, LocalPlayer player, float partialTick) {
      if (horse != null && player != null && isControlledHorse(horse, player)) {
         float renderedHorseYaw = Mth.rotLerp(Mth.clamp(partialTick, 0.0F, 1.0F), horse.yBodyRotO, horse.yBodyRot);
         ensureMountedView(renderedHorseYaw, player.getYRot());
         advanceRenderedHorseYaw(renderedHorseYaw);
         if (mountedViewLimitSide == 0) {
            mountedViewWorldYaw = unwrapNear(mountedViewWorldYaw, player.getYRot());
            updateLimitSideAndClamp();
         } else {
            mountedViewWorldYaw = mountedHorseYawUnwrapped + (double)((float)mountedViewLimitSide * 179.0F);
         }

         if (mountedViewLimitSide != 0) {
            applyMountedView(player);
         }
      }
   }

   private static void initializeMountedView(float horseYaw, float viewYaw) {
      mountedHorseYawUnwrapped = (double)horseYaw;
      float relative = SpinMountedRiderPoseMath.clampRelativeViewYaw(Mth.wrapDegrees(viewYaw - horseYaw));
      mountedViewWorldYaw = mountedHorseYawUnwrapped + (double)relative;
      lastRenderedHorseYaw = horseYaw;
      mountedViewLimitSide = 0;
      mountedViewInitialized = true;
   }

   private static void ensureMountedView(float horseYaw, float fallbackViewYaw) {
      if (!mountedViewInitialized || !Float.isFinite(lastRenderedHorseYaw)) {
         initializeMountedView(horseYaw, fallbackViewYaw);
      }
   }

   private static void advanceRenderedHorseYaw(float renderedHorseYaw) {
      if (!Float.isFinite(lastRenderedHorseYaw)) {
         lastRenderedHorseYaw = renderedHorseYaw;
         mountedHorseYawUnwrapped = (double)renderedHorseYaw;
      } else {
         float horseDelta = Mth.wrapDegrees(renderedHorseYaw - lastRenderedHorseYaw);
         mountedHorseYawUnwrapped += (double)horseDelta;
         lastRenderedHorseYaw = renderedHorseYaw;
      }
   }

   private static void updateLimitSideAndClamp() {
      double limit = 179.0;
      double relative = mountedViewWorldYaw - mountedHorseYawUnwrapped;
      if (relative > limit) {
         mountedViewLimitSide = 1;
         mountedViewWorldYaw = mountedHorseYawUnwrapped + limit;
      } else if (relative < -limit) {
         mountedViewLimitSide = -1;
         mountedViewWorldYaw = mountedHorseYawUnwrapped - limit;
      } else {
         mountedViewLimitSide = 0;
      }
   }

   private static double unwrapNear(double reference, float wrappedYaw) {
      return reference + (double)Mth.wrapDegrees((float)((double)wrappedYaw - reference));
   }

   private static void applyMountedView(LocalPlayer player) {
      float current = player.getYRot();
      float target = current + Mth.wrapDegrees((float)(mountedViewWorldYaw - (double)current));
      float correction = target - current;
      if (!(Math.abs(correction) < 1.0E-5F)) {
         player.setYRot(target);
         player.setYHeadRot(target);
         player.yRotO += correction;
         player.yHeadRotO += correction;
      }
   }

   private static void lockBody(Horse horse, LocalPlayer player, float yaw) {
      horse.setYRot(yaw);
      horse.setYHeadRot(yaw);
      horse.setYBodyRot(yaw);
      player.yBodyRotO = horse.yRotO;
      player.yBodyRot = horse.getYRot();
   }
}
