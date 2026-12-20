package com.jojo.mod.client.renderer.layer;

import com.jojo.mod.client.cinematic.RaceCinematicClientState;
import com.jojo.mod.client.spin.SpinPlayerPresentationData;
import com.jojo.mod.client.util.GoldenRatioGeometry;
import com.jojo.mod.mixin.client.HorseModelAccessor;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.model.HorseModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

public final class SpinHorseGoldenRotationLayer extends RenderLayer<Horse, HorseModel<Horse>> {
   private static final double PHI = GoldenRatioGeometry.PHI;
   private static final float OUTLINE_R = 1.0F;
   private static final float OUTLINE_G = 0.29F;
   private static final float OUTLINE_B = 0.035F;
   private static final float CORE_R = 1.0F;
   private static final float CORE_G = 0.8F;
   private static final float CORE_B = 0.16F;
   private static final float RING_OUTLINE_HALF_WIDTH = 0.0205F;
   private static final float RING_CORE_HALF_WIDTH = 0.0118F;
   private static final float FRAME_OUTLINE_HALF_WIDTH = 0.0225F;
   private static final float FRAME_CORE_HALF_WIDTH = 0.0132F;

   public SpinHorseGoldenRotationLayer(RenderLayerParent<Horse, HorseModel<Horse>> parent) {
      super(parent);
   }

   public void render(
      PoseStack poseStack,
      MultiBufferSource bufferSource,
      int packedLight,
      Horse horse,
      float limbSwing,
      float limbSwingAmount,
      float partialTick,
      float ageInTicks,
      float netHeadYaw,
      float headPitch
   ) {
      if (horse.getControllingPassenger() instanceof Player rider && rider.getVehicle() == horse && !horse.isSpectator()) {
         RaceCinematicClientState.ActiveView view = RaceCinematicClientState.getActiveView();
         boolean act2Cinematic = view != null && view.sceneId() == 8 && rider.getId() == view.entityId0();
         if (!SpinPlayerPresentationData.isSpinUser(rider) && !act2Cinematic) {
            return;
         }

         int gauge = Mth.clamp(SpinPlayerPresentationData.getSpinGauge(rider), 0, 1000);
         if (gauge <= 0 && !act2Cinematic) {
            return;
         }

         if (this.getParentModel() instanceof HorseModelAccessor accessor) {
            ModelPart[] legs = selectLegs(accessor, horse.isBaby());
            ModelPart body = accessor.jojo$getBody();
            if (body == null) {
               return;
            }

            VertexConsumer consumer = bufferSource.getBuffer(RenderType.lightning());
            float formationProgress;
            float rectangleProgress;
            if (act2Cinematic) {
               float cinematicAge = RaceCinematicClientState.getAge(partialTick);
               float fadeOut = cinematicAge > 128.0F ? Mth.clamp((145.0F - cinematicAge) / 17.0F, 0.0F, 1.0F) : 1.0F;
               formationProgress = Mth.clamp(smoothStep(Mth.clamp(cinematicAge / 16.0F, 0.35F, 1.0F)) * fadeOut, 0.0F, 1.0F);
               rectangleProgress = 0.0F;
            } else {
               formationProgress = Mth.clamp((float)gauge / 500.0F, 0.0F, 1.0F);
               rectangleProgress = stageProgress(gauge, 500, 1000);
            }

            renderRandomSequentialRings(poseStack, consumer, horse.getUUID(), legs, body, formationProgress, ageInTicks);
            if (rectangleProgress > 0.001F) {
               renderFrontLegToNeckFrames(poseStack, consumer, body, rectangleProgress);
            }

            return;
         }

         return;
      }
   }

   private static ModelPart[] selectLegs(HorseModelAccessor accessor, boolean baby) {
      return baby
         ? new ModelPart[]{
            accessor.jojo$getRightFrontBabyLeg(), accessor.jojo$getLeftFrontBabyLeg(), accessor.jojo$getRightHindBabyLeg(), accessor.jojo$getLeftHindBabyLeg()
         }
         : new ModelPart[]{accessor.jojo$getRightFrontLeg(), accessor.jojo$getLeftFrontLeg(), accessor.jojo$getRightHindLeg(), accessor.jojo$getLeftHindLeg()};
   }

