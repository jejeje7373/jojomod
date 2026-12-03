package com.jojo.mod.client.camera;

import com.jojo.mod.client.effect.VampireLaserClientEffects;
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

public final class VampireLaserHeadAnchor {
   private static final double MODEL_HEIGHT_PIXELS = 24.0;
   private static final double EYE_X_PIXELS = 1.7;
   private static final double EYE_Y_PIXELS = -4.05;
   private static final double EYE_Z_PIXELS = -4.15;
   private static final Map<UUID, VampireLaserHeadAnchor.HeadAnchor> HEADS = new HashMap<>();

   private VampireLaserHeadAnchor() {
   }

   public static void updateFromHeadModel(PlayerModel<AbstractClientPlayer> model, Player player, float partialTick) {
      if (model != null && player != null) {
         if (!VampireLaserClientEffects.isActiveFor(player) && !VampireWeakUltimateClientEffects.isActiveForCaster(player)) {
            HEADS.remove(player.getUUID());
         } else {
            ModelPart head = model.head;
            if (head == null) {
               HEADS.remove(player.getUUID());
            } else {
               Vec3 feet = new Vec3(
                  Mth.lerp((double)partialTick, player.xOld, player.getX()),
                  Mth.lerp((double)partialTick, player.yOld, player.getY()),
                  Mth.lerp((double)partialTick, player.zOld, player.getZ())
               );
               float bodyYaw = Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot);
               VampireLaserHeadAnchor.ModelBasis basis = modelBasis(bodyYaw);
               Vec3 pivot = modelPointToWorld(feet, basis, (double)head.x, (double)head.y - 24.0, (double)head.z);
               Vec3 leftEye = transformedPoint(pivot, basis, head, 1.7, -4.05, -4.15);
               Vec3 rightEye = transformedPoint(pivot, basis, head, -1.7, -4.05, -4.15);
               Vec3 forward = transformedDirection(basis, head, 0.0, 0.0, -1.0);
               Vec3 right = transformedDirection(basis, head, -1.0, 0.0, 0.0);
               Vec3 up = transformedDirection(basis, head, 0.0, -1.0, 0.0);
               if (isFinite(leftEye) && isFinite(rightEye) && isFinite(forward) && !(forward.lengthSqr() < 1.0E-6)) {
                  HEADS.put(
                     player.getUUID(),
                     new VampireLaserHeadAnchor.HeadAnchor(leftEye, rightEye, forward.normalize(), right.normalize(), up.normalize(), player.level().getGameTime())
                  );
                  pruneStale(player.level().getGameTime());
               } else {
                  HEADS.remove(player.getUUID());
               }
            }
         }
      }
   }

   public static VampireLaserHeadAnchor.HeadAnchor getFresh(Player player) {
      if (player == null) {
         return null;
      } else {
         VampireLaserHeadAnchor.HeadAnchor anchor = HEADS.get(player.getUUID());
         if (anchor == null) {
            return null;
         } else if (player.level().getGameTime() - anchor.gameTime > 2L) {
            HEADS.remove(player.getUUID());
            return null;
         } else {
            return anchor;
         }
      }
   }

   public static void clear() {
      HEADS.clear();
   }

   private static Vec3 transformedPoint(Vec3 pivot, VampireLaserHeadAnchor.ModelBasis basis, ModelPart head, double x, double y, double z) {
      Vec3 rotated = rotateModelVector(x, y, z, head.xRot, head.yRot, head.zRot);
      return modelPointToWorld(pivot, basis, rotated.x, rotated.y, rotated.z);
   }

   private static Vec3 transformedDirection(VampireLaserHeadAnchor.ModelBasis basis, ModelPart head, double x, double y, double z) {
      Vec3 rotated = rotateModelVector(x, y, z, head.xRot, head.yRot, head.zRot);
      return modelDirectionToWorld(basis, rotated.x, rotated.y, rotated.z);
   }

   private static VampireLaserHeadAnchor.ModelBasis modelBasis(float yawDegrees) {
      float yaw = yawDegrees * 0.017453292F;
      Vec3 modelX = new Vec3((double)Mth.cos(yaw), 0.0, (double)Mth.sin(yaw));
      Vec3 worldUp = new Vec3(0.0, 1.0, 0.0);
      Vec3 modelBack = new Vec3((double)(-Mth.sin(yaw)), 0.0, (double)Mth.cos(yaw));
      return new VampireLaserHeadAnchor.ModelBasis(modelX, worldUp, modelBack);
   }

   private static Vec3 modelPointToWorld(Vec3 origin, VampireLaserHeadAnchor.ModelBasis basis, double modelX, double modelY, double modelZ) {
      return origin.add(modelDirectionToWorld(basis, modelX, modelY, modelZ).scale(0.0625));
   }

   private static Vec3 modelDirectionToWorld(VampireLaserHeadAnchor.ModelBasis basis, double modelX, double modelY, double modelZ) {
      return basis.modelX.scale(modelX).add(basis.worldUp.scale(-modelY)).add(basis.modelBack.scale(-modelZ));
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
      return new Vec3(x2 * cz - y1 * sz, x2 * sz + y1 * cz, z2);
   }

   private static void pruneStale(long gameTime) {
      Iterator<Entry<UUID, VampireLaserHeadAnchor.HeadAnchor>> iterator = HEADS.entrySet().iterator();

      while (iterator.hasNext()) {
         if (gameTime - iterator.next().getValue().gameTime > 20L) {
            iterator.remove();
         }
      }
   }

   private static boolean isFinite(Vec3 value) {
      return value != null && Double.isFinite(value.x) && Double.isFinite(value.y) && Double.isFinite(value.z);
   }

   public static record HeadAnchor(Vec3 leftEye, Vec3 rightEye, Vec3 forward, Vec3 right, Vec3 up, long gameTime) {
      public Vec3 center() {
         return this.leftEye.add(this.rightEye).scale(0.5);
      }
   }

   private static record ModelBasis(Vec3 modelX, Vec3 worldUp, Vec3 modelBack) {
   }
}
