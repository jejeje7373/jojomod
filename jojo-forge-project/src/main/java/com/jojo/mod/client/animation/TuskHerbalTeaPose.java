package com.jojo.mod.client.animation;

import com.jojo.mod.client.effect.TuskHerbalTeaClientState;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

public final class TuskHerbalTeaPose {
   private static final float RAISE_END_TICK = 6.0F;
   private static final float LOWER_START_TICK = 31.0F;
   private static final float ARM_LENGTH = 10.0F;
   private static final float DEG_TO_RAD = 0.017453292F;
   private static final float RAD_TO_DEG = 57.29578F;
   public static final float SHOULDER_GUIDE_OFFSET_X = -7.0F;
   public static final float SHOULDER_GUIDE_OFFSET_Y = -4.0F;
   public static final float SHOULDER_GUIDE_OFFSET_Z = 0.0F;
   public static final float HAND_INWARD_ROLL_DEGREES = 190.0F;
   private static final float MOUTH_LOCAL_X = -1.1F;
   private static final float MOUTH_LOCAL_Y = -2.15F;
   private static final float MOUTH_LOCAL_Z = -4.18F;
   private static final float SIP_VERTICAL_PIXELS = 0.055F;
   private static final float SIP_SIDE_PIXELS = 0.035F;
   private static final float ROLL_SHAKE_DEGREES = 1.25F;

   private TuskHerbalTeaPose() {
   }

   public static TuskHerbalTeaPose.Snapshot apply(LivingEntity entity, EntityModel<?> entityModel, float partialTick) {
      if (entityModel instanceof HumanoidModel<?> model && TuskHerbalTeaClientState.isActive(entity)) {
         float age = TuskHerbalTeaClientState.getAgeTicks(entity, partialTick);
         if (age < 0.0F) {
            return TuskHerbalTeaPose.Snapshot.EMPTY;
         }

         List<TuskHerbalTeaPose.PartSnapshot> parts = new ArrayList<>(4);
         capture(parts, model.rightArm);
         if (model instanceof PlayerModel<?> playerModel) {
            capture(parts, playerModel.rightSleeve);
         }

         float raise = smoothStep(Mth.clamp(age / 6.0F, 0.0F, 1.0F));
         float lower = smoothStep(Mth.clamp((age - 31.0F) / 6.0F, 0.0F, 1.0F));
         float weight = raise * (1.0F - lower);
         float holdWeight = smoothStep(Mth.clamp((age - 6.0F) / 3.0F, 0.0F, 1.0F)) * (1.0F - lower);
         float basePivotX = model.rightArm.x;
         float basePivotY = model.rightArm.y;
         float basePivotZ = model.rightArm.z;
         float baseXRot = model.rightArm.xRot;
         float baseYRot = model.rightArm.yRot;
         float baseZRot = model.rightArm.zRot;
         float sipSide = Mth.sin(age * 1.37F + 0.4F) * 0.035F * holdWeight;
         float sipVertical = Mth.sin(age * 1.78F) * 0.055F * holdWeight;
         TuskHerbalTeaPose.Vec3 mouthTarget = transformHeadLocalPoint(model.head, -1.1F + sipSide, -2.15F + sipVertical, -4.18F);
         TuskHerbalTeaPose.Vec3 shoulderGuide = new TuskHerbalTeaPose.Vec3(basePivotX + -7.0F, basePivotY + -4.0F, basePivotZ + 0.0F);
         TuskHerbalTeaPose.Vec3 mouthToGuide = shoulderGuide.subtract(mouthTarget);
         if (mouthToGuide.lengthSquared() < 1.0E-6F) {
            mouthToGuide = new TuskHerbalTeaPose.Vec3(-1.0F, 0.0F, 0.0F);
         }

         TuskHerbalTeaPose.Vec3 solvedShoulder = mouthTarget.add(mouthToGuide.normalize().scale(10.0F));
         TuskHerbalTeaPose.Vec3 armDirection = mouthTarget.subtract(solvedShoulder).normalize();
         float rollDegrees = 190.0F + Mth.sin(age * 2.45F + 0.75F) * 1.25F * holdWeight;
         TuskHerbalTeaPose.EulerAngles solvedRotation = solveArmRotation(armDirection, rollDegrees * 0.017453292F);
         model.rightArm.x = Mth.lerp(weight, basePivotX, solvedShoulder.x);
         model.rightArm.y = Mth.lerp(weight, basePivotY, solvedShoulder.y);
         model.rightArm.z = Mth.lerp(weight, basePivotZ, solvedShoulder.z);
         model.rightArm.xRot = lerpAngleRadians(weight, baseXRot, solvedRotation.xRot);
         model.rightArm.yRot = lerpAngleRadians(weight, baseYRot, solvedRotation.yRot);
         model.rightArm.zRot = lerpAngleRadians(weight, baseZRot, solvedRotation.zRot);
         if (model instanceof PlayerModel<?> playerModel) {
            copy(model.rightArm, playerModel.rightSleeve);
         }

         return new TuskHerbalTeaPose.Snapshot(parts);
      }

      return TuskHerbalTeaPose.Snapshot.EMPTY;
   }

