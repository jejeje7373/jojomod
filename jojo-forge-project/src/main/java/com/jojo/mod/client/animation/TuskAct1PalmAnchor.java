package com.jojo.mod.client.animation;

import com.jojo.mod.client.effect.SpinRightArmVfxRenderer;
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
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class TuskAct1PalmAnchor {
   private static final double SPHERE_CENTER_Y_PIXELS = 7.55;
   private static final double SPHERE_CENTER_Z_PIXELS = 0.25;
   private static final double HEAD_SIDE_X_PIXELS = 4.05;
   private static final double HEAD_SIDE_Y_PIXELS = -4.0;
   private static final Map<UUID, TuskAct1PalmAnchor.Capture> CAPTURES = new HashMap<>();
   private static final Map<UUID, TuskAct1PalmAnchor.ArmMidpointCapture> ARM_MIDPOINT_CAPTURES = new HashMap<>();
   private static final Map<UUID, TuskAct1PalmAnchor.Release> RELEASES = new HashMap<>();

   private TuskAct1PalmAnchor() {
   }

   public static void capture(
      LivingEntity entity, EntityModel<?> entityModel, PoseStack renderPose, float partialTick, Matrix4f entityRenderPose, Vec3 entityWorldPosition
   ) {
      if (entity instanceof AbstractClientPlayer player && entityModel instanceof PlayerModel<?> model && renderPose != null) {
         Vec3 playerPosition = entityWorldPosition == null ? interpolatedPlayerPosition(player, partialTick) : entityWorldPosition;
         TuskAct1PalmAnchor.RenderFrame renderFrame = TuskAct1PalmAnchor.RenderFrame.create(entityRenderPose, playerPosition);
         if (renderFrame == null) {
            return;
         }

         boolean slim = "slim".equals(player.getModelName());
         double rightCenterX = slim ? -0.5 : -1.0;
         double leftCenterX = slim ? 0.5 : 1.0;
         TuskAct1PalmAnchor.PartTransform rightArm = capturePartTransform(renderPose, model.rightArm, renderFrame);
         TuskAct1PalmAnchor.PartTransform leftArm = capturePartTransform(renderPose, model.leftArm, renderFrame);
         TuskAct1PalmAnchor.PartTransform head = capturePartTransform(renderPose, model.head, renderFrame);
         Vec3 rightPalm = rightArm.point(rightCenterX, 7.55, 0.25);
         Vec3 leftPalm = leftArm.point(leftCenterX, 7.55, 0.25);
         SpinRightArmVfxRenderer.ArmMidpointAnchor rightMidpoint = SpinRightArmVfxRenderer.captureArmMidpoint(
            renderPose, model, player, HumanoidArm.RIGHT, slim, partialTick
         );
         SpinRightArmVfxRenderer.ArmMidpointAnchor leftMidpoint = SpinRightArmVfxRenderer.captureArmMidpoint(
            renderPose, model, player, HumanoidArm.LEFT, slim, partialTick
         );
         Vec3 rightArmMidpoint = rightMidpoint == null ? Vec3.ZERO : renderFrame.toWorldPoint(rightMidpoint.renderPosition());
         Vec3 rightArmMidpointNormal = rightMidpoint == null ? Vec3.ZERO : renderFrame.toWorldDirection(rightMidpoint.renderNormal());
         Vec3 leftArmMidpoint = leftMidpoint == null ? Vec3.ZERO : renderFrame.toWorldPoint(leftMidpoint.renderPosition());
         Vec3 leftArmMidpointNormal = leftMidpoint == null ? Vec3.ZERO : renderFrame.toWorldDirection(leftMidpoint.renderNormal());
         Vec3 rightHead = head.point(-4.05, -4.0, 0.0);
         Vec3 leftHead = head.point(4.05, -4.0, 0.0);
         Vec3 rightHeadNormal = head.direction(-1.0, 0.0, 0.0);
         Vec3 leftHeadNormal = head.direction(1.0, 0.0, 0.0);
         long gameTime = player.level().getGameTime();
         if (validPalm(rightArmMidpoint, playerPosition)
            && validDirection(rightArmMidpointNormal)
            && validPalm(leftArmMidpoint, playerPosition)
            && validDirection(leftArmMidpointNormal)) {
            ARM_MIDPOINT_CAPTURES.put(
               player.getUUID(),
               new TuskAct1PalmAnchor.ArmMidpointCapture(
                  new TuskAct1PalmAnchor.ArmMidpoint(rightArmMidpoint, rightArmMidpointNormal),
                  new TuskAct1PalmAnchor.ArmMidpoint(leftArmMidpoint, leftArmMidpointNormal),
                  playerPosition,
                  gameTime
               )
            );
         }

         TuskAct1PalmAnchor.Capture previous = CAPTURES.get(player.getUUID());
         TuskAct1PalmAnchor.Palms palms = validPalm(rightPalm, playerPosition)
               && validPalm(leftPalm, playerPosition)
               && validPalm(rightArmMidpoint, playerPosition)
               && validPalm(leftArmMidpoint, playerPosition)
               && validDirection(rightArmMidpointNormal)
               && validDirection(leftArmMidpointNormal)
               && validPalm(rightHead, playerPosition)
               && validPalm(leftHead, playerPosition)
               && validDirection(rightHeadNormal)
               && validDirection(leftHeadNormal)
            ? new TuskAct1PalmAnchor.Palms(
               rightPalm,
               leftPalm,
               rightArmMidpoint,
               rightArmMidpointNormal,
               leftArmMidpoint,
               leftArmMidpointNormal,
               rightHead,
               rightHeadNormal,
               leftHead,
               leftHeadNormal
            )
            : (previous != null && gameTime - previous.gameTime <= 3L ? previous.palms : null);
         CAPTURES.put(player.getUUID(), new TuskAct1PalmAnchor.Capture(palms, playerPosition, gameTime));
         pruneStale(gameTime);
         return;
      }
   }

   public static TuskAct1PalmAnchor.Palms getFresh(AbstractClientPlayer player) {
      TuskAct1PalmAnchor.Capture capture = getFreshCapture(player);
      return capture != null
            && capture.palms != null
            && validPalm(capture.palms.right, player.position())
            && validPalm(capture.palms.left, player.position())
            && validPalm(capture.palms.rightArmMidpoint, player.position())
            && validDirection(capture.palms.rightArmMidpointNormal)
            && validPalm(capture.palms.leftArmMidpoint, player.position())
            && validDirection(capture.palms.leftArmMidpointNormal)
            && validPalm(capture.palms.rightHead, player.position())
            && validPalm(capture.palms.leftHead, player.position())
            && validDirection(capture.palms.rightHeadNormal)
            && validDirection(capture.palms.leftHeadNormal)
         ? capture.palms
         : null;
   }

   public static TuskAct1PalmAnchor.ArmMidpoint getFreshArmMidpoint(AbstractClientPlayer player, boolean rightArm) {
      if (player == null) {
         return null;
      } else {
         TuskAct1PalmAnchor.ArmMidpointCapture capture = ARM_MIDPOINT_CAPTURES.get(player.getUUID());
         if (capture != null && player.level().getGameTime() - capture.gameTime <= 2L && !(player.position().distanceToSqr(capture.playerPosition) > 4.0)) {
            TuskAct1PalmAnchor.ArmMidpoint midpoint = rightArm ? capture.right : capture.left;
            return midpoint != null && validPalm(midpoint.position, player.position()) && validDirection(midpoint.normal) ? midpoint : null;
         } else {
            ARM_MIDPOINT_CAPTURES.remove(player.getUUID());
            return null;
         }
      }
   }

   public static TuskAct1PalmAnchor.Palms freezeForRelease(AbstractClientPlayer player) {
      TuskAct1PalmAnchor.Palms palms = getFresh(player);
      if (player != null && palms != null) {
         RELEASES.put(player.getUUID(), new TuskAct1PalmAnchor.Release(palms, player.level().getGameTime()));
         return palms;
      } else {
         return null;
      }
   }

   public static TuskAct1PalmAnchor.Palms getFreshRelease(AbstractClientPlayer player) {
      if (player == null) {
         return null;
      } else {
         TuskAct1PalmAnchor.Release release = RELEASES.get(player.getUUID());
         if (release != null
            && player.level().getGameTime() - release.gameTime <= 6L
            && validPalm(release.palms.right, player.position())
            && validPalm(release.palms.left, player.position())
            && validPalm(release.palms.rightArmMidpoint, player.position())
            && validDirection(release.palms.rightArmMidpointNormal)
            && validPalm(release.palms.leftArmMidpoint, player.position())
            && validDirection(release.palms.leftArmMidpointNormal)
            && validPalm(release.palms.rightHead, player.position())
            && validPalm(release.palms.leftHead, player.position())
            && validDirection(release.palms.rightHeadNormal)
            && validDirection(release.palms.leftHeadNormal)) {
            return release.palms;
         } else {
            RELEASES.remove(player.getUUID());
            return null;
         }
      }
   }

   private static TuskAct1PalmAnchor.Capture getFreshCapture(AbstractClientPlayer player) {
      if (player == null) {
         return null;
      } else {
         TuskAct1PalmAnchor.Capture capture = CAPTURES.get(player.getUUID());
         if (capture != null && player.level().getGameTime() - capture.gameTime <= 3L && !(player.position().distanceToSqr(capture.playerPosition) > 4.0)) {
            return capture;
         } else {
            CAPTURES.remove(player.getUUID());
            return null;
         }
      }
   }

   public static void clear() {
      CAPTURES.clear();
      ARM_MIDPOINT_CAPTURES.clear();
      RELEASES.clear();
   }

   private static void pruneStale(long gameTime) {
      Iterator<Entry<UUID, TuskAct1PalmAnchor.Capture>> iterator = CAPTURES.entrySet().iterator();

      while (iterator.hasNext()) {
         if (gameTime - iterator.next().getValue().gameTime > 20L) {
            iterator.remove();
         }
      }

      Iterator<Entry<UUID, TuskAct1PalmAnchor.ArmMidpointCapture>> midpointIterator = ARM_MIDPOINT_CAPTURES.entrySet().iterator();

      while (midpointIterator.hasNext()) {
         if (gameTime - midpointIterator.next().getValue().gameTime > 20L) {
            midpointIterator.remove();
         }
      }

      Iterator<Entry<UUID, TuskAct1PalmAnchor.Release>> releaseIterator = RELEASES.entrySet().iterator();

      while (releaseIterator.hasNext()) {
         if (gameTime - releaseIterator.next().getValue().gameTime > 20L) {
            releaseIterator.remove();
         }
      }
   }

   private static TuskAct1PalmAnchor.PartTransform capturePartTransform(PoseStack renderPose, ModelPart part, TuskAct1PalmAnchor.RenderFrame renderFrame) {
      renderPose.pushPose();

      TuskAct1PalmAnchor.PartTransform var3;
      try {
         part.translateAndRotate(renderPose);
         var3 = new TuskAct1PalmAnchor.PartTransform(new Matrix4f(renderPose.last().pose()), renderFrame);
      } finally {
         renderPose.popPose();
      }

      return var3;
   }

   private static Vec3 interpolatedPlayerPosition(AbstractClientPlayer player, float partialTick) {
      float frame = Mth.clamp(partialTick, 0.0F, 1.0F);
      return new Vec3(
         Mth.lerp((double)frame, player.xo, player.getX()),
         Mth.lerp((double)frame, player.yo, player.getY()),
         Mth.lerp((double)frame, player.zo, player.getZ())
      );
   }

   private static boolean finite(Vector3f vector) {
      return vector != null && Float.isFinite(vector.x) && Float.isFinite(vector.y) && Float.isFinite(vector.z);
   }

   private static boolean validPalm(Vec3 palm, Vec3 playerPosition) {
      return palm != null
         && Double.isFinite(palm.x)
         && Double.isFinite(palm.y)
         && Double.isFinite(palm.z)
         && palm.distanceToSqr(playerPosition) <= 9.0;
   }

   private static boolean validDirection(Vec3 direction) {
      return direction != null
         && Double.isFinite(direction.x)
         && Double.isFinite(direction.y)
         && Double.isFinite(direction.z)
         && direction.lengthSqr() > 1.0E-6;
   }

   public static record ArmMidpoint(Vec3 position, Vec3 normal) {
   }

   private static record ArmMidpointCapture(TuskAct1PalmAnchor.ArmMidpoint right, TuskAct1PalmAnchor.ArmMidpoint left, Vec3 playerPosition, long gameTime) {
   }

   private static record Capture(TuskAct1PalmAnchor.Palms palms, Vec3 playerPosition, long gameTime) {
   }

   public static record Palms(
      Vec3 right,
      Vec3 left,
      Vec3 rightArmMidpoint,
      Vec3 rightArmMidpointNormal,
      Vec3 leftArmMidpoint,
      Vec3 leftArmMidpointNormal,
      Vec3 rightHead,
      Vec3 rightHeadNormal,
      Vec3 leftHead,
      Vec3 leftHeadNormal
   ) {
   }

   private static record PartTransform(Matrix4f pose, TuskAct1PalmAnchor.RenderFrame renderFrame) {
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

   private static record Release(TuskAct1PalmAnchor.Palms palms, long gameTime) {
   }

   private static record RenderFrame(Vector3f entityRenderOrigin, Matrix3f renderToWorldDirection, Vec3 entityWorldPosition) {
      private static TuskAct1PalmAnchor.RenderFrame create(Matrix4f entityRenderPose, Vec3 entityWorldPosition) {
         if (entityRenderPose != null && entityWorldPosition != null) {
            Vector3f renderOrigin = new Vector3f(0.0F, 0.0F, 0.0F);
            entityRenderPose.transformPosition(renderOrigin);
            Matrix3f inverseBase = new Matrix3f(entityRenderPose);
            float determinant = inverseBase.determinant();
            if (Float.isFinite(determinant) && !(Math.abs(determinant) <= 1.0E-8F)) {
               inverseBase.invert();
               return new TuskAct1PalmAnchor.RenderFrame(renderOrigin, inverseBase, entityWorldPosition);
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
            return !TuskAct1PalmAnchor.finite(worldOffset)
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
            if (TuskAct1PalmAnchor.finite(worldDirection) && !(worldDirection.lengthSquared() <= 1.0E-8F)) {
               worldDirection.normalize();
               return new Vec3((double)worldDirection.x, (double)worldDirection.y, (double)worldDirection.z);
            } else {
               return Vec3.ZERO;
            }
         }
      }
   }
}
