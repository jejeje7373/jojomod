package com.jojo.mod.client.renderer.layer;

import com.jojo.mod.client.stand.TuskAct4VTimeStopClientData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

public final class TuskAct4VRotationRingLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
   private static final float OUTLINE_R = 0.018F;
   private static final float OUTLINE_G = 0.255F;
   private static final float OUTLINE_B = 0.9F;
   private static final float CORE_R = 0.5F;
   private static final float CORE_G = 0.94F;
   private static final float CORE_B = 1.0F;
   private static final float RING_OUTLINE_HALF_WIDTH = 0.0175F;
   private static final float RING_CORE_HALF_WIDTH = 0.0088F;
   private static final float[] LEG_RING_Y_PIXELS = new float[]{5.05F, 8.45F, 11.9F};
   private static final float[] ARM_RING_Y_PIXELS = new float[]{2.05F, 5.95F};
   private final boolean slim;

   public TuskAct4VRotationRingLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent, boolean slim) {
      super(parent);
      this.slim = slim;
   }

   public void render(
      PoseStack poseStack,
      MultiBufferSource bufferSource,
      int packedLight,
      AbstractClientPlayer player,
      float limbSwing,
      float limbSwingAmount,
      float partialTick,
      float ageInTicks,
      float netHeadYaw,
      float headPitch
   ) {
      if (player != null && !player.isSpectator() && TuskAct4VTimeStopClientData.isOwner(player.getUUID())) {
         PlayerModel<AbstractClientPlayer> model = (PlayerModel<AbstractClientPlayer>)this.getParentModel();
         VertexConsumer consumer = bufferSource.getBuffer(RenderType.lightning());
         float activeAge = TuskAct4VTimeStopClientData.getActiveAge(partialTick);
         UUID uuid = player.getUUID();
         renderLegSet(poseStack, consumer, model.rightLeg, uuid, false, activeAge);
         renderLegSet(poseStack, consumer, model.leftLeg, uuid, true, activeAge);
         renderUpperBodySet(poseStack, consumer, model.body, uuid, activeAge);
         this.renderArmSet(poseStack, consumer, model.rightArm, uuid, false, activeAge);
         this.renderArmSet(poseStack, consumer, model.leftArm, uuid, true, activeAge);
      }
   }

   private static void renderLegSet(PoseStack poseStack, VertexConsumer consumer, ModelPart leg, UUID uuid, boolean left, float age) {
      if (leg != null && leg.visible) {
         poseStack.pushPose();
         leg.translateAndRotate(poseStack);
         Matrix4f pose = poseStack.last().pose();
         int channelBase = left ? 29184 : 28928;
         int revealBase = left ? 3 : 0;
         float side = left ? -1.0F : 1.0F;
         renderConfiguredRing(
            pose,
            consumer,
            uuid,
            channelBase,
            new Vec3(0.0, (double)LEG_RING_Y_PIXELS[0] / 16.0, -0.003125),
            0.371875F,
            0.25625F,
            0.34F,
            -0.52F * side,
            0.028F,
            0.56F * side,
            reveal(age, revealBase),
            age
         );
         renderConfiguredRing(
            pose,
            consumer,
            uuid,
            channelBase + 1,
            new Vec3(0.0, (double)LEG_RING_Y_PIXELS[1] / 16.0, 0.0),
            0.315625F,
            0.234375F,
            0.18F,
            -0.28F * side,
            0.024F,
            -0.49F * side,
            reveal(age, revealBase + 1),
            age
         );
         renderConfiguredRing(
            pose,
            consumer,
            uuid,
            channelBase + 2,
            new Vec3(0.0, (double)LEG_RING_Y_PIXELS[2] / 16.0, 0.034375),
            0.390625F,
            0.284375F,
            0.28F,
            -0.4F * side,
            0.031F,
            0.61F * side,
            reveal(age, revealBase + 2),
            age
         );
         poseStack.popPose();
      }
   }

   private static void renderUpperBodySet(PoseStack poseStack, VertexConsumer consumer, ModelPart body, UUID uuid, float age) {
      if (body != null && body.visible) {
         poseStack.pushPose();
         body.translateAndRotate(poseStack);
         Matrix4f pose = poseStack.last().pose();
         renderConfiguredRing(pose, consumer, uuid, 29440, new Vec3(0.0, 0.25625, 0.0), 0.46875F, 0.309375F, 0.13F, -0.24F, 0.026F, 0.4F, reveal(age, 6), age);
         renderConfiguredRing(pose, consumer, uuid, 29441, new Vec3(0.0, -0.04375, 0.0), 0.3375F, 0.2375F, -0.26F, 0.36F, 0.023F, -0.46F, reveal(age, 7), age);
         renderConfiguredRing(pose, consumer, uuid, 29442, new Vec3(0.0, -0.61875, 0.0), 0.428125F, 0.3625F, 0.42F, -0.1F, 0.028F, 0.52F, reveal(age, 8), age);
         poseStack.popPose();
      }
   }

   private void renderArmSet(PoseStack poseStack, VertexConsumer consumer, ModelPart arm, UUID uuid, boolean left, float age) {
      if (arm != null && arm.visible) {
         poseStack.pushPose();
         arm.translateAndRotate(poseStack);
         Matrix4f pose = poseStack.last().pose();
         int channelBase = left ? 29952 : 29696;
         int revealBase = left ? 15 : 9;
         double centerX = (left ? 1.0 : -1.0) * (this.slim ? 0.5 : 1.0) / 16.0;
         float side = left ? -1.0F : 1.0F;
         renderConfiguredRing(
            pose,
            consumer,
            uuid,
            channelBase,
            new Vec3(centerX, (double)ARM_RING_Y_PIXELS[0] / 16.0, -0.00125),
            0.290625F,
            0.221875F,
            0.24F,
            -0.44F * side,
            0.024F,
            0.58F * side,
            reveal(age, revealBase),
            age
         );
         renderConfiguredRing(
            pose,
            consumer,
            uuid,
            channelBase + 1,
            new Vec3(centerX, (double)ARM_RING_Y_PIXELS[1] / 16.0, 0.0),
            0.25625F,
            0.20625F,
            0.16F,
            -0.2F * side,
            0.022F,
            -0.52F * side,
            reveal(age, revealBase + 1),
            age
         );
         Vec3 wristCenter = new Vec3(centerX, 0.571875, 0.0);
         renderConfiguredRing(
            pose,
            consumer,
            uuid,
            channelBase + 2,
            wristCenter,
            0.3F,
            0.2625F,
            0.34F * side,
            -0.18F * side,
            0.026F,
            left ? -0.68F : 0.68F,
            reveal(age, revealBase + 2),
            age
         );
         renderConfiguredRing(
            pose,
            consumer,
            uuid,
            channelBase + 3,
            wristCenter,
            0.190625F,
            0.17F,
            0.28F * side,
            -0.1F * side,
            0.023F,
            left ? 0.74F : -0.74F,
            reveal(age, revealBase + 3),
            age
         );
         renderConfiguredRing(
            pose,
            consumer,
            uuid,
            channelBase + 4,
            new Vec3(centerX, 0.684375, 0.00625),
            0.2375F,
            0.19375F,
            0.18F * side,
            -0.06F * side,
            0.024F,
            left ? -0.76F : 0.76F,
            reveal(age, revealBase + 4),
            age
         );
         renderConfiguredRing(
            pose,
            consumer,
            uuid,
            channelBase + 5,
            new Vec3(centerX, 0.784375, 0.01375),
            0.16875F,
            0.13625F,
            0.1F * side,
            -0.02F * side,
            0.022F,
            left ? 0.82F : -0.82F,
            reveal(age, revealBase + 5),
            age
         );
         poseStack.popPose();
      }
   }

   private static void renderConfiguredRing(
      Matrix4f pose,
      VertexConsumer consumer,
      UUID uuid,
      int channel,
      Vec3 center,
      float radiusX,
      float radiusZ,
      float baseTiltX,
      float baseTiltZ,
      float wobble,
      float speed,
      float reveal,
      float age
   ) {
      if (!(reveal <= 0.001F)) {
         float phase = random01(uuid, channel) * 6.2831855F;
         float sizeX = 0.84F + random01(uuid, channel + 16) * 0.34F;
         float sizeZ = 0.82F + random01(uuid, channel + 32) * 0.36F;
         float tiltX = baseTiltX + (random01(uuid, channel + 256) - 0.5F) * 0.06F;
         float tiltZ = baseTiltZ + (random01(uuid, channel + 512) - 0.5F) * 0.07F;
         float speedScale = 0.92F + random01(uuid, channel + 768) * 0.18F;
         float wobbleScale = 0.92F + random01(uuid, channel + 1024) * 0.32F;
         renderClosedWobblingRing(
            pose, consumer, center, radiusX * sizeX, radiusZ * sizeZ, tiltX, tiltZ, wobble * wobbleScale, phase, speed * speedScale, reveal, age
         );
      }
   }

   private static float reveal(float age, int order) {
      float local = (age - (float)order * 1.45F) / 9.5F;
      return smoothStep(local);
   }

   private static void renderClosedWobblingRing(
      Matrix4f pose,
      VertexConsumer consumer,
      Vec3 center,
      float radiusX,
      float radiusZ,
      float tiltX,
      float tiltZ,
      float wobble,
      float seedPhase,
      float speed,
      float reveal,
      float age
   ) {
      int fullSegments = 128;
      float clampedReveal = Mth.clamp(reveal, 0.0F, 1.0F);
      boolean closed = clampedReveal >= 0.999F;
      float spin = seedPhase + age * speed;
      float lurchClock = age * (0.1F + Math.abs(speed) * 0.52F) + seedPhase;
      float lurchX = tiltX
         + Mth.sin(lurchClock * 1.03F + seedPhase * 0.31F) * (0.09F + wobble * 1.55F)
         + Mth.cos(lurchClock * 1.67F - seedPhase * 0.48F) * 0.025F;
      float lurchZ = tiltZ
         + Mth.cos(lurchClock * 0.88F - seedPhase * 0.27F) * (0.082F + wobble * 1.45F)
         + Mth.sin(lurchClock * 1.51F + seedPhase * 0.42F) * 0.022F;
      float planeYaw = Mth.sin(lurchClock * 0.72F + seedPhase * 0.46F) * (0.09F + wobble * 0.6F);
      float scaleX = 1.0F
         + Mth.sin(lurchClock * 0.77F + seedPhase * 0.71F) * (0.055F + wobble * 0.8F)
         + Mth.cos(lurchClock * 1.21F - seedPhase * 0.23F) * 0.018F;
      float scaleZ = 1.0F
         + Mth.cos(lurchClock * 0.83F - seedPhase * 0.38F) * (0.05F + wobble * 0.74F)
         + Mth.sin(lurchClock * 1.17F + seedPhase * 0.33F) * 0.017F;
      Vec3 basisU = new Vec3((double)(radiusX * scaleX), 0.0, 0.0).yRot(planeYaw).xRot(lurchX).zRot(lurchZ);
      Vec3 basisV = new Vec3(0.0, 0.0, (double)(radiusZ * scaleZ)).yRot(planeYaw).xRot(lurchX).zRot(lurchZ);
      Vec3 planeNormal = safeNormalize(basisU.cross(basisV), new Vec3(0.0, -1.0, 0.0));
      Vec3 liveCenter = center.add(
         (double)(Mth.sin(lurchClock * 1.37F + seedPhase) * wobble * 0.55F),
         (double)(Mth.cos(lurchClock * 1.19F - seedPhase * 0.5F) * wobble * 0.34F),
         (double)(Mth.sin(lurchClock * 1.29F - seedPhase) * wobble * 0.46F)
      );
      float visibleFraction = closed ? 1.0F : clampedReveal;
      int segmentCount = closed ? 128 : Math.max(2, Mth.ceil(128.0F * visibleFraction));
      int pointCount = closed ? 128 : segmentCount + 1;
      List<Vec3> points = new ArrayList<>(pointCount);

      for (int pointIndex = 0; pointIndex < pointCount; pointIndex++) {
         float t = closed ? (float)pointIndex / 128.0F : (float)pointIndex / (float)Math.max(1, segmentCount);
         float angle = spin + 6.2831855F * visibleFraction * t;
         points.add(liveCenter.add(basisU.scale((double)Mth.cos(angle))).add(basisV.scale((double)Mth.sin(angle))));
      }

      float alpha = 0.66F + clampedReveal * 0.1F;
      drawRingPolyline(pose, consumer, points, planeNormal, closed, alpha);
   }

   private static void drawRingPolyline(Matrix4f pose, VertexConsumer consumer, List<Vec3> points, Vec3 planeNormal, boolean closed, float alpha) {
      if (points.size() >= 2) {
         drawPlanarPolylineRibbon(pose, consumer, points, planeNormal, closed, 0.0175F, 0.018F, 0.255F, 0.9F, alpha);
         drawPlanarPolylineRibbon(pose, consumer, points, planeNormal, closed, 0.0088F, 0.5F, 0.94F, 1.0F, alpha * 0.95F);
      }
   }

   private static void drawPlanarPolylineRibbon(
      Matrix4f pose,
      VertexConsumer consumer,
      List<Vec3> points,
      Vec3 planeNormal,
      boolean closed,
      float halfWidth,
      float red,
      float green,
      float blue,
      float alpha
   ) {
      int pointCount = points.size();
      Vec3[] sides = new Vec3[pointCount];

      for (int index = 0; index < pointCount; index++) {
         Vec3 current = points.get(index);
         Vec3 previous;
         Vec3 next;
         if (closed) {
            previous = points.get((index - 1 + pointCount) % pointCount);
            next = points.get((index + 1) % pointCount);
         } else if (index == 0) {
            previous = current;
            next = points.get(1);
         } else if (index == pointCount - 1) {
            previous = points.get(pointCount - 2);
            next = current;
         } else {
            previous = points.get(index - 1);
            next = points.get(index + 1);
         }

         Vec3 tangent = next.subtract(previous);
         if (tangent.lengthSqr() < 1.0E-9) {
            tangent = next.subtract(current);
         }

         tangent = safeNormalize(tangent, new Vec3(1.0, 0.0, 0.0));
         sides[index] = safeNormalize(planeNormal.cross(tangent), new Vec3(1.0, 0.0, 0.0)).scale((double)halfWidth);
      }

      int segmentCount = closed ? pointCount : pointCount - 1;

      for (int index = 0; index < segmentCount; index++) {
         int nextIndex = (index + 1) % pointCount;
         Vec3 start = points.get(index);
         Vec3 end = points.get(nextIndex);
         Vec3 startSide = sides[index];
         Vec3 endSide = sides[nextIndex];
         quadDoubleSided(
            pose, consumer, start.add(startSide), end.add(endSide), end.subtract(endSide), start.subtract(startSide), red, green, blue, alpha
         );
      }
   }

   private static void quadDoubleSided(Matrix4f pose, VertexConsumer consumer, Vec3 a, Vec3 b, Vec3 c, Vec3 d, float red, float green, float blue, float alpha) {
      quad(pose, consumer, a, b, c, d, red, green, blue, alpha);
      quad(pose, consumer, d, c, b, a, red, green, blue, alpha);
   }

   private static void quad(Matrix4f pose, VertexConsumer consumer, Vec3 a, Vec3 b, Vec3 c, Vec3 d, float red, float green, float blue, float alpha) {
      vertex(pose, consumer, a, red, green, blue, alpha);
      vertex(pose, consumer, b, red, green, blue, alpha);
      vertex(pose, consumer, c, red, green, blue, alpha);
      vertex(pose, consumer, d, red, green, blue, alpha);
   }

   private static void vertex(Matrix4f pose, VertexConsumer consumer, Vec3 point, float red, float green, float blue, float alpha) {
      consumer.vertex(pose, (float)point.x, (float)point.y, (float)point.z).color(red, green, blue, alpha).endVertex();
   }

   private static Vec3 safeNormalize(Vec3 vector, Vec3 fallback) {
      if (vector != null && vector.lengthSqr() > 1.0E-8) {
         return vector.normalize();
      } else {
         return fallback != null && fallback.lengthSqr() > 1.0E-8 ? fallback.normalize() : new Vec3(1.0, 0.0, 0.0);
      }
   }

   private static float smoothStep(float value) {
      float t = Mth.clamp(value, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }

   private static float random01(UUID uuid, int channel) {
      long value = randomLong(uuid, channel);
      return (float)(value >>> 40 & 16777215L) / 1.6777216E7F;
   }

   private static long randomLong(UUID uuid, int channel) {
      long value = uuid.getMostSignificantBits() ^ Long.rotateLeft(uuid.getLeastSignificantBits(), 19) ^ (long)channel * -7046029254386353131L;
      value ^= value >>> 30;
      value *= -4658895280553007687L;
      value ^= value >>> 27;
      value *= -7723592293110705685L;
      return value ^ value >>> 31;
   }
}
