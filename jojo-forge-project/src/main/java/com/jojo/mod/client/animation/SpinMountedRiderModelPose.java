package com.jojo.mod.client.animation;

import com.jojo.mod.client.spin.SpinHorseClientController;
import com.jojo.mod.client.spin.SpinPlayerPresentationData;
import com.jojo.mod.spin.SpinMountedRiderPoseMath;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.HumanoidModel.ArmPose;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.player.Player;

public final class SpinMountedRiderModelPose {
   private static final float RIGHT_LEG_YAW = 0.38F;
   private static final float LEFT_LEG_YAW = -0.38F;
   private static final float RIGHT_LEG_ROLL = 0.3F;
   private static final float LEFT_LEG_ROLL = -0.3F;
   private static final float LEG_PITCH = 0.4107963F;
   private static final float RIGHT_LEG_X = -4.2F;
   private static final float LEFT_LEG_X = 4.2F;
   private static final float LEG_Y = 12.0F;
   private static final float LEG_Z = 0.0F;
   private static final float UPPER_BODY_DROP_PIXELS = 1.0F;
   private static final float BODY_TO_WAIST_PIXELS = 12.0F;
   private static final float ARM_LENGTH_PIXELS = 12.0F;
   private static final float RIGHT_SHOULDER_X = -5.0F;
   private static final float LEFT_SHOULDER_X = 5.0F;
   private static final float SHOULDER_Y = 2.0F;
   private static final float SHOULDER_Z = 0.0F;

   private SpinMountedRiderModelPose() {
   }

   public static SpinMountedRiderModelPose.Snapshot apply(LivingEntity entity, EntityModel<?> entityModel, float partialTick) {
      if (entity instanceof Player player
         && player.getVehicle() instanceof Horse horse
         && horse.getControllingPassenger() == player
         && entityModel instanceof HumanoidModel<?> model) {
         Minecraft var16 = Minecraft.getInstance();
         if (!SpinPlayerPresentationData.isSpinUser(player)) {
            return SpinMountedRiderModelPose.Snapshot.EMPTY;
         }

         boolean mountedThrow = ClientPlayerAnimationHandler.isAnimationActive(player, "spin_steel_ball_throw_right_mounted");
         List<SpinMountedRiderModelPose.PartSnapshot> parts = new ArrayList<>(12);
         capture(parts, model.head);
         capture(parts, model.hat);
         capture(parts, model.body);
         capture(parts, model.rightArm);
         capture(parts, model.leftArm);
         capture(parts, model.rightLeg);
         capture(parts, model.leftLeg);
         if (model instanceof PlayerModel<?> playerModel) {
            capture(parts, playerModel.jacket);
            capture(parts, playerModel.rightSleeve);
            capture(parts, playerModel.leftSleeve);
            capture(parts, playerModel.rightPants);
            capture(parts, playerModel.leftPants);
         }

         if (mountedThrow) {
            reattachMountedThrowJoints(model);
         }

         float relativeViewYaw;
         float viewPitch;
         label26: {
            float horseYaw = renderedHorseBodyYaw(horse, partialTick);
            if (player instanceof LocalPlayer localPlayer && player == var16.player) {
               relativeViewYaw = SpinHorseClientController.mountedRelativeViewYaw(horse, localPlayer);
               viewPitch = localPlayer.getXRot() * 0.017453292F;
               break label26;
            }

            float viewYaw = Mth.rotLerp(partialTick, player.yRotO, player.getYRot());
            relativeViewYaw = SpinMountedRiderPoseMath.relativeViewYaw(horseYaw, viewYaw);
            viewPitch = Mth.lerp(partialTick, player.xRotO, player.getXRot()) * 0.017453292F;
         }

         float torsoRelativeYaw = SpinMountedRiderPoseMath.clampTorsoRelativeYaw(relativeViewYaw);
         float torsoYaw = torsoRelativeYaw * 0.017453292F;
         float headYaw = relativeViewYaw * 0.017453292F;
         float lean = SpinMountedRiderPoseMath.bodyLeanRadiansFromRelativeYaw(torsoRelativeYaw);
         lowerUpperBody(model);
         applyUpperBodyPose(model, torsoYaw, headYaw, lean, viewPitch, mountedThrow);
         applyDefaultLeftArmGrip(player, horse, model, partialTick, relativeViewYaw);
         applyFixedSaddleLegs(model);
         syncPlayerOuterLayers(model);
         return new SpinMountedRiderModelPose.Snapshot(parts);
      }

      return SpinMountedRiderModelPose.Snapshot.EMPTY;
   }