   private static void renderRandomSequentialRings(
      PoseStack poseStack, VertexConsumer consumer, UUID horseUuid, ModelPart[] legs, ModelPart body, float formationProgress, float age
   ) {
      int[] legRingCounts = new int[legs.length];
      float[][] legRingReveal = new float[legs.length][];
      List<SpinHorseGoldenRotationLayer.RingSlot> slots = new ArrayList<>();

      for (int legIndex = 0; legIndex < legs.length; legIndex++) {
         int count = 2 + randomInt(horseUuid, 4352 + legIndex, 4);
         legRingCounts[legIndex] = count;
         legRingReveal[legIndex] = new float[count];

         for (int ringIndex = 0; ringIndex < count; ringIndex++) {
            int channel = 8448 + legIndex * 16 + ringIndex;
            slots.add(new SpinHorseGoldenRotationLayer.RingSlot(false, legIndex, ringIndex, randomLong(horseUuid, channel)));
         }
      }

      float[] bodyRingReveal = new float[2];
      slots.add(new SpinHorseGoldenRotationLayer.RingSlot(true, 0, 0, randomLong(horseUuid, 12544)));
      slots.add(new SpinHorseGoldenRotationLayer.RingSlot(true, 0, 1, randomLong(horseUuid, 12545)));
      slots.sort(Comparator.comparingLong(SpinHorseGoldenRotationLayer.RingSlot::orderKey));
      float scaled = formationProgress * (float)slots.size();

      for (int rank = 0; rank < slots.size(); rank++) {
         float reveal = smoothStep(Mth.clamp(scaled - (float)rank, 0.0F, 1.0F));
         SpinHorseGoldenRotationLayer.RingSlot slot = slots.get(rank);
         if (slot.bodyRing()) {
            bodyRingReveal[slot.ringIndex()] = reveal;
         } else {
            legRingReveal[slot.partIndex()][slot.ringIndex()] = reveal;
         }
      }

      for (int legIndex = 0; legIndex < legs.length; legIndex++) {
         ModelPart leg = legs[legIndex];
         if (leg != null && leg.visible) {
            renderLegRings(poseStack, consumer, leg, horseUuid, legIndex, legRingCounts[legIndex], legRingReveal[legIndex], age);
         }
      }

      renderBodyRings(poseStack, consumer, body, horseUuid, bodyRingReveal, age);
   }

   private static void renderLegRings(
      PoseStack poseStack, VertexConsumer consumer, ModelPart leg, UUID uuid, int legIndex, int ringCount, float[] ringReveal, float age
   ) {
      int channel = 16640 + legIndex * 32;
      float radiusScale = 0.91F + random01(uuid, channel + 1) * 0.2F;
      float speed = 0.395F + random01(uuid, channel + 2) * 0.165F;
      if ((legIndex & 1) != 0) {
         speed = -speed;
      }

      float basePhase = random01(uuid, channel + 4) * 6.2831855F;
      poseStack.pushPose();
      leg.translateAndRotate(poseStack);
      Matrix4f pose = poseStack.last().pose();

      for (int ringIndex = 0; ringIndex < ringCount; ringIndex++) {
         float reveal = ringIndex < ringReveal.length ? Mth.clamp(ringReveal[ringIndex], 0.0F, 1.0F) : 0.0F;
         if (!(reveal <= 0.001F)) {
            int ringChannel = channel + 64 + ringIndex * 11;
            float spacingT = ((float)ringIndex + 0.5F) / Math.max(1.0F, (float)ringCount);
            float yPixels = Mth.lerp(spacingT, 2.7F, 10.2F) + (random01(uuid, ringChannel) - 0.5F) * 0.65F;
            float ringScale = 0.94F + random01(uuid, ringChannel + 1) * 0.12F;
            float tiltX = -0.18F + random01(uuid, ringChannel + 2) * 0.36F;
            float tiltZ = -0.16F + random01(uuid, ringChannel + 3) * 0.32F;
            float wobble = 0.018F + random01(uuid, ringChannel + 4) * 0.012F;
            float ringPhase = basePhase + random01(uuid, ringChannel + 5) * 6.2831855F;
            float ringSpeed = speed * (0.91F + random01(uuid, ringChannel + 6) * 0.18F);
            renderClosedWobblingRing(
               pose,
               consumer,
               new Vec3(0.0, (double)yPixels / 16.0, 0.0),
               0.209375F * radiusScale * ringScale,
               0.1925F * radiusScale * ringScale,
               tiltX,
               tiltZ,
               wobble,
               ringPhase,
               ringSpeed,
               reveal,
               age
            );
         }
      }

      poseStack.popPose();
   }

