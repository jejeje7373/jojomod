package com.jojo.mod.client.camera;

import com.jojo.mod.client.event.RoadRollerClientMovement;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class RoadRollerFaceAnchor {
   private static final double FACE_CENTER_X_PIXELS = 0.0;
   private static final double FACE_CENTER_Y_PIXELS = -4.0;
   private static final double FACE_CENTER_Z_PIXELS = -4.05;
   private static final Map<UUID, RoadRollerFaceAnchor.Anchor> ANCHORS = new HashMap<>();

   private RoadRollerFaceAnchor() {
   }

   public static void capture(
      LivingEntity entity, EntityModel<?> entityModel, PoseStack renderPose, float partialTick, Matrix4f entityRenderPose, Vec3 entityWorldPosition
   ) {
      if (!(entity instanceof AbstractClientPlayer player) || !(entityModel instanceof PlayerModel<?> playerModel) || renderPose == null) {
         return;
      }

      if (!RoadRollerClientMovement.isSequenceActiveFor(player)) {
         ANCHORS.remove(player.getUUID());
      } else {
         Vec3 playerPosition = entityWorldPosition == null ? player.getPosition(partialTick) : entityWorldPosition;
         RoadRollerFaceAnchor.RenderFrame renderFrame = RoadRollerFaceAnchor.RenderFrame.create(entityRenderPose, playerPosition);
         if (renderFrame != null && playerModel.head != null) {
            RoadRollerFaceAnchor.PartTransform head = capturePartTransform(renderPose, playerModel.head, renderFrame);
            Vec3 center = head.point(0.0, -4.0, -4.05);
            Vec3 forward = head.direction(0.0, 0.0, -1.0);
            Vec3 right = head.direction(-1.0, 0.0, 0.0);
            Vec3 up = head.direction(0.0, -1.0, 0.0);
            if (validPoint(center, playerPosition) && validDirection(forward) && validDirection(right) && validDirection(up)) {
               long gameTime = player.level().getGameTime();
               ANCHORS.put(
                  player.getUUID(),
                  new RoadRollerFaceAnchor.Anchor(center, center.subtract(playerPosition), forward.normalize(), right.normalize(), up.normalize(), gameTime)
               );
               pruneStale(gameTime);
            } else {
               ANCHORS.remove(player.getUUID());
            }
         } else {
            ANCHORS.remove(player.getUUID());
         }
      }
   }

   public static RoadRollerFaceAnchor.Anchor getFresh(Player player) {
      if (player == null) {
         return null;
      } else {
         RoadRollerFaceAnchor.Anchor anchor = ANCHORS.get(player.getUUID());
         if (anchor == null) {
            return null;
         } else if (player.level().getGameTime() - anchor.gameTime() > 2L) {
            ANCHORS.remove(player.getUUID());
            return null;
         } else {
            return anchor;
         }
      }
   }

   public static void clear() {
      ANCHORS.clear();
   }

   private static RoadRollerFaceAnchor.PartTransform capturePartTransform(PoseStack renderPose, ModelPart part, RoadRollerFaceAnchor.RenderFrame renderFrame) {
      renderPose.pushPose();

      RoadRollerFaceAnchor.PartTransform var3;
      try {
         part.translateAndRotate(renderPose);
         var3 = new RoadRollerFaceAnchor.PartTransform(new Matrix4f(renderPose.last().pose()), renderFrame);
      } finally {
         renderPose.popPose();
      }

      return var3;
   }

   private static boolean validPoint(Vec3 point, Vec3 playerPosition) {
      return point != null
         && Double.isFinite(point.x)
         && Double.isFinite(point.y)
         && Double.isFinite(point.z)
         && playerPosition != null
         && point.distanceToSqr(playerPosition) <= 16.0;
   }

   private static boolean validDirection(Vec3 direction) {
      return direction != null
         && Double.isFinite(direction.x)
         && Double.isFinite(direction.y)
         && Double.isFinite(direction.z)
         && direction.lengthSqr() > 1.0E-6;
   }

   private static boolean finite(Vector3f vector) {
      return vector != null && Float.isFinite(vector.x) && Float.isFinite(vector.y) && Float.isFinite(vector.z);
   }

   private static void pruneStale(long gameTime) {
      Iterator<Entry<UUID, RoadRollerFaceAnchor.Anchor>> iterator = ANCHORS.entrySet().iterator();

      while (iterator.hasNext()) {
         if (gameTime - iterator.next().getValue().gameTime() > 20L) {
            iterator.remove();
         }
      }
   }

   public static record Anchor(Vec3 center, Vec3 centerOffset, Vec3 forward, Vec3 right, Vec3 up, long gameTime) {
   }

   private static record PartTransform(Matrix4f pose, RoadRollerFaceAnchor.RenderFrame renderFrame) {
      private Vec3 point(double pixelX, double pixelY, double pixelZ) {
         Vector3f transformed = new Vector3f((float)(pixelX / 16.0), (float)(pixelY / 16.0), (float)(pixelZ / 16.0));
         this.pose.transformPosition(transformed);
         return this.renderFrame.toWorldPoint(new Vec3((double)transformed.x, (double)transformed.y, (double)transformed.z));
      }

      private Vec3 direction(double localX, double localY, double localZ) {
         Vector3f transformed = new Vector3f((float)localX, (float)localY, (float)localZ);
         this.pose.transformDirection(transformed);
         return this.renderFrame.toWorldDirection(new Vec3((double)transformed.x, (double)transformed.y, (double)transformed.z));
      }
   }

   private static record RenderFrame(Vector3f entityRenderOrigin, Matrix3f renderToWorldDirection, Vec3 entityWorldPosition) {
      private static RoadRollerFaceAnchor.RenderFrame create(Matrix4f entityRenderPose, Vec3 entityWorldPosition) {
         if (entityRenderPose != null && entityWorldPosition != null) {
            Vector3f renderOrigin = new Vector3f(0.0F, 0.0F, 0.0F);
            entityRenderPose.transformPosition(renderOrigin);
            Matrix3f inverseBase = new Matrix3f(entityRenderPose);
            float determinant = inverseBase.determinant();
            if (Float.isFinite(determinant) && !(Math.abs(determinant) <= 1.0E-8F)) {
               inverseBase.invert();
               return new RoadRollerFaceAnchor.RenderFrame(renderOrigin, inverseBase, entityWorldPosition);
            } else {
               return null;
            }
         } else {
            return null;
         }
      }

      private Vec3 toWorldPoint(Vec3 renderPoint) {
         if (renderPoint == null) {
            return Vec3.ZERO;
         } else {
            Vector3f worldOffset = new Vector3f(
               (float)renderPoint.x - this.entityRenderOrigin.x,
               (float)renderPoint.y - this.entityRenderOrigin.y,
               (float)renderPoint.z - this.entityRenderOrigin.z
            );
            this.renderToWorldDirection.transform(worldOffset);
            return !RoadRollerFaceAnchor.finite(worldOffset)
               ? Vec3.ZERO
               : this.entityWorldPosition.add((double)worldOffset.x, (double)worldOffset.y, (double)worldOffset.z);
         }
      }

      private Vec3 toWorldDirection(Vec3 renderDirection) {
         if (renderDirection == null) {
            return Vec3.ZERO;
         } else {
            Vector3f worldDirection = new Vector3f((float)renderDirection.x, (float)renderDirection.y, (float)renderDirection.z);
            this.renderToWorldDirection.transform(worldDirection);
            if (RoadRollerFaceAnchor.finite(worldDirection) && !(worldDirection.lengthSquared() <= 1.0E-8F)) {
               worldDirection.normalize();
               return new Vec3((double)worldDirection.x, (double)worldDirection.y, (double)worldDirection.z);
            } else {
               return Vec3.ZERO;
            }
         }
      }
   }
}
