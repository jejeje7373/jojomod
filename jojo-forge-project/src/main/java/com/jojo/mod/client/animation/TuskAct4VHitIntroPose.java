package com.jojo.mod.client.animation;

import com.jojo.mod.client.effect.TuskAct4VHitClientState;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

public final class TuskAct4VHitIntroPose {
   private static final float BODY_STANCE_YAW_OFFSET_DEGREES = 14.0F;
   private static final float DEG_TO_RAD = 0.017453292F;
   private static final float RAD_TO_DEG = 57.29578F;

   private TuskAct4VHitIntroPose() {
   }

   public static float resolveRenderedRootYaw(LivingEntity entity, float partialTick, float fallbackYaw) {
      TuskAct4VHitClientState.IntroOwnerPose pose = TuskAct4VHitClientState.getIntroOwnerPose(entity, partialTick);
      if (pose == null) {
         return fallbackYaw;
      } else {
         float fadeOut = resolvePoseWeight(pose.age());
         float targetBodyYaw = pose.aimYawDeg() + BODY_STANCE_YAW_OFFSET_DEGREES * fadeOut;
         float diff = Mth.wrapDegrees(targetBodyYaw - fallbackYaw);
         return fallbackYaw + diff * fadeOut;
      }
   }

   public static TuskAct4VHitIntroPose.Snapshot apply(LivingEntity entity, EntityModel<?> entityModel, float partialTick) {
      if (!(entityModel instanceof HumanoidModel<?> model)) {
         return TuskAct4VHitIntroPose.Snapshot.EMPTY;
      } else {
         TuskAct4VHitClientState.IntroOwnerPose pose = TuskAct4VHitClientState.getIntroOwnerPose(entity, partialTick);
         if (pose == null) {
            return TuskAct4VHitIntroPose.Snapshot.EMPTY;
         } else {
            float weight = resolvePoseWeight(pose.age());
            if (weight <= 0.001F) {
               return TuskAct4VHitIntroPose.Snapshot.EMPTY;
            } else {
               List<TuskAct4VHitIntroPose.PartSnapshot> parts = new ArrayList<>(8);
               capture(parts, model.head);
               capture(parts, model.hat);
               capture(parts, model.rightArm);
               capture(parts, model.leftArm);
               if (model instanceof PlayerModel<?> playerModel) {
                  capture(parts, playerModel.rightSleeve);
                  capture(parts, playerModel.leftSleeve);
               }

               float age = pose.age();
               float relYawRad = -BODY_STANCE_YAW_OFFSET_DEGREES * DEG_TO_RAD;
               float recoilPitchRad = computeShootRecoilPitchRad(age);
               float chargeTremorRad = age < (float)TuskAct4VHitClientState.INTRO_FIRE_TICK
                  ? Mth.sin(age * 1.45F) * 0.014F * smoothStep(age / 12.0F)
                  : 0.0F;
               float totalPitch = Mth.clamp(pose.aimPitchRad() + recoilPitchRad + chargeTremorRad, -1.25F, 1.05F);
               float cosPitch = Mth.cos(totalPitch);

               TuskAct4VHitIntroPose.Vec3 rightDir = new TuskAct4VHitIntroPose.Vec3(
                  -Mth.sin(relYawRad) * cosPitch,
                  Mth.sin(totalPitch),
                  -Mth.cos(relYawRad) * cosPitch
               ).normalize();

               float rightShoulderX = model.rightArm.x + 0.35F;
               float rightShoulderY = model.rightArm.y;
               float rightShoulderZ = model.rightArm.z - 0.55F;
               TuskAct4VHitIntroPose.Vec3 rightShoulder = new TuskAct4VHitIntroPose.Vec3(rightShoulderX, rightShoulderY, rightShoulderZ);
               TuskAct4VHitIntroPose.Vec3 supportPoint = rightShoulder.add(rightDir.scale(6.85F)).add(new TuskAct4VHitIntroPose.Vec3(0.55F, 0.85F, 0.25F));

               float leftShoulderX = model.leftArm.x - 0.65F;
               float leftShoulderY = model.leftArm.y + 0.20F;
               float leftShoulderZ = model.leftArm.z - 1.10F;
               TuskAct4VHitIntroPose.Vec3 leftShoulder = new TuskAct4VHitIntroPose.Vec3(leftShoulderX, leftShoulderY, leftShoulderZ);
               TuskAct4VHitIntroPose.Vec3 leftDir = supportPoint.subtract(leftShoulder).normalize();

               TuskAct4VHitIntroPose.EulerAngles rightAngles = solveArmRotation(rightDir, -0.18F);
               TuskAct4VHitIntroPose.EulerAngles leftAngles = solveArmRotation(leftDir, 0.42F);

               model.head.xRot = lerpAngleRadians(weight, model.head.xRot, Mth.clamp(pose.aimPitchRad() * 0.72F + recoilPitchRad * 0.15F, -0.75F, 0.75F));
               model.head.yRot = lerpAngleRadians(weight, model.head.yRot, relYawRad);
               model.head.zRot = lerpAngleRadians(weight, model.head.zRot, 0.0F);
               model.hat.xRot = model.head.xRot;
               model.hat.yRot = model.head.yRot;
               model.hat.zRot = model.head.zRot;

               model.rightArm.x = Mth.lerp(weight, model.rightArm.x, rightShoulderX);
               model.rightArm.y = Mth.lerp(weight, model.rightArm.y, rightShoulderY);
               model.rightArm.z = Mth.lerp(weight, model.rightArm.z, rightShoulderZ);
               model.rightArm.xRot = lerpAngleRadians(weight, model.rightArm.xRot, rightAngles.xRot);
               model.rightArm.yRot = lerpAngleRadians(weight, model.rightArm.yRot, rightAngles.yRot);
               model.rightArm.zRot = lerpAngleRadians(weight, model.rightArm.zRot, rightAngles.zRot);

               model.leftArm.x = Mth.lerp(weight, model.leftArm.x, leftShoulderX);
               model.leftArm.y = Mth.lerp(weight, model.leftArm.y, leftShoulderY);
               model.leftArm.z = Mth.lerp(weight, model.leftArm.z, leftShoulderZ);
               model.leftArm.xRot = lerpAngleRadians(weight, model.leftArm.xRot, leftAngles.xRot);
               model.leftArm.yRot = lerpAngleRadians(weight, model.leftArm.yRot, leftAngles.yRot);
               model.leftArm.zRot = lerpAngleRadians(weight, model.leftArm.zRot, leftAngles.zRot);

               if (model instanceof PlayerModel<?> playerModel) {
                  copy(model.rightArm, playerModel.rightSleeve);
                  copy(model.leftArm, playerModel.leftSleeve);
               }

               return new TuskAct4VHitIntroPose.Snapshot(parts);
            }
         }
      }
   }