   public static float resolveRenderedRootYaw(LivingEntity entity, float partialTick, float vanillaRootYaw) {
      if (entity instanceof Player player && player.getVehicle() instanceof Horse horse && horse.getControllingPassenger() == player) {
         return SpinPlayerPresentationData.isSpinUser(player) ? renderedHorseBodyYaw(horse, partialTick) : vanillaRootYaw;
      }

      return vanillaRootYaw;
   }

   private static float renderedHorseBodyYaw(Horse horse, float partialTick) {
      return Mth.rotLerp(Mth.clamp(partialTick, 0.0F, 1.0F), horse.yBodyRotO, horse.yBodyRot);
   }

   private static void reattachMountedThrowJoints(HumanoidModel<?> model) {
      float rightLocalX = model.rightArm.x - -5.0F;
      float rightLocalY = model.rightArm.y - 2.0F;
      float rightLocalZ = model.rightArm.z - 0.0F;
      float leftLocalX = model.leftArm.x - 5.0F;
      float leftLocalY = model.leftArm.y - 2.0F;
      float leftLocalZ = model.leftArm.z - 0.0F;
      float headLocalX = model.head.x;
      float headLocalY = model.head.y;
      float headLocalZ = model.head.z;
      model.rightArm.x = model.body.x + -5.0F + rightLocalX;
      model.rightArm.y = model.body.y + 2.0F + rightLocalY;
      model.rightArm.z = model.body.z + 0.0F + rightLocalZ;
      model.leftArm.x = model.body.x + 5.0F + leftLocalX;
      model.leftArm.y = model.body.y + 2.0F + leftLocalY;
      model.leftArm.z = model.body.z + 0.0F + leftLocalZ;
      model.head.x = model.body.x + headLocalX;
      model.head.y = model.body.y + headLocalY;
      model.head.z = model.body.z + headLocalZ;
      copyRotationAndPosition(model.head, model.hat);
   }

   private static void lowerUpperBody(HumanoidModel<?> model) {
      model.body.y++;
      model.head.y++;
      model.hat.y++;
      model.rightArm.y++;
      model.leftArm.y++;
   }

   private static void applyUpperBodyPose(HumanoidModel<?> model, float torsoYaw, float headYaw, float lean, float viewPitchRadians, boolean mountedThrow) {
      float waistX = model.body.x;
      float waistY = model.body.y + 12.0F;
      float waistZ = model.body.z;
      if (mountedThrow) {
         float finalBodyX = model.body.xRot + lean;
         float finalBodyY = model.body.yRot + torsoYaw;
         float finalBodyZ = model.body.zRot;
         rotatePivotAroundWaistFull(model.head, waistX, waistY, waistZ, finalBodyX, finalBodyY, finalBodyZ);
         rotatePivotAroundWaistFull(model.rightArm, waistX, waistY, waistZ, finalBodyX, finalBodyY, finalBodyZ);
         rotatePivotAroundWaistFull(model.leftArm, waistX, waistY, waistZ, finalBodyX, finalBodyY, finalBodyZ);
      } else {
         rotatePivotAroundWaist(model.head, waistX, waistY, waistZ, torsoYaw, lean);
         rotatePivotAroundWaist(model.rightArm, waistX, waistY, waistZ, torsoYaw, lean);
         rotatePivotAroundWaist(model.leftArm, waistX, waistY, waistZ, torsoYaw, lean);
      }

      rotateBodyAroundWaist(model.body, waistX, waistY, waistZ, torsoYaw, lean);
      inheritStableUpperBodyRotation(model.rightArm, torsoYaw, lean);
      inheritStableUpperBodyRotation(model.leftArm, torsoYaw, lean);
      model.head.xRot = viewPitchRadians;
      model.head.yRot = headYaw;
      model.head.zRot = 0.0F;
      copyRotationAndPosition(model.head, model.hat);
   }

   private static void rotateBodyAroundWaist(ModelPart body, float waistX, float waistY, float waistZ, float groupYaw, float groupPitch) {
      float finalXRot = body.xRot + groupPitch;
      float finalYRot = body.yRot + groupYaw;
      float finalZRot = body.zRot;
      float[] waistOffset = rotateModelVector(0.0F, 12.0F, 0.0F, finalXRot, finalYRot, finalZRot);
      body.x = waistX - waistOffset[0];
      body.y = waistY - waistOffset[1];
      body.z = waistZ - waistOffset[2];
      body.xRot = finalXRot;
      body.yRot = finalYRot;
      body.zRot = finalZRot;
   }

