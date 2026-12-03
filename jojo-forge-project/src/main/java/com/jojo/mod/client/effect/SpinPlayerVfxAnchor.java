package com.jojo.mod.client.effect;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class SpinPlayerVfxAnchor {
   private static final double ARM_DEPTH_BLOCKS = 0.25;
   private static UUID capturedPlayer;
   private static SpinPlayerVfxAnchor.Anchor capturedAnchor;
   private static Vec3 capturedPlayerPosition;
   private static double capturedAnchorScore = 1.0 / 0.0;
   private static long capturedGameTime = -9223372036854775808L;

   private SpinPlayerVfxAnchor() {
   }

   public static void updateFromModel(
      PoseStack renderPose, PlayerModel<AbstractClientPlayer> model, AbstractClientPlayer player, float partialTick, boolean slim
   ) {
      Minecraft minecraft = Minecraft.getInstance();
      if (renderPose != null && model != null && player != null && minecraft.player == player) {
         ModelPart body = model.body;
         ModelPart arm = player.getMainArm() == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
         if (body != null && arm != null) {
            Vec3 playerPosition = interpolatedPlayerPosition(player, partialTick);
            Quaternionf cameraRotation = new Quaternionf(minecraft.gameRenderer.getMainCamera().rotation());
            Vector3f renderedFeet = rootPointRender(renderPose, 0.0, 24.0, 0.0);
            Vec3 chest = partPointWorld(renderPose, body, 0.0, 4.55, 0.0, renderedFeet, playerPosition, cameraRotation);
            Vec3 bodyRight = partDirection(renderPose, body, 0.0, 4.55, 0.0, -1.0, 0.0, 0.0, renderedFeet, playerPosition, cameraRotation);
            Vec3 bodyForward = partDirection(renderPose, body, 0.0, 4.55, 0.0, 0.0, 0.0, -1.0, renderedFeet, playerPosition, cameraRotation);
            Vec3 bodyUp = partDirection(renderPose, body, 0.0, 4.55, 0.0, 0.0, -1.0, 0.0, renderedFeet, playerPosition, cameraRotation);
            double armCenterX;
            if (player.getMainArm() == HumanoidArm.RIGHT) {
               armCenterX = slim ? -0.5 : -1.0;
            } else {
               armCenterX = slim ? 0.5 : 1.0;
            }

            Vec3 shoulder = partPointWorld(renderPose, arm, armCenterX, 0.55, 0.0, renderedFeet, playerPosition, cameraRotation);
            Vec3 elbow = partPointWorld(renderPose, arm, armCenterX, 4.25, 0.0, renderedFeet, playerPosition, cameraRotation);
            Vec3 palm = partPointWorld(renderPose, arm, armCenterX, 9.65, 0.0, renderedFeet, playerPosition, cameraRotation);
            Vec3 armOut = partDirection(renderPose, arm, armCenterX, 9.65, 0.0, 0.0, 1.0, 0.0, renderedFeet, playerPosition, cameraRotation);
            Vec3 palmAcross = partDirection(renderPose, arm, armCenterX, 9.65, 0.0, -1.0, 0.0, 0.0, renderedFeet, playerPosition, cameraRotation);
            Vec3 palmDepth = partDirection(renderPose, arm, armCenterX, 9.65, 0.0, 0.0, 0.0, -1.0, renderedFeet, playerPosition, cameraRotation);
            SpinPlayerVfxAnchor.HandBasis palmBasis = orthonormalizePalm(armOut, palmAcross, palmDepth);
            double armWidth = (slim ? 3.0 : 4.0) / 16.0;
            double handScale = Math.sqrt(armWidth * 0.25);
            SpinPlayerVfxAnchor.Anchor anchor = new SpinPlayerVfxAnchor.Anchor(
               chest,
               shoulder,
               elbow,
               palm,
               safeNormalize(bodyForward, palmBasis.depth),
               safeNormalize(bodyRight, palmBasis.across),
               safeNormalize(bodyUp, new Vec3(0.0, 1.0, 0.0)),
               palmBasis.out,
               palmBasis.across,
               palmBasis.depth,
               armWidth,
               0.25,
               handScale
            );
            if (anchor.isFinite() && anchorMatchesPlayer(anchor, playerPosition, player)) {
               long gameTime = player.level().getGameTime();
               double score = anchorScore(anchor, playerPosition, player);
               if (capturedPlayer == null
                  || !capturedPlayer.equals(player.getUUID())
                  || capturedGameTime != gameTime
                  || !(score > capturedAnchorScore + 0.015)) {
                  capturedPlayer = player.getUUID();
                  capturedAnchor = anchor;
                  capturedPlayerPosition = playerPosition;
                  capturedAnchorScore = score;
                  capturedGameTime = gameTime;
               }
            }
         } else {
            clear(player);
         }
      }
   }

   public static SpinPlayerVfxAnchor.Anchor getFresh(AbstractClientPlayer player) {
      if (player != null && capturedAnchor != null && capturedPlayer != null && capturedPlayer.equals(player.getUUID())) {
         if (player.level().getGameTime() - capturedGameTime <= 1L
            && capturedPlayerPosition != null
            && !(player.position().distanceToSqr(capturedPlayerPosition) > 2.25)
            && anchorMatchesPlayer(capturedAnchor, player.position(), player)) {
            return capturedAnchor;
         } else {
            clear(player);
            return null;
         }
      } else {
         return null;
      }
   }

   public static void clear() {
      capturedPlayer = null;
      capturedAnchor = null;
      capturedPlayerPosition = null;
      capturedAnchorScore = 1.0 / 0.0;
      capturedGameTime = -9223372036854775808L;
   }

   private static void clear(AbstractClientPlayer player) {
      if (player != null && player.getUUID().equals(capturedPlayer)) {
         clear();
      }
   }

   private static Vector3f rootPointRender(PoseStack renderPose, double localX, double localY, double localZ) {
      return renderPose.last().pose().transformPosition((float)(localX / 16.0), (float)(localY / 16.0), (float)(localZ / 16.0), new Vector3f());
   }

   private static Vec3 partPointWorld(
      PoseStack renderPose, ModelPart part, double localX, double localY, double localZ, Vector3f renderedFeet, Vec3 playerPosition, Quaternionf cameraRotation
   ) {
      renderPose.pushPose();

      Vec3 var12;
      try {
         part.translateAndRotate(renderPose);
         Vector3f transformed = renderPose.last()
            .pose()
            .transformPosition((float)(localX / 16.0), (float)(localY / 16.0), (float)(localZ / 16.0), new Vector3f());
         transformed.sub(renderedFeet);
         cameraRotation.transform(transformed);
         var12 = playerPosition.add((double)transformed.x(), (double)transformed.y(), (double)transformed.z());
      } finally {
         renderPose.popPose();
      }

      return var12;
   }

   private static Vec3 partDirection(
      PoseStack renderPose,
      ModelPart part,
      double originX,
      double originY,
      double originZ,
      double directionX,
      double directionY,
      double directionZ,
      Vector3f renderedFeet,
      Vec3 playerPosition,
      Quaternionf cameraRotation
   ) {
      Vec3 origin = partPointWorld(renderPose, part, originX, originY, originZ, renderedFeet, playerPosition, cameraRotation);
      Vec3 endpoint = partPointWorld(
         renderPose, part, originX + directionX, originY + directionY, originZ + directionZ, renderedFeet, playerPosition, cameraRotation
      );
      return safeNormalize(endpoint.subtract(origin), Vec3.ZERO);
   }

   private static Vec3 interpolatedPlayerPosition(AbstractClientPlayer player, float partialTick) {
      float frame = Mth.clamp(partialTick, 0.0F, 1.0F);
      return new Vec3(
         Mth.lerp((double)frame, player.xo, player.getX()),
         Mth.lerp((double)frame, player.yo, player.getY()),
         Mth.lerp((double)frame, player.zo, player.getZ())
      );
   }

   private static boolean anchorMatchesPlayer(SpinPlayerVfxAnchor.Anchor anchor, Vec3 playerPosition, AbstractClientPlayer player) {
      if (anchor != null && playerPosition != null && player != null) {
         double bodyWidth = Math.max(0.6, (double)player.getBbWidth());
         double bodyHeight = Math.max(1.8, (double)player.getBbHeight());
         double horizontalLimit = Math.max(1.65, bodyWidth * 2.55);
         double verticalBelow = 0.8;
         double verticalAbove = Math.max(2.35, bodyHeight * 1.35);
         return pointInsidePlayerEnvelope(anchor.chest, playerPosition, horizontalLimit, verticalBelow, verticalAbove)
            && pointInsidePlayerEnvelope(anchor.shoulder, playerPosition, horizontalLimit, verticalBelow, verticalAbove)
            && pointInsidePlayerEnvelope(anchor.elbow, playerPosition, horizontalLimit, verticalBelow, verticalAbove)
            && pointInsidePlayerEnvelope(anchor.palm, playerPosition, horizontalLimit, verticalBelow, verticalAbove);
      } else {
         return false;
      }
   }

   private static double anchorScore(SpinPlayerVfxAnchor.Anchor anchor, Vec3 playerPosition, AbstractClientPlayer player) {
      double expectedY = playerPosition.y + Math.max(1.0, (double)player.getBbHeight()) * 0.62;
      Vec3 expectedChest = new Vec3(playerPosition.x, expectedY, playerPosition.z);
      return anchor.chest.distanceToSqr(expectedChest) + anchor.shoulder.distanceToSqr(anchor.chest) * 0.025 + anchor.palm.distanceToSqr(anchor.elbow) * 0.01;
   }

   private static boolean pointInsidePlayerEnvelope(Vec3 point, Vec3 playerPosition, double horizontalLimit, double verticalBelow, double verticalAbove) {
      if (!isFinite(point)) {
         return false;
      } else {
         double dx = point.x - playerPosition.x;
         double dz = point.z - playerPosition.z;
         double dy = point.y - playerPosition.y;
         return dx * dx + dz * dz <= horizontalLimit * horizontalLimit && dy >= -verticalBelow && dy <= verticalAbove;
      }
   }

   private static SpinPlayerVfxAnchor.HandBasis orthonormalizePalm(Vec3 outHint, Vec3 acrossHint, Vec3 depthHint) {
      Vec3 out = safeNormalize(outHint, new Vec3(0.0, -1.0, 0.0));
      Vec3 acrossProjected = acrossHint.subtract(out.scale(acrossHint.dot(out)));
      Vec3 across = safeNormalize(acrossProjected, out.cross(depthHint));
      Vec3 depthProjected = depthHint.subtract(out.scale(depthHint.dot(out))).subtract(across.scale(depthHint.dot(across)));
      Vec3 depth = safeNormalize(depthProjected, across.cross(out));
      across = safeNormalize(out.cross(depth), across);
      return new SpinPlayerVfxAnchor.HandBasis(out, across, depth);
   }

   private static Vec3 safeNormalize(Vec3 value, Vec3 fallback) {
      if (isFinite(value) && value.lengthSqr() > 1.0E-8) {
         return value.normalize();
      } else {
         return isFinite(fallback) && fallback.lengthSqr() > 1.0E-8 ? fallback.normalize() : new Vec3(0.0, 1.0, 0.0);
      }
   }

   private static boolean isFinite(Vec3 value) {
      return value != null && Double.isFinite(value.x) && Double.isFinite(value.y) && Double.isFinite(value.z);
   }

   public static record Anchor(
      Vec3 chest,
      Vec3 shoulder,
      Vec3 elbow,
      Vec3 palm,
      Vec3 bodyForward,
      Vec3 bodyRight,
      Vec3 bodyUp,
      Vec3 palmOut,
      Vec3 palmAcross,
      Vec3 palmDepth,
      double handWidth,
      double handDepth,
      double handScale
   ) {
      private boolean isFinite() {
         return SpinPlayerVfxAnchor.isFinite(this.chest)
            && SpinPlayerVfxAnchor.isFinite(this.shoulder)
            && SpinPlayerVfxAnchor.isFinite(this.elbow)
            && SpinPlayerVfxAnchor.isFinite(this.palm)
            && SpinPlayerVfxAnchor.isFinite(this.bodyForward)
            && SpinPlayerVfxAnchor.isFinite(this.bodyRight)
            && SpinPlayerVfxAnchor.isFinite(this.bodyUp)
            && SpinPlayerVfxAnchor.isFinite(this.palmOut)
            && SpinPlayerVfxAnchor.isFinite(this.palmAcross)
            && SpinPlayerVfxAnchor.isFinite(this.palmDepth)
            && Double.isFinite(this.handWidth)
            && Double.isFinite(this.handDepth)
            && Double.isFinite(this.handScale)
            && this.handScale > 0.0;
      }
   }

   private static record HandBasis(Vec3 out, Vec3 across, Vec3 depth) {
   }
}