   private static void renderBodyRings(PoseStack poseStack, VertexConsumer consumer, ModelPart body, UUID uuid, float[] ringReveal, float age) {
      int channel = 20736;
      poseStack.pushPose();
      body.translateAndRotate(poseStack);
      Matrix4f pose = poseStack.last().pose();

      for (int ringIndex = 0; ringIndex < 2; ringIndex++) {
         float reveal = ringIndex < ringReveal.length ? Mth.clamp(ringReveal[ringIndex], 0.0F, 1.0F) : 0.0F;
         if (!(reveal <= 0.001F)) {
            int ringChannel = channel + ringIndex * 13;
            float centerYPixels = ringIndex == 0 ? -4.7F : -0.6F;
            float speed = (ringIndex == 0 ? 0.285F : -0.315F) * (0.92F + random01(uuid, ringChannel) * 0.2F);
            float phase = random01(uuid, ringChannel + 1) * 6.2831855F;
            float tiltX = ringIndex == 0 ? 0.14F : -0.11F;
            float tiltZ = -0.17F + random01(uuid, ringChannel + 3) * 0.34F;
            float wobble = 0.024F + random01(uuid, ringChannel + 4) * 0.014F;
            renderClosedWobblingRing(
               pose, consumer, new Vec3(0.0, (double)centerYPixels / 16.0, -0.4375), 0.453125F, 0.8625F, tiltX, tiltZ, wobble, phase, speed, reveal, age
            );
         }
      }

      poseStack.popPose();
   }

   private static void renderFrontLegToNeckFrames(PoseStack poseStack, VertexConsumer consumer, ModelPart body, float progress) {
      poseStack.pushPose();
      body.translateAndRotate(poseStack);
      Matrix4f pose = poseStack.last().pose();
      float width = 0.875F;
      float height = (float)((double)width * PHI);
      Vec3 forwardAxis = new Vec3(0.0, 0.0, 1.0);
      Vec3 upwardAxis = new Vec3(0.0, -1.0, 0.0);
      double sideOffset = 0.390625;
      Vec3 baseCenter = new Vec3(0.0, 0.0625, -0.6875);
      renderGoldenFrame(pose, consumer, baseCenter.add(sideOffset, 0.0, 0.0), forwardAxis, upwardAxis, width, height, progress, 0.98F);
      renderGoldenFrame(pose, consumer, baseCenter.add(-sideOffset, 0.0, 0.0), forwardAxis, upwardAxis, width, height, progress, 0.98F);
      poseStack.popPose();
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
      int fullSegments = 72;
      float clampedReveal = Mth.clamp(reveal, 0.0F, 1.0F);
      boolean closed = clampedReveal >= 0.999F;
      float spin = seedPhase + age * speed;
      float lurchClock = age * (0.105F + Math.abs(speed) * 0.42F) + seedPhase;
      float lurchX = tiltX
         + Mth.sin(lurchClock * 1.11F + seedPhase * 0.31F) * (0.105F + wobble * 1.45F)
         + Mth.sin(lurchClock * 1.87F - seedPhase) * 0.022F;
      float lurchZ = tiltZ
         + Mth.cos(lurchClock * 0.93F - seedPhase * 0.27F) * (0.095F + wobble * 1.25F)
         + Mth.sin(lurchClock * 1.71F + seedPhase) * 0.019F;
      float planeYaw = Mth.sin(lurchClock * 0.69F + seedPhase * 0.46F) * 0.115F;
      Vec3 basisU = new Vec3((double)radiusX, 0.0, 0.0).yRot(planeYaw).xRot(lurchX).zRot(lurchZ);
      Vec3 basisV = new Vec3(0.0, 0.0, (double)radiusZ).yRot(planeYaw).xRot(lurchX).zRot(lurchZ);
      Vec3 planeNormal = safeNormalize(basisU.cross(basisV), new Vec3(0.0, -1.0, 0.0));
      Vec3 liveCenter = center.add(
         (double)(Mth.sin(lurchClock * 1.37F + seedPhase) * wobble * 0.54F),
         (double)(Mth.cos(lurchClock * 1.19F - seedPhase * 0.5F) * wobble * 0.34F),
         (double)(Mth.sin(lurchClock * 1.29F - seedPhase) * wobble * 0.46F)
      );
      float visibleFraction = closed ? 1.0F : clampedReveal;
      int segmentCount = closed ? 72 : Math.max(2, Mth.ceil(72.0F * visibleFraction));
      int pointCount = closed ? 72 : segmentCount + 1;
      List<Vec3> points = new ArrayList<>(pointCount);

      for (int pointIndex = 0; pointIndex < pointCount; pointIndex++) {
         float t = closed ? (float)pointIndex / 72.0F : (float)pointIndex / (float)Math.max(1, segmentCount);
         float angle = spin + 6.2831855F * visibleFraction * t;
         float cos = Mth.cos(angle);
         float sin = Mth.sin(angle);
         points.add(liveCenter.add(basisU.scale((double)cos)).add(basisV.scale((double)sin)));
      }

      float alpha = 0.84F + clampedReveal * 0.16F;
      drawGoldenRingPolyline(pose, consumer, points, planeNormal, closed, alpha);
   }