   private static void rotatePivotAroundWaist(ModelPart part, float waistX, float waistY, float waistZ, float yaw, float pitch) {
      float relativeX = part.x - waistX;
      float relativeY = part.y - waistY;
      float relativeZ = part.z - waistZ;
      float pitchCos = Mth.cos(pitch);
      float pitchSin = Mth.sin(pitch);
      float pitchedY = relativeY * pitchCos - relativeZ * pitchSin;
      float pitchedZ = relativeY * pitchSin + relativeZ * pitchCos;
      float yawCos = Mth.cos(yaw);
      float yawSin = Mth.sin(yaw);
      float rotatedX = relativeX * yawCos + pitchedZ * yawSin;
      float rotatedZ = -relativeX * yawSin + pitchedZ * yawCos;
      part.x = waistX + rotatedX;
      part.y = waistY + pitchedY;
      part.z = waistZ + rotatedZ;
   }

   private static void rotatePivotAroundWaistFull(ModelPart part, float waistX, float waistY, float waistZ, float xRot, float yRot, float zRot) {
      float[] rotated = rotateModelVector(part.x - waistX, part.y - waistY, part.z - waistZ, xRot, yRot, zRot);
      part.x = waistX + rotated[0];
      part.y = waistY + rotated[1];
      part.z = waistZ + rotated[2];
   }

   private static void inheritStableUpperBodyRotation(ModelPart part, float yaw, float pitch) {
      part.xRot += pitch;
      part.yRot += yaw;
   }

   private static void applyDefaultLeftArmGrip(Player player, Horse horse, HumanoidModel<?> model, float partialTick, float relativeViewYaw) {
      if (!TuskWormholeClientState.isAct3HandWormholeActive(player)) {
         boolean mountedThrow = ClientPlayerAnimationHandler.isAnimationActive(player, "spin_steel_ball_throw_right_mounted");
         if (SpinMountedRiderPoseMath.shouldUseLeftHandNeckGrip(relativeViewYaw)
            && (!ClientPlayerAnimationHandler.hasActiveAnimation(player) || mountedThrow)
            && !ClientPlayerAnimationHandler.hasActiveTuskArmAnimation(player)
            && !player.isUsingItem()
            && !(player.getAttackAnim(partialTick) > 0.001F)
            && model.leftArmPose == ArmPose.EMPTY) {
            ModelPart arm = model.leftArm;
            float[] target = exactHorseNeckGripTarget(arm, horse);
            float deltaX = target[0] - arm.x;
            float deltaY = target[1] - arm.y;
            float deltaZ = target[2] - arm.z;
            float distance = (float)Math.sqrt((double)(deltaX * deltaX + deltaY * deltaY + deltaZ * deltaZ));
            if (!(distance < 1.0E-4F)) {
               float reachError = distance - 12.0F;
               if (Math.abs(reachError) > 0.001F) {
                  float inverseDistance = 1.0F / distance;
                  arm.x += deltaX * inverseDistance * reachError;
                  arm.y += deltaY * inverseDistance * reachError;
                  arm.z += deltaZ * inverseDistance * reachError;
                  deltaX = target[0] - arm.x;
                  deltaY = target[1] - arm.y;
                  deltaZ = target[2] - arm.z;
                  distance = 12.0F;
               }

               float normalizedZ = Mth.clamp(deltaZ / distance, -1.0F, 1.0F);
               arm.xRot = (float)Math.asin((double)normalizedZ);
               arm.yRot = 0.0F;
               arm.zRot = (float)Math.atan2((double)(-deltaX), (double)deltaY);
            }
         }
      }
   }

   private static float[] exactHorseNeckGripTarget(ModelPart arm, Horse horse) {
      float widthPixels = horse.getBbWidth() * 16.0F;
      float heightAdjustment = Mth.clamp((horse.getBbHeight() - 1.6F) * 2.0F, -1.0F, 1.0F);
      float ax = 0.85F;
      float ay = 9.5F + heightAdjustment;
      float az = -(7.5F + widthPixels * 0.1F);
      float bx = 0.85F;
      float by = 17.0F + heightAdjustment;
      float bz = -(13.5F + widthPixels * 0.2F);
      float dx = bx - ax;
      float dy = by - ay;
      float dz = bz - az;
      float fx = ax - arm.x;
      float fy = ay - arm.y;
      float fz = az - arm.z;
      float qa = dx * dx + dy * dy + dz * dz;
      float qb = 2.0F * (fx * dx + fy * dy + fz * dz);
      float qc = fx * fx + fy * fy + fz * fz - 144.0F;
      float discriminant = qb * qb - 4.0F * qa * qc;
      if (qa > 1.0E-5F && discriminant >= 0.0F) {
         float squareRoot = (float)Math.sqrt((double)discriminant);
         float inverseDenominator = 0.5F / qa;
         float first = (-qb - squareRoot) * inverseDenominator;
         float second = (-qb + squareRoot) * inverseDenominator;
         boolean firstValid = first >= 0.0F && first <= 1.0F;
         boolean secondValid = second >= 0.0F && second <= 1.0F;
         float t;
         if (firstValid && secondValid) {
            t = Math.max(first, second);
         } else if (firstValid) {
            t = first;
         } else if (secondValid) {
            t = second;
         } else {
            t = closestPointParameter(arm.x, arm.y, arm.z, ax, ay, az, dx, dy, dz, qa);
         }

         return new float[]{ax + dx * t, ay + dy * t, az + dz * t};
      } else {
         float closest = closestPointParameter(arm.x, arm.y, arm.z, ax, ay, az, dx, dy, dz, qa);
         return new float[]{ax + dx * closest, ay + dy * closest, az + dz * closest};
      }
   }