   private static float resolvePoseWeight(float age) {
      if (age < (float)TuskAct4VHitClientState.EMERGENCE_START_TICK) {
         return 1.0F;
      } else if (age < (float)TuskAct4VHitClientState.BARRAGE_START_TICK) {
         float fadeStart = (float)TuskAct4VHitClientState.NANI_START_TICK;
         if (age < fadeStart) {
            return 1.0F;
         } else {
            return 1.0F - smoothStep((age - fadeStart) / Math.max(1.0F, (float)TuskAct4VHitClientState.BARRAGE_START_TICK - fadeStart));
         }
      } else {
         return 0.0F;
      }
   }

   private static float computeShootRecoilPitchRad(float age) {
      float fireTick = (float)TuskAct4VHitClientState.INTRO_FIRE_TICK;
      if (age < fireTick) {
         return 0.0F;
      } else {
         float elapsed = age - fireTick;
         if (elapsed < 2.2F) {
            return -0.44F * smoothStep(elapsed / 2.2F);
         } else if (elapsed < 12.0F) {
            return -0.44F * (1.0F - smoothStep((elapsed - 2.2F) / 9.8F));
         } else {
            return 0.0F;
         }
      }
   }

   private static TuskAct4VHitIntroPose.EulerAngles solveArmRotation(TuskAct4VHitIntroPose.Vec3 armDirection, float rollRadians) {
      TuskAct4VHitIntroPose.Vec3 yAxis = armDirection.normalize();
      TuskAct4VHitIntroPose.Vec3 reference = Math.abs(yAxis.y) < 0.92F
         ? new TuskAct4VHitIntroPose.Vec3(0.0F, 1.0F, 0.0F)
         : new TuskAct4VHitIntroPose.Vec3(0.0F, 0.0F, 1.0F);
      TuskAct4VHitIntroPose.Vec3 xAxis = yAxis.cross(reference).normalize();
      TuskAct4VHitIntroPose.Vec3 zAxis = xAxis.cross(yAxis).normalize();
      float cosRoll = Mth.cos(rollRadians);
      float sinRoll = Mth.sin(rollRadians);
      TuskAct4VHitIntroPose.Vec3 rolledX = xAxis.scale(cosRoll).add(zAxis.scale(sinRoll));
      TuskAct4VHitIntroPose.Vec3 rolledZ = zAxis.scale(cosRoll).subtract(xAxis.scale(sinRoll));
      float r00 = rolledX.x;
      float r10 = rolledX.y;
      float r20 = rolledX.z;
      float r11 = yAxis.y;
      float r12 = rolledZ.y;
      float r21 = yAxis.z;
      float r22 = rolledZ.z;
      float yRot = (float)Math.asin((double)Mth.clamp(-r20, -1.0F, 1.0F));
      float cosY = Mth.cos(yRot);
      float xRot;
      float zRot;
      if (Math.abs(cosY) > 1.0E-5F) {
         xRot = (float)Mth.atan2((double)r21, (double)r22);
         zRot = (float)Mth.atan2((double)r10, (double)r00);
      } else {
         xRot = (float)Mth.atan2((double)(-r12), (double)r11);
         zRot = 0.0F;
      }

      return new TuskAct4VHitIntroPose.EulerAngles(xRot, yRot, zRot);
   }