   private static void drawGoldenRingPolyline(Matrix4f pose, VertexConsumer consumer, List<Vec3> points, Vec3 planeNormal, boolean closed, float alpha) {
      if (points.size() >= 2) {
         drawPlanarPolylineRibbon(pose, consumer, points, planeNormal, closed, 0.0205F, 1.0F, 0.29F, 0.035F, alpha);
         drawPlanarPolylineRibbon(pose, consumer, points, planeNormal, closed, 0.0118F, 1.0F, 0.8F, 0.16F, alpha);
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

   private static void renderGoldenFrame(
      Matrix4f pose, VertexConsumer consumer, Vec3 center, Vec3 horizontal, Vec3 vertical, float width, float height, float progress, float alpha
   ) {
      Vec3 right = safeNormalize(horizontal, new Vec3(0.0, 0.0, 1.0));
      Vec3 up = safeNormalize(vertical, new Vec3(0.0, -1.0, 0.0));
      Vec3 normal = safeNormalize(right.cross(up), new Vec3(1.0, 0.0, 0.0));
      Vec3 topLeft = planePoint(center, right, up, (double)(-width) * 0.5, (double)height * 0.5);
      Vec3 topRight = planePoint(center, right, up, (double)width * 0.5, (double)height * 0.5);
      Vec3 bottomRight = planePoint(center, right, up, (double)width * 0.5, (double)(-height) * 0.5);
      Vec3 bottomLeft = planePoint(center, right, up, (double)(-width) * 0.5, (double)(-height) * 0.5);
      Vec3[] starts = new Vec3[]{topLeft, topRight, bottomRight, bottomLeft};
      Vec3[] ends = new Vec3[]{topRight, bottomRight, bottomLeft, topLeft};
      float scaled = Mth.clamp(progress, 0.0F, 1.0F) * 4.0F;

      for (int edge = 0; edge < 4; edge++) {
         float edgeProgress = Mth.clamp(scaled - (float)edge, 0.0F, 1.0F);
         if (!(edgeProgress <= 0.0F)) {
            drawGoldenFramePlanar(pose, consumer, starts[edge], starts[edge].lerp(ends[edge], (double)edgeProgress), normal, alpha);
         }
      }
   }

   private static Vec3 planePoint(Vec3 center, Vec3 horizontal, Vec3 vertical, double x, double y) {
      return center.add(horizontal.scale(x)).add(vertical.scale(y));
   }

   private static void drawGoldenFramePlanar(Matrix4f pose, VertexConsumer consumer, Vec3 start, Vec3 end, Vec3 normal, float alpha) {
      drawPlanarRibbon(pose, consumer, start, end, normal, 0.0225F, 1.0F, 0.29F, 0.035F, alpha);
      drawPlanarRibbon(pose, consumer, start, end, normal, 0.0132F, 1.0F, 0.8F, 0.16F, alpha);
   }

   private static void drawPlanarRibbon(
      Matrix4f pose, VertexConsumer consumer, Vec3 start, Vec3 end, Vec3 planeNormal, float halfWidth, float red, float green, float blue, float alpha
   ) {
      Vec3 tangent = end.subtract(start);
      if (!(tangent.lengthSqr() < 1.0E-9)) {
         tangent = tangent.normalize();
         Vec3 side = planeNormal.cross(tangent);
         if (!(side.lengthSqr() < 1.0E-9)) {
            side = side.normalize().scale((double)halfWidth);
            quadDoubleSided(pose, consumer, start.add(side), end.add(side), end.subtract(side), start.subtract(side), red, green, blue, alpha);
         }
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

   private static float stageProgress(int gauge, int start, int end) {
      if (end <= start) {
         return gauge >= end ? 1.0F : 0.0F;
      } else {
         return Mth.clamp((float)(gauge - start) / (float)(end - start), 0.0F, 1.0F);
      }
   }

   private static float smoothStep(float value) {
      float t = Mth.clamp(value, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }

   private static int randomInt(UUID uuid, int channel, int bound) {
      return Math.floorMod((int)randomLong(uuid, channel), Math.max(1, bound));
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

   private static record RingSlot(boolean bodyRing, int partIndex, int ringIndex, long orderKey) {
   }
}