   private static float closestPointParameter(float px, float py, float pz, float ax, float ay, float az, float dx, float dy, float dz, float lengthSquared) {
      if (lengthSquared < 1.0E-5F) {
         return 0.0F;
      } else {
         float projection = ((px - ax) * dx + (py - ay) * dy + (pz - az) * dz) / lengthSquared;
         return Mth.clamp(projection, 0.0F, 1.0F);
      }
   }

   private static float[] rotateModelVector(float x, float y, float z, float xRot, float yRot, float zRot) {
      float cosX = Mth.cos(xRot);
      float sinX = Mth.sin(xRot);
      float y1 = y * cosX - z * sinX;
      float z1 = y * sinX + z * cosX;
      float cosY = Mth.cos(yRot);
      float sinY = Mth.sin(yRot);
      float x2 = x * cosY + z1 * sinY;
      float z2 = -x * sinY + z1 * cosY;
      float cosZ = Mth.cos(zRot);
      float sinZ = Mth.sin(zRot);
      return new float[]{x2 * cosZ - y1 * sinZ, x2 * sinZ + y1 * cosZ, z2};
   }

   private static void applyFixedSaddleLegs(HumanoidModel<?> model) {
      model.rightLeg.x = -4.2F;
      model.rightLeg.y = 12.0F;
      model.rightLeg.z = 0.0F;
      model.leftLeg.x = 4.2F;
      model.leftLeg.y = 12.0F;
      model.leftLeg.z = 0.0F;
      model.rightLeg.xRot = 0.4107963F;
      model.rightLeg.yRot = 0.38F;
      model.rightLeg.zRot = 0.3F;
      model.leftLeg.xRot = 0.4107963F;
      model.leftLeg.yRot = -0.38F;
      model.leftLeg.zRot = -0.3F;
   }

   private static void syncPlayerOuterLayers(HumanoidModel<?> model) {
      if (model instanceof PlayerModel<?> playerModel) {
         copyRotationAndPosition(model.body, playerModel.jacket);
         copyRotationAndPosition(model.rightArm, playerModel.rightSleeve);
         copyRotationAndPosition(model.leftArm, playerModel.leftSleeve);
         copyRotationAndPosition(model.rightLeg, playerModel.rightPants);
         copyRotationAndPosition(model.leftLeg, playerModel.leftPants);
      }
   }

   private static void copyRotationAndPosition(ModelPart source, ModelPart target) {
      target.x = source.x;
      target.y = source.y;
      target.z = source.z;
      target.xRot = source.xRot;
      target.yRot = source.yRot;
      target.zRot = source.zRot;
   }

   private static void capture(List<SpinMountedRiderModelPose.PartSnapshot> parts, ModelPart part) {
      if (part != null) {
         parts.add(new SpinMountedRiderModelPose.PartSnapshot(part));
      }
   }

   private static final class PartSnapshot {
      private final ModelPart part;
      private final float x;
      private final float y;
      private final float z;
      private final float xRot;
      private final float yRot;
      private final float zRot;

      private PartSnapshot(ModelPart part) {
         this.part = part;
         this.x = part.x;
         this.y = part.y;
         this.z = part.z;
         this.xRot = part.xRot;
         this.yRot = part.yRot;
         this.zRot = part.zRot;
      }

      private void restore() {
         this.part.x = this.x;
         this.part.y = this.y;
         this.part.z = this.z;
         this.part.xRot = this.xRot;
         this.part.yRot = this.yRot;
         this.part.zRot = this.zRot;
      }
   }

   public static final class Snapshot {
      private static final SpinMountedRiderModelPose.Snapshot EMPTY = new SpinMountedRiderModelPose.Snapshot(List.of());
      private final List<SpinMountedRiderModelPose.PartSnapshot> parts;
      private boolean restored;

      private Snapshot(List<SpinMountedRiderModelPose.PartSnapshot> parts) {
         this.parts = parts;
      }

      public boolean isEmpty() {
         return this.parts.isEmpty();
      }

      public void restore() {
         if (!this.restored) {
            this.restored = true;

            for (int index = this.parts.size() - 1; index >= 0; index--) {
               this.parts.get(index).restore();
            }
         }
      }
   }
}