   private static TuskHerbalTeaPose.EulerAngles solveArmRotation(TuskHerbalTeaPose.Vec3 armDirection, float rollRadians) {
      TuskHerbalTeaPose.Vec3 yAxis = armDirection.normalize();
      TuskHerbalTeaPose.Vec3 reference = Math.abs(yAxis.z) < 0.92F
         ? new TuskHerbalTeaPose.Vec3(0.0F, 0.0F, 1.0F)
         : new TuskHerbalTeaPose.Vec3(1.0F, 0.0F, 0.0F);
      TuskHerbalTeaPose.Vec3 xAxis = yAxis.cross(reference).normalize();
      TuskHerbalTeaPose.Vec3 zAxis = xAxis.cross(yAxis).normalize();
      float cosRoll = Mth.cos(rollRadians);
      float sinRoll = Mth.sin(rollRadians);
      TuskHerbalTeaPose.Vec3 rolledX = xAxis.scale(cosRoll).add(zAxis.scale(sinRoll));
      TuskHerbalTeaPose.Vec3 rolledZ = zAxis.scale(cosRoll).subtract(xAxis.scale(sinRoll));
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

      return new TuskHerbalTeaPose.EulerAngles(xRot, yRot, zRot);
   }

   private static TuskHerbalTeaPose.Vec3 transformHeadLocalPoint(ModelPart head, float localX, float localY, float localZ) {
      float cosX = Mth.cos(head.xRot);
      float sinX = Mth.sin(head.xRot);
      float y1 = localY * cosX - localZ * sinX;
      float z1 = localY * sinX + localZ * cosX;
      float cosY = Mth.cos(head.yRot);
      float sinY = Mth.sin(head.yRot);
      float x2 = localX * cosY + z1 * sinY;
      float z2 = -localX * sinY + z1 * cosY;
      float cosZ = Mth.cos(head.zRot);
      float sinZ = Mth.sin(head.zRot);
      float x3 = x2 * cosZ - y1 * sinZ;
      float y3 = x2 * sinZ + y1 * cosZ;
      return new TuskHerbalTeaPose.Vec3(head.x + x3, head.y + y3, head.z + z2);
   }

   private static float lerpAngleRadians(float amount, float from, float to) {
      float difference = Mth.wrapDegrees((to - from) * 57.29578F) * 0.017453292F;
      return from + difference * amount;
   }

   private static float smoothStep(float value) {
      return value * value * (3.0F - 2.0F * value);
   }

   private static void copy(ModelPart source, ModelPart target) {
      target.x = source.x;
      target.y = source.y;
      target.z = source.z;
      target.xRot = source.xRot;
      target.yRot = source.yRot;
      target.zRot = source.zRot;
   }

   private static void capture(List<TuskHerbalTeaPose.PartSnapshot> snapshots, ModelPart part) {
      snapshots.add(new TuskHerbalTeaPose.PartSnapshot(part));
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
      private static final TuskHerbalTeaPose.Snapshot EMPTY = new TuskHerbalTeaPose.Snapshot(List.of());
      private final List<TuskHerbalTeaPose.PartSnapshot> parts;
      private boolean restored;

      private Snapshot(List<TuskHerbalTeaPose.PartSnapshot> parts) {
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

      private TuskHerbalTeaPose.Vec3 add(TuskHerbalTeaPose.Vec3 other) {
         return new TuskHerbalTeaPose.Vec3(this.x + other.x, this.y + other.y, this.z + other.z);
      }

      private TuskHerbalTeaPose.Vec3 subtract(TuskHerbalTeaPose.Vec3 other) {
         return new TuskHerbalTeaPose.Vec3(this.x - other.x, this.y - other.y, this.z - other.z);
      }

      private TuskHerbalTeaPose.Vec3 scale(float scale) {
         return new TuskHerbalTeaPose.Vec3(this.x * scale, this.y * scale, this.z * scale);
      }

      private float lengthSquared() {
         return this.x * this.x + this.y * this.y + this.z * this.z;
      }

      private TuskHerbalTeaPose.Vec3 normalize() {
         float length = Mth.sqrt(this.lengthSquared());
         return length < 1.0E-6F ? new TuskHerbalTeaPose.Vec3(0.0F, 1.0F, 0.0F) : this.scale(1.0F / length);
      }

      private TuskHerbalTeaPose.Vec3 cross(TuskHerbalTeaPose.Vec3 other) {
         return new TuskHerbalTeaPose.Vec3(this.y * other.z - this.z * other.y, this.z * other.x - this.x * other.z, this.x * other.y - this.y * other.x);
      }
   }
}
