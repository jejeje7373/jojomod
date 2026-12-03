package com.jojo.mod.client.camera;

import com.jojo.mod.client.sequence.StoneMaskUseSequence;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.UUID;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public final class StoneMaskHandMaskAnchor {
   private static final double MODEL_HEIGHT_PIXELS = 24.0;
   private static final double MODEL_HEIGHT_BLOCKS = 1.5;
   private static final float VANILLA_RIGHT_ARM_X_PIXELS = -5.0F;
   private static final float VANILLA_RIGHT_ARM_Y_PIXELS = 2.0F;
   private static final float VANILLA_RIGHT_ARM_Z_PIXELS = 0.0F;
   private static final double RIGHT_HAND_GRIP_LOCAL_X_PIXELS = 0.0;
   private static final double RIGHT_HAND_GRIP_LOCAL_Y_PIXELS = 10.5;
   private static final double RIGHT_HAND_GRIP_LOCAL_Z_PIXELS = 0.0;
   private static final double TRACKED_MASK_FOCUS_LOCAL_X_PIXELS = -1.0;
   private static final double TRACKED_MASK_FOCUS_LOCAL_Y_PIXELS = 10.0;
   private static final double TRACKED_MASK_FOCUS_LOCAL_Z_PIXELS = -2.0;
   private static Vec3 rightHandGrip = Vec3.ZERO;
   private static Vec3 trackedMaskFocus = Vec3.ZERO;
   private static UUID trackedPlayerId = null;
   private static long lastGameTime = -9223372036854775808L;
   private static boolean valid = false;
   private static final float[][] RIGHT_ARM_ROTATION_KEYS = new float[][]{
      {0.0F, -65.4116F, -18.8294F, -12.5472F},
      {0.2083F, -54.7264F, -32.3106F, -19.8679F},
      {0.5833F, -47.4225F, -46.2215F, -17.0289F},
      {0.75F, -54.7264F, -32.3106F, -19.8679F},
      {1.0F, -44.0581F, 58.3469F, 65.9458F},
      {2.2917F, -96.5581F, 58.3469F, 65.9458F},
      {2.5F, -112.6403F, -53.7848F, 16.8656F},
      {3.8333F, -50.9382F, -62.7745F, -35.5933F},
      {5.0F, -162.5F, 0.0F, 90.0F},
      {6.0F, -191.5753F, 4.7512F, 112.018F},
      {6.8333F, -192.2128F, 2.6851F, 102.2126F},
      {7.0F, -17.2128F, 2.6851F, 102.2126F}
   };
   private static final float[][] RIGHT_ARM_POSITION_KEYS = new float[][]{
      {0.0F, 2.0F, 1.5F, -4.0F},
      {0.2083F, 3.0F, 1.5F, -4.0F},
      {0.75F, 3.0F, 1.5F, -4.0F},
      {1.0F, -5.0F, 5.5F, -1.0F},
      {2.2917F, -2.0F, 11.5F, -1.0F},
      {2.5F, -4.41F, 6.23F, -3.2F},
      {3.8333F, -5.41F, 6.23F, -4.2F},
      {5.0F, 1.0F, 6.0F, -6.0F},
      {6.8333F, 1.0F, 6.0F, -6.0F},
      {7.0F, -5.0F, 6.0F, 2.0F}
   };

   private StoneMaskHandMaskAnchor() {
   }

   public static void updateFromRightArmModel(PlayerModel<AbstractClientPlayer> model, Player player) {
      if (model != null && player != null && StoneMaskUseSequence.isActiveFor(player)) {
         ModelPart rightArm = model.rightArm;
         if (rightArm == null) {
            clear();
         } else {
            Vec3 feet = StoneMaskUseSequence.getLockedFeetPosition();
            float yawDeg = StoneMaskUseSequence.getLockedYRot();
            Vec3 grip = computePointFromRightArmModelPart(
               feet,
               yawDeg,
               rightArm.x,
               rightArm.y,
               rightArm.z,
               rightArm.xRot,
               rightArm.yRot,
               rightArm.zRot,
               0.0,
               10.5,
               0.0
            );
            Vec3 maskFocus = computeTrackedMaskFocusFromLayerTransform(model, feet, yawDeg);
            if (isFinite(grip) && isFinite(maskFocus)) {
               rightHandGrip = grip;
               trackedMaskFocus = maskFocus;
               trackedPlayerId = player.getUUID();
               lastGameTime = player.level().getGameTime();
               valid = true;
            } else {
               clear();
            }
         }
      } else {
         clear();
      }
   }

   public static Vec3 getFreshRightHandGrip(Player player) {
      if (valid && player != null && trackedPlayerId != null) {
         if (!trackedPlayerId.equals(player.getUUID())) {
            return null;
         } else {
            return player.level().getGameTime() - lastGameTime > 2L ? null : rightHandGrip;
         }
      } else {
         return null;
      }
   }

   public static Vec3 getFreshTrackedMaskFocus(Player player) {
      if (valid && player != null && trackedPlayerId != null) {
         if (!trackedPlayerId.equals(player.getUUID())) {
            return null;
         } else {
            return player.level().getGameTime() - lastGameTime > 2L ? null : trackedMaskFocus;
         }
      } else {
         return null;
      }
   }

   public static Vec3 computeExpectedRightHandGrip(Vec3 feet, float lockedYawDeg, float animationSeconds) {
      return computeExpectedRightArmPoint(feet, lockedYawDeg, animationSeconds, 0.0, 10.5, 0.0);
   }

   public static Vec3 computeExpectedTrackedMaskFocus(Vec3 feet, float lockedYawDeg, float animationSeconds) {
      return computeExpectedRightArmPoint(feet, lockedYawDeg, animationSeconds, -1.0, 10.0, -2.0);
   }

   private static Vec3 computeExpectedRightArmPoint(Vec3 feet, float lockedYawDeg, float animationSeconds, double localX, double localY, double localZ) {
      float time = Mth.clamp(animationSeconds, 0.0F, 11.0F);
      float pivotOffsetX = interpolateVec3(time, RIGHT_ARM_POSITION_KEYS, 0);
      float pivotOffsetY = interpolateVec3(time, RIGHT_ARM_POSITION_KEYS, 1);
      float pivotOffsetZ = interpolateVec3(time, RIGHT_ARM_POSITION_KEYS, 2);
      float rotXDeg = interpolateVec3(time, RIGHT_ARM_ROTATION_KEYS, 0);
      float rotYDeg = interpolateVec3(time, RIGHT_ARM_ROTATION_KEYS, 1);
      float rotZDeg = interpolateVec3(time, RIGHT_ARM_ROTATION_KEYS, 2);
      return computePointFromRightArmModelPart(
         feet,
         lockedYawDeg,
         -5.0F + pivotOffsetX,
         2.0F + pivotOffsetY,
         0.0F + pivotOffsetZ,
         rotXDeg * 0.017453292F,
         rotYDeg * 0.017453292F,
         rotZDeg * 0.017453292F,
         localX,
         localY,
         localZ
      );
   }

   public static void clear() {
      rightHandGrip = Vec3.ZERO;
      trackedMaskFocus = Vec3.ZERO;
      trackedPlayerId = null;
      lastGameTime = -9223372036854775808L;
      valid = false;
   }

   private static Vec3 computeTrackedMaskFocusFromLayerTransform(PlayerModel<AbstractClientPlayer> model, Vec3 feet, float lockedYawDeg) {
      PoseStack poseStack = new PoseStack();
      model.translateToHand(HumanoidArm.RIGHT, poseStack);
      poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
      poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
      poseStack.translate(0.0625, 0.125, -0.625);
      Vector3f modelPosition = poseStack.last().pose().transformPosition(0.0F, 0.0F, 0.0F, new Vector3f());
      return modelBlocksToWorld(feet, lockedYawDeg, (double)modelPosition.x(), (double)modelPosition.y(), (double)modelPosition.z());
   }

   private static Vec3 computePointFromRightArmModelPart(
      Vec3 feet, float lockedYawDeg, float pivotX, float pivotY, float pivotZ, float xRot, float yRot, float zRot, double localX, double localY, double localZ
   ) {
      float yawRad = lockedYawDeg * 0.017453292F;
      Vec3 forward = new Vec3((double)(-Mth.sin(yawRad)), 0.0, (double)Mth.cos(yawRad)).normalize();
      Vec3 right = new Vec3((double)Mth.cos(yawRad), 0.0, (double)Mth.sin(yawRad)).normalize();
      Vec3 up = new Vec3(0.0, 1.0, 0.0);
      Vec3 pivotWorld = modelVectorToWorld(feet, right, up, forward, (double)pivotX, (double)pivotY - 24.0, (double)pivotZ);
      Vec3 localGrip = rotateModelVector(localX, localY, localZ, xRot, yRot, zRot);
      return modelVectorToWorld(pivotWorld, right, up, forward, localGrip.x, localGrip.y, localGrip.z);
   }

   private static Vec3 modelBlocksToWorld(Vec3 feet, float lockedYawDeg, double modelX, double modelY, double modelZ) {
      float yawRad = lockedYawDeg * 0.017453292F;
      Vec3 forward = new Vec3((double)(-Mth.sin(yawRad)), 0.0, (double)Mth.cos(yawRad)).normalize();
      Vec3 right = new Vec3((double)Mth.cos(yawRad), 0.0, (double)Mth.sin(yawRad)).normalize();
      return feet.add(right.scale(modelX)).add(0.0, 1.5 - modelY, 0.0).add(forward.scale(-modelZ));
   }

   private static Vec3 modelVectorToWorld(Vec3 origin, Vec3 right, Vec3 up, Vec3 forward, double modelX, double modelY, double modelZ) {
      return origin.add(right.scale(modelX / 16.0)).add(up.scale(-modelY / 16.0)).add(forward.scale(-modelZ / 16.0));
   }

   private static Vec3 rotateModelVector(double x, double y, double z, float xRot, float yRot, float zRot) {
      double cx = Math.cos((double)xRot);
      double sx = Math.sin((double)xRot);
      double cy = Math.cos((double)yRot);
      double sy = Math.sin((double)yRot);
      double cz = Math.cos((double)zRot);
      double sz = Math.sin((double)zRot);
      double y1 = y * cx - z * sx;
      double z1 = y * sx + z * cx;
      double x2 = x * cy + z1 * sy;
      double z2 = -x * sy + z1 * cy;
      double x3 = x2 * cz - y1 * sz;
      double y3 = x2 * sz + y1 * cz;
      return new Vec3(x3, y3, z2);
   }

   private static float interpolateVec3(float time, float[][] keys, int component) {
      if (keys.length == 0) {
         return 0.0F;
      } else if (time <= keys[0][0]) {
         return keys[0][component + 1];
      } else {
         for (int i = 1; i < keys.length; i++) {
            float t0 = keys[i - 1][0];
            float t1 = keys[i][0];
            if (time <= t1) {
               float p = (time - t0) / (t1 - t0);
               return Mth.lerp(Mth.clamp(p, 0.0F, 1.0F), keys[i - 1][component + 1], keys[i][component + 1]);
            }
         }

         return keys[keys.length - 1][component + 1];
      }
   }

   private static boolean isFinite(Vec3 value) {
      return value != null && Double.isFinite(value.x) && Double.isFinite(value.y) && Double.isFinite(value.z);
   }
}
