package com.jojo.mod.client.camera;

import com.jojo.mod.client.effect.VampireBloodsuckingClientEffects;
import com.jojo.mod.client.effect.VampireFreezerHandClientEffects;
import com.jojo.mod.client.effect.VampireFreezerPoseLockClientEffects;
import com.jojo.mod.client.effect.VampireWeakUltimateClientEffects;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public final class VampireFreezerHandAnchor {
   private static final double MODEL_HEIGHT_PIXELS = 24.0;
   private static final float VANILLA_RIGHT_ARM_X_PIXELS = -5.0F;
   private static final float VANILLA_RIGHT_ARM_Y_PIXELS = 2.0F;
   private static final float VANILLA_RIGHT_ARM_Z_PIXELS = 0.0F;
   private static final double RIGHT_HAND_GRIP_LOCAL_X_PIXELS = 0.0;
   private static final double RIGHT_HAND_GRIP_LOCAL_Y_PIXELS = 10.75;
   private static final double RIGHT_HAND_GRIP_LOCAL_Z_PIXELS = -0.35;
   private static final double BODY_SURFACE_LOCAL_X_PIXELS = 0.0;
   private static final double BODY_SURFACE_LOCAL_Y_PIXELS = 6.0;
   private static final double BODY_SURFACE_LOCAL_Z_PIXELS = -2.05;
   private static final Map<UUID, VampireFreezerHandAnchor.Anchor> RIGHT_HANDS = new HashMap<>();
   private static final Map<UUID, VampireFreezerHandAnchor.BodyAnchor> BODIES = new HashMap<>();
   private static final float[][] RIGHT_ARM_ROTATION_KEYS = new float[][]{
      {0.0F, -30.488F, -75.4535F, -58.6895F},
      {0.3333F, -48.31F, -63.29F, -47.62F},
      {0.625F, -121.6825F, 24.6046F, -25.8907F},
      {0.875F, -84.6909F, 57.7342F, 1.9141F},
      {2.0F, -84.6909F, 57.7342F, 1.9141F}
   };
   private static final float[][] RIGHT_ARM_POSITION_KEYS = new float[][]{
      {0.0F, 0.0F, 0.0F, -3.0F}, {0.3333F, 0.0F, 0.0F, -3.43F}, {0.875F, -3.0F, 0.0F, -5.0F}, {2.0F, -3.0F, 0.0F, -5.0F}
   };

   private VampireFreezerHandAnchor() {
   }

   public static void updateFromRightArmModel(PlayerModel<AbstractClientPlayer> model, Player player, float partialTick) {
      if (model != null && player != null) {
         boolean freezerActive = VampireFreezerHandClientEffects.isActiveFor(player);
         boolean bloodsuckingActive = VampireBloodsuckingClientEffects.isActiveForCaster(player);
         boolean weakUltimateActive = VampireWeakUltimateClientEffects.isActiveForCaster(player);
         if (!freezerActive && !bloodsuckingActive && !weakUltimateActive) {
            RIGHT_HANDS.remove(player.getUUID());
            BODIES.remove(player.getUUID());
         } else {
            ModelPart rightArm = model.rightArm;
            if (rightArm == null) {
               RIGHT_HANDS.remove(player.getUUID());
               BODIES.remove(player.getUUID());
            } else {
               float renderPartialTick = Mth.clamp(partialTick, 0.0F, 1.0F);
               Vec3 feet = new Vec3(
                  Mth.lerp((double)renderPartialTick, player.xo, player.getX()),
                  Mth.lerp((double)renderPartialTick, player.yo, player.getY()),
                  Mth.lerp((double)renderPartialTick, player.zo, player.getZ())
               );
               float yawDeg = VampireFreezerPoseLockClientEffects.getRenderYaw(player, player.yBodyRot);
               VampireFreezerHandAnchor.ModelBasis basis = modelBasis(yawDeg);
               if (!bloodsuckingActive && !weakUltimateActive) {
                  BODIES.remove(player.getUUID());
               } else {
                  updateBodyFromModel(model, player, feet, basis);
               }

               Vec3 pivot = modelPointToWorld(feet, basis, (double)rightArm.x, (double)rightArm.y - 24.0, (double)rightArm.z);
               Vec3 grip = transformedPoint(pivot, basis, rightArm, 0.0, 10.75, -0.35);
               Vec3 forward = transformedDirection(basis, rightArm, 0.0, 0.0, -1.0);
               Vec3 right = transformedDirection(basis, rightArm, -1.0, 0.0, 0.0);
               Vec3 up = transformedDirection(basis, rightArm, 0.0, -1.0, 0.0);
               if (isFinite(grip)
                  && isFinite(forward)
                  && isFinite(right)
                  && isFinite(up)
                  && !(forward.lengthSqr() < 1.0E-6)
                  && !(right.lengthSqr() < 1.0E-6)
                  && !(up.lengthSqr() < 1.0E-6)) {
                  VampireFreezerHandAnchor.HandTransform transform = orthonormalizedTransform(grip, forward, right, up);
                  VampireFreezerHandAnchor.Anchor previous = RIGHT_HANDS.get(player.getUUID());
                  float follow = Mth.clamp(1.0F, 0.0F, 1.0F);
                  if (follow < 0.9999F
                     && previous != null
                     && player.level().getGameTime() - previous.gameTime <= 2L
                     && previous.transform.position.distanceToSqr(grip) < 16.0) {
                     transform = orthonormalizedTransform(
                        previous.transform.position.lerp(grip, (double)follow),
                        previous.transform.forward.lerp(transform.forward, (double)follow),
                        previous.transform.right.lerp(transform.right, (double)follow),
                        previous.transform.up.lerp(transform.up, (double)follow)
                     );
                  }

                  RIGHT_HANDS.put(player.getUUID(), new VampireFreezerHandAnchor.Anchor(transform, player.level().getGameTime()));
                  pruneStale(player.level().getGameTime());
               } else {
                  RIGHT_HANDS.remove(player.getUUID());
               }
            }
         }
      }
   }

   private static void updateBodyFromModel(PlayerModel<AbstractClientPlayer> model, Player player, Vec3 feet, VampireFreezerHandAnchor.ModelBasis basis) {
      ModelPart body = model.body;
      if (body == null) {
         BODIES.remove(player.getUUID());
      } else {
         Vec3 pivot = modelPointToWorld(feet, basis, (double)body.x, (double)body.y - 24.0, (double)body.z);
         Vec3 surfaceCenter = transformedPoint(pivot, basis, body, 0.0, 6.0, -2.05);
         Vec3 forward = transformedDirection(basis, body, 0.0, 0.0, -1.0);
         Vec3 right = transformedDirection(basis, body, -1.0, 0.0, 0.0);
         Vec3 up = transformedDirection(basis, body, 0.0, -1.0, 0.0);
         if (isFinite(surfaceCenter)
            && isFinite(forward)
            && isFinite(right)
            && isFinite(up)
            && !(forward.lengthSqr() < 1.0E-6)
            && !(right.lengthSqr() < 1.0E-6)
            && !(up.lengthSqr() < 1.0E-6)) {
            VampireFreezerHandAnchor.HandTransform normalized = orthonormalizedTransform(surfaceCenter, forward, right, up);
            VampireFreezerHandAnchor.BodyTransform transform = new VampireFreezerHandAnchor.BodyTransform(
               normalized.position, normalized.forward, normalized.right, normalized.up
            );
            BODIES.put(player.getUUID(), new VampireFreezerHandAnchor.BodyAnchor(transform, player.level().getGameTime()));
         } else {
            BODIES.remove(player.getUUID());
         }
      }
   }

   public static Vec3 getFreshRightHandGrip(Player player) {
      VampireFreezerHandAnchor.HandTransform transform = getFreshRightHandTransform(player);
      return transform == null ? null : transform.position;
   }

   public static VampireFreezerHandAnchor.HandTransform getFreshRightHandTransform(Player player) {
      if (player == null) {
         return null;
      } else {
         VampireFreezerHandAnchor.Anchor anchor = RIGHT_HANDS.get(player.getUUID());
         if (anchor == null) {
            return null;
         } else if (player.level().getGameTime() - anchor.gameTime > 2L
            && !VampireBloodsuckingClientEffects.isActiveForCaster(player)
            && !VampireWeakUltimateClientEffects.isActiveForCaster(player)) {
            RIGHT_HANDS.remove(player.getUUID());
            return null;
         } else {
            return anchor.transform;
         }
      }
   }

   public static VampireFreezerHandAnchor.BodyTransform getFreshBodyTransform(Player player) {
      if (player == null) {
         return null;
      } else {
         VampireFreezerHandAnchor.BodyAnchor anchor = BODIES.get(player.getUUID());
         if (anchor == null) {
            return null;
         } else if (player.level().getGameTime() - anchor.gameTime > 2L
            && !VampireBloodsuckingClientEffects.isActiveForCaster(player)
            && !VampireWeakUltimateClientEffects.isActiveForCaster(player)) {
            BODIES.remove(player.getUUID());
            return null;
         } else {
            return anchor.transform;
         }
      }
   }

   public static Vec3 computeExpectedRightHandGrip(Vec3 feet, float yawDeg, float animationSeconds) {
      float time = Mth.clamp(animationSeconds, 0.0F, 2.0F);
      float pivotOffsetX = interpolateVec3(time, RIGHT_ARM_POSITION_KEYS, 0);
      float pivotOffsetY = interpolateVec3(time, RIGHT_ARM_POSITION_KEYS, 1);
      float pivotOffsetZ = interpolateVec3(time, RIGHT_ARM_POSITION_KEYS, 2);
      float rotXDeg = interpolateVec3(time, RIGHT_ARM_ROTATION_KEYS, 0);
      float rotYDeg = interpolateVec3(time, RIGHT_ARM_ROTATION_KEYS, 1);
      float rotZDeg = interpolateVec3(time, RIGHT_ARM_ROTATION_KEYS, 2);
      return computePointFromRightArmModelPart(
         feet,
         yawDeg,
         -5.0F + pivotOffsetX,
         2.0F + pivotOffsetY,
         0.0F + pivotOffsetZ,
         rotXDeg * 0.017453292F,
         rotYDeg * 0.017453292F,
         rotZDeg * 0.017453292F,
         0.0,
         10.75,
         -0.35
      );
   }

   public static void clear() {
      RIGHT_HANDS.clear();
      BODIES.clear();
   }

   public static void clear(Player player) {
      if (player != null) {
         RIGHT_HANDS.remove(player.getUUID());
         BODIES.remove(player.getUUID());
      }
   }

   private static void pruneStale(long gameTime) {
      Iterator<Entry<UUID, VampireFreezerHandAnchor.Anchor>> iterator = RIGHT_HANDS.entrySet().iterator();

      while (iterator.hasNext()) {
         Entry<UUID, VampireFreezerHandAnchor.Anchor> entry = iterator.next();
         if (gameTime - entry.getValue().gameTime > 400L) {
            iterator.remove();
         }
      }

      Iterator<Entry<UUID, VampireFreezerHandAnchor.BodyAnchor>> bodyIterator = BODIES.entrySet().iterator();

      while (bodyIterator.hasNext()) {
         Entry<UUID, VampireFreezerHandAnchor.BodyAnchor> entry = bodyIterator.next();
         if (gameTime - entry.getValue().gameTime > 400L) {
            bodyIterator.remove();
         }
      }
   }

   private static Vec3 transformedPoint(Vec3 pivot, VampireFreezerHandAnchor.ModelBasis basis, ModelPart arm, double x, double y, double z) {
      Vec3 rotated = rotateModelVector(x, y, z, arm.xRot, arm.yRot, arm.zRot);
      return modelPointToWorld(pivot, basis, rotated.x, rotated.y, rotated.z);
   }

   private static Vec3 transformedDirection(VampireFreezerHandAnchor.ModelBasis basis, ModelPart arm, double x, double y, double z) {
      Vec3 rotated = rotateModelVector(x, y, z, arm.xRot, arm.yRot, arm.zRot);
      return modelDirectionToWorld(basis, rotated.x, rotated.y, rotated.z);
   }

   private static VampireFreezerHandAnchor.ModelBasis modelBasis(float yawDegrees) {
      float yaw = yawDegrees * 0.017453292F;
      Vec3 modelX = new Vec3((double)Mth.cos(yaw), 0.0, (double)Mth.sin(yaw));
      Vec3 worldUp = new Vec3(0.0, 1.0, 0.0);
      Vec3 modelBack = new Vec3((double)(-Mth.sin(yaw)), 0.0, (double)Mth.cos(yaw));
      return new VampireFreezerHandAnchor.ModelBasis(modelX, worldUp, modelBack);
   }

   private static Vec3 modelPointToWorld(Vec3 origin, VampireFreezerHandAnchor.ModelBasis basis, double modelX, double modelY, double modelZ) {
      return origin.add(modelDirectionToWorld(basis, modelX, modelY, modelZ).scale(0.0625));
   }

   private static Vec3 modelDirectionToWorld(VampireFreezerHandAnchor.ModelBasis basis, double modelX, double modelY, double modelZ) {
      return basis.modelX.scale(modelX).add(basis.worldUp.scale(-modelY)).add(basis.modelBack.scale(-modelZ));
   }

   private static VampireFreezerHandAnchor.HandTransform orthonormalizedTransform(Vec3 position, Vec3 forwardHint, Vec3 rightHint, Vec3 upHint) {
      Vec3 forward = safeNormalize(forwardHint, new Vec3(0.0, 0.0, 1.0));
      Vec3 rightProjected = rightHint.subtract(forward.scale(rightHint.dot(forward)));
      Vec3 right = safeNormalize(rightProjected, forward.cross(upHint));
      Vec3 up = safeNormalize(right.cross(forward), upHint);
      right = safeNormalize(forward.cross(up), right);
      return new VampireFreezerHandAnchor.HandTransform(position, forward, right, up);
   }

   private static Vec3 safeNormalize(Vec3 value, Vec3 fallback) {
      if (isFinite(value) && value.lengthSqr() > 1.0E-8) {
         return value.normalize();
      } else {
         return isFinite(fallback) && fallback.lengthSqr() > 1.0E-8 ? fallback.normalize() : new Vec3(0.0, 1.0, 0.0);
      }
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
               float p = (time - t0) / Math.max(1.0E-4F, t1 - t0);
               return Mth.lerp(smoothStep(Mth.clamp(p, 0.0F, 1.0F)), keys[i - 1][component + 1], keys[i][component + 1]);
            }
         }

         return keys[keys.length - 1][component + 1];
      }
   }

   private static float smoothStep(float value) {
      float t = Mth.clamp(value, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }

   private static boolean isFinite(Vec3 value) {
      return value != null && Double.isFinite(value.x) && Double.isFinite(value.y) && Double.isFinite(value.z);
   }

   private static record Anchor(VampireFreezerHandAnchor.HandTransform transform, long gameTime) {
   }

   private static record BodyAnchor(VampireFreezerHandAnchor.BodyTransform transform, long gameTime) {
   }

   public static record BodyTransform(Vec3 surfaceCenter, Vec3 forward, Vec3 right, Vec3 up) {
      public Vec3 surfacePoint(double sideOffset, double upOffset, double forwardOffset) {
         return this.surfaceCenter
            .add(this.right.scale(sideOffset))
            .add(this.up.scale(upOffset))
            .add(this.forward.scale(forwardOffset));
      }
   }

   public static record HandTransform(Vec3 position, Vec3 forward, Vec3 right, Vec3 up) {
      public Vec3 targetForward() {
         return this.up;
      }

      public Vec3 targetUp() {
         return this.forward;
      }

      public Vec3 targetRight() {
         Vec3 value = this.targetUp().cross(this.targetForward());
         return value.lengthSqr() > 1.0E-8 ? value.normalize() : this.right;
      }
   }

   private static record ModelBasis(Vec3 modelX, Vec3 worldUp, Vec3 modelBack) {
   }
}