   private static float lerpAngleRadians(float amount, float from, float to) {
      float difference = Mth.wrapDegrees((to - from) * RAD_TO_DEG) * DEG_TO_RAD;
      return from + difference * amount;
   }

   private static float smoothStep(float value) {
      float t = Mth.clamp(value, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }

   private static void copy(ModelPart source, ModelPart target) {
      target.x = source.x;
      target.y = source.y;
      target.z = source.z;
      target.xRot = source.xRot;
      target.yRot = source.yRot;
      target.zRot = source.zRot;
   }

   private static void capture(List<TuskAct4VHitIntroPose.PartSnapshot> snapshots, ModelPart part) {
      snapshots.add(new TuskAct4VHitIntroPose.PartSnapshot(part));
   }

   private static record EulerAngles(float xRot, float yRot, float zRot) {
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
      private static final TuskAct4VHitIntroPose.Snapshot EMPTY = new TuskAct4VHitIntroPose.Snapshot(List.of());
      private final List<TuskAct4VHitIntroPose.PartSnapshot> parts;
      private boolean restored;

      private Snapshot(List<TuskAct4VHitIntroPose.PartSnapshot> parts) {
         this.parts = parts;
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

   private static final class Vec3 {
      private final float x;
      private final float y;
      private final float z;

      private Vec3(float x, float y, float z) {
         this.x = x;
         this.y = y;
         this.z = z;
      }

      private TuskAct4VHitIntroPose.Vec3 add(TuskAct4VHitIntroPose.Vec3 other) {
         return new TuskAct4VHitIntroPose.Vec3(this.x + other.x, this.y + other.y, this.z + other.z);
      }

      private TuskAct4VHitIntroPose.Vec3 subtract(TuskAct4VHitIntroPose.Vec3 other) {
         return new TuskAct4VHitIntroPose.Vec3(this.x - other.x, this.y - other.y, this.z - other.z);
      }

      private TuskAct4VHitIntroPose.Vec3 scale(float scale) {
         return new TuskAct4VHitIntroPose.Vec3(this.x * scale, this.y * scale, this.z * scale);
      }

      private float lengthSquared() {
         return this.x * this.x + this.y * this.y + this.z * this.z;
      }

      private TuskAct4VHitIntroPose.Vec3 normalize() {
         float length = Mth.sqrt(this.lengthSquared());
         return length < 1.0E-6F ? new TuskAct4VHitIntroPose.Vec3(0.0F, 0.0F, -1.0F) : this.scale(1.0F / length);
      }

      private TuskAct4VHitIntroPose.Vec3 cross(TuskAct4VHitIntroPose.Vec3 other) {
         return new TuskAct4VHitIntroPose.Vec3(this.y * other.z - this.z * other.y, this.z * other.x - this.x * other.z, this.x * other.y - this.y * other.x);
      }
   }
}
