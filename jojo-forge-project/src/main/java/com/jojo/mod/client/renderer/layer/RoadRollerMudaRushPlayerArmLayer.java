package com.jojo.mod.client.renderer.layer;

import com.jojo.mod.client.event.RoadRollerClientMovement;
import com.jojo.mod.entity.RoadRollerEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

public final class RoadRollerMudaRushPlayerArmLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
   private static final int ARM_COUNT = 24;
   private static final float SPEED_MIN = 7.2F;
   private static final float SPEED_MAX = 9.6F;
   private static final float START_X_SPREAD = 8.75F;
   private static final float START_Y_TOP = -11.0F;
   private static final float START_Y_BOTTOM = -4.0F;
   private static final float START_Z_MIN = -5.0F;
   private static final float START_Z_MAX = 3.5F;
   private static final float DOWNWARD_TRAVEL_MIN = 18.0F;
   private static final float DOWNWARD_TRAVEL_MAX = 25.0F;
   private static final float END_X_CONVERGENCE = 0.48F;
   private static final float END_Z_CONVERGENCE = 0.5F;
   private static final float END_X_JITTER = 2.15F;
   private static final float END_Z_JITTER = 1.85F;
   private static final float CURVE_X_MIN = -2.8F;
   private static final float CURVE_X_MAX = 2.8F;
   private static final float CURVE_Z_MIN = -2.2F;
   private static final float CURVE_Z_MAX = 2.2F;
   private static final float ROLL_JITTER_DEG = 16.0F;
   private static final float IMPACT_ROLL_DEG = 7.0F;
   private static final float PUNCH_START_PHASE = 0.012F;
   private static final float PUNCH_END_PHASE = 0.972F;
   private static final float ENTRY_FADE_END_PHASE = 0.05F;
   private static final float FADE_OUT_START_EXTENSION = 0.78F;
   private static final float MIN_ALPHA = 0.34F;
   private static final float MAX_ALPHA = 0.62F;

   public RoadRollerMudaRushPlayerArmLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
      super(parent);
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
      float sequenceAge = getRoadRollerSequenceAge(player, partialTick);
      if (isMudaRushAge(sequenceAge)) {
         PlayerModel<AbstractClientPlayer> model = (PlayerModel<AbstractClientPlayer>)this.getParentModel();
         ModelPart rightArm = model.rightArm;
         ModelPart leftArm = model.leftArm;
         ModelPart rightSleeve = model.rightSleeve;
         ModelPart leftSleeve = model.leftSleeve;
         RoadRollerMudaRushPlayerArmLayer.PartTransform rightArmSnapshot = RoadRollerMudaRushPlayerArmLayer.PartTransform.capture(rightArm);
         RoadRollerMudaRushPlayerArmLayer.PartTransform leftArmSnapshot = RoadRollerMudaRushPlayerArmLayer.PartTransform.capture(leftArm);
         RoadRollerMudaRushPlayerArmLayer.PartTransform rightSleeveSnapshot = RoadRollerMudaRushPlayerArmLayer.PartTransform.capture(rightSleeve);
         RoadRollerMudaRushPlayerArmLayer.PartTransform leftSleeveSnapshot = RoadRollerMudaRushPlayerArmLayer.PartTransform.capture(leftSleeve);
         ResourceLocation texture = player.getSkinTextureLocation();
         RenderType renderType = RenderType.entityTranslucent(texture);
         VertexConsumer vertexConsumer = bufferSource.getBuffer(renderType);
         float rushAge = sequenceAge - 260.0F;

         try {
            for (int lane = 0; lane < 24; lane++) {
               renderLane(
                  poseStack,
                  vertexConsumer,
                  packedLight,
                  rightArm,
                  leftArm,
                  rightSleeve,
                  leftSleeve,
                  rightArmSnapshot,
                  leftArmSnapshot,
                  rightSleeveSnapshot,
                  leftSleeveSnapshot,
                  rushAge,
                  lane
               );
            }
         } finally {
            rightArmSnapshot.restore(rightArm);
            leftArmSnapshot.restore(leftArm);
            rightSleeveSnapshot.restore(rightSleeve);
            leftSleeveSnapshot.restore(leftSleeve);
         }
      }
   }

   private static void renderLane(
      PoseStack poseStack,
      VertexConsumer vertexConsumer,
      int packedLight,
      ModelPart rightArm,
      ModelPart leftArm,
      ModelPart rightSleeve,
      ModelPart leftSleeve,
      RoadRollerMudaRushPlayerArmLayer.PartTransform rightArmSnapshot,
      RoadRollerMudaRushPlayerArmLayer.PartTransform leftArmSnapshot,
      RoadRollerMudaRushPlayerArmLayer.PartTransform rightSleeveSnapshot,
      RoadRollerMudaRushPlayerArmLayer.PartTransform leftSleeveSnapshot,
      float age,
      int lane
   ) {
      float speed = Mth.lerp(hash01(lane, 0), 7.2F, 9.6F);
      float rawCycle = age / 20.0F * speed + (float)lane / 24.0F;
      int cycle = Mth.floor(rawCycle);
      float phase = rawCycle - (float)cycle;
      if (!(phase < 0.012F) && !(phase > 0.972F)) {
         boolean useRight = hash01(lane, cycle * 17 + 3) > 0.5F;
         ModelPart arm = useRight ? rightArm : leftArm;
         ModelPart otherArm = useRight ? leftArm : rightArm;
         ModelPart sleeve = useRight ? rightSleeve : leftSleeve;
         ModelPart otherSleeve = useRight ? leftSleeve : rightSleeve;
         RoadRollerMudaRushPlayerArmLayer.PartTransform armBase = useRight ? rightArmSnapshot : leftArmSnapshot;
         RoadRollerMudaRushPlayerArmLayer.PartTransform otherArmBase = useRight ? leftArmSnapshot : rightArmSnapshot;
         RoadRollerMudaRushPlayerArmLayer.PartTransform sleeveBase = useRight ? rightSleeveSnapshot : leftSleeveSnapshot;
         RoadRollerMudaRushPlayerArmLayer.PartTransform otherSleeveBase = useRight ? leftSleeveSnapshot : rightSleeveSnapshot;
         otherArmBase.restore(otherArm);
         otherSleeveBase.restore(otherSleeve);
         otherArm.visible = false;
         otherSleeve.visible = false;
         armBase.restore(arm);
         sleeveBase.restore(sleeve);
         arm.visible = true;
         sleeve.visible = true;
         float extension = punchExtension(phase);
         int bandCount = Math.max(2, 24);
         int bandIndex = Math.floorMod(lane * 7 + cycle * 3, bandCount);
         float band = (float)bandIndex / (float)(bandCount - 1);
         float startX = Mth.lerp(band, -8.75F, 8.75F) + Mth.lerp(hash01(lane, cycle * 31 + 5), -1.25F, 1.25F);
         float startY = Mth.lerp(hash01(lane, cycle * 43 + 7), -11.0F, -4.0F);
         float startZ = Mth.lerp(hash01(lane, cycle * 47 + 11), -5.0F, 3.5F);
         float downwardTravel = Mth.lerp(hash01(lane, cycle * 53 + 13), 18.0F, 25.0F);
         float endX = startX * 0.48F + Mth.lerp(hash01(lane, cycle * 59 + 17), -2.15F, 2.15F);
         float endY = startY + downwardTravel;
         float endZ = startZ * 0.5F + Mth.lerp(hash01(lane, cycle * 61 + 19), -1.85F, 1.85F);
         float curveX = Mth.lerp(hash01(lane, cycle * 71 + 23), -2.8F, 2.8F);
         float curveZ = Mth.lerp(hash01(lane, cycle * 73 + 29), -2.2F, 2.2F);
         RoadRollerMudaRushPlayerArmLayer.Vec3f p0 = new RoadRollerMudaRushPlayerArmLayer.Vec3f(startX, startY, startZ);
         RoadRollerMudaRushPlayerArmLayer.Vec3f p1 = new RoadRollerMudaRushPlayerArmLayer.Vec3f(
            startX + curveX, startY + downwardTravel * 0.28F, startZ + curveZ
         );
         RoadRollerMudaRushPlayerArmLayer.Vec3f p2 = new RoadRollerMudaRushPlayerArmLayer.Vec3f(
            endX - curveX * 0.35F, startY + downwardTravel * 0.74F, endZ - curveZ * 0.35F
         );
         RoadRollerMudaRushPlayerArmLayer.Vec3f p3 = new RoadRollerMudaRushPlayerArmLayer.Vec3f(endX, endY, endZ);
         RoadRollerMudaRushPlayerArmLayer.Vec3f position = cubicBezier(p0, p1, p2, p3, extension);
         RoadRollerMudaRushPlayerArmLayer.Vec3f tangent = cubicBezierTangent(p0, p1, p2, p3, extension).normalized();
         arm.x = armBase.x + position.x + 0.0F;
         arm.y = armBase.y + position.y + 0.0F;
         arm.z = armBase.z + position.z + 0.0F;
         float horizontalLength = Mth.sqrt(tangent.x * tangent.x + tangent.z * tangent.z);
         float curvePitch = -((float)Math.atan2((double)horizontalLength, (double)tangent.y));
         float curveYaw = horizontalLength < 1.0E-5F ? 0.0F : (float)Math.atan2((double)(-tangent.x), (double)(-tangent.z));
         float rollJitter = Mth.lerp(hash01(lane, cycle * 109 + 31), -16.0F, 16.0F);
         float impactRoll = Mth.lerp(hash01(lane, cycle * 127 + 37), -7.0F, 7.0F) * bell(phase, 0.7F, 0.2F);
         arm.xRot = curvePitch;
         arm.yRot = curveYaw;
         arm.zRot = (rollJitter + impactRoll) * 0.017453292F;
         copyPose(arm, sleeve);
         float entryAlpha = smoothStep(0.012F, 0.05F, phase);
         float fadeOutAlpha = 1.0F - smoothStep(0.78F, 1.0F, extension);
         float alpha = Mth.lerp(hash01(lane, cycle * 149 + 41), 0.34F, 0.62F) * entryAlpha * fadeOutAlpha;
         arm.render(poseStack, vertexConsumer, packedLight, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, alpha);
         sleeve.render(poseStack, vertexConsumer, packedLight, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, alpha);
      }
   }

   public static float getRoadRollerSequenceAge(AbstractClientPlayer player, float partialTick) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level != null && player != null) {
         RoadRollerEntity best = null;

         for (Entity entity : minecraft.level.entitiesForRendering()) {
            if (entity instanceof RoadRollerEntity) {
               RoadRollerEntity roadRoller = (RoadRollerEntity)entity;
               if (roadRoller.isSequenceActive()
                  && roadRoller.isOwnedBy(player.getUUID())
                  && (best == null || roadRoller.getSequenceAge() > best.getSequenceAge())) {
                  best = roadRoller;
               }
            }
         }

         if (best == null) {
            return -1.0F;
         } else {
            RoadRollerClientMovement.VisualFrame frame = RoadRollerClientMovement.getVisualFrame(best, partialTick);
            return frame == null ? -1.0F : frame.age();
         }
      } else {
         return -1.0F;
      }
   }

   public static boolean isMudaRushAge(float age) {
      return age >= 260.0F && age < 310.0F;
   }

   private static void copyPose(ModelPart source, ModelPart destination) {
      destination.x = source.x;
      destination.y = source.y;
      destination.z = source.z;
      destination.xRot = source.xRot;
      destination.yRot = source.yRot;
      destination.zRot = source.zRot;
      destination.visible = source.visible;
   }

   private static RoadRollerMudaRushPlayerArmLayer.Vec3f cubicBezier(
      RoadRollerMudaRushPlayerArmLayer.Vec3f p0,
      RoadRollerMudaRushPlayerArmLayer.Vec3f p1,
      RoadRollerMudaRushPlayerArmLayer.Vec3f p2,
      RoadRollerMudaRushPlayerArmLayer.Vec3f p3,
      float t
   ) {
      float oneMinusT = 1.0F - t;
      float oneMinusTSquared = oneMinusT * oneMinusT;
      float tSquared = t * t;
      float a = oneMinusTSquared * oneMinusT;
      float b = 3.0F * oneMinusTSquared * t;
      float c = 3.0F * oneMinusT * tSquared;
      float d = tSquared * t;
      return new RoadRollerMudaRushPlayerArmLayer.Vec3f(
         p0.x * a + p1.x * b + p2.x * c + p3.x * d, p0.y * a + p1.y * b + p2.y * c + p3.y * d, p0.z * a + p1.z * b + p2.z * c + p3.z * d
      );
   }

   private static RoadRollerMudaRushPlayerArmLayer.Vec3f cubicBezierTangent(
      RoadRollerMudaRushPlayerArmLayer.Vec3f p0,
      RoadRollerMudaRushPlayerArmLayer.Vec3f p1,
      RoadRollerMudaRushPlayerArmLayer.Vec3f p2,
      RoadRollerMudaRushPlayerArmLayer.Vec3f p3,
      float t
   ) {
      float oneMinusT = 1.0F - t;
      float a = 3.0F * oneMinusT * oneMinusT;
      float b = 6.0F * oneMinusT * t;
      float c = 3.0F * t * t;
      return new RoadRollerMudaRushPlayerArmLayer.Vec3f(
         (p1.x - p0.x) * a + (p2.x - p1.x) * b + (p3.x - p2.x) * c,
         (p1.y - p0.y) * a + (p2.y - p1.y) * b + (p3.y - p2.y) * c,
         (p1.z - p0.z) * a + (p2.z - p1.z) * b + (p3.z - p2.z) * c
      );
   }

   private static float punchExtension(float phase) {
      float travel = smoothStep(0.012F, 0.972F, phase);
      float remain = 1.0F - travel;
      return 1.0F - remain * remain * remain;
   }

   private static float smoothStep(float edge0, float edge1, float value) {
      if (edge0 == edge1) {
         return value < edge0 ? 0.0F : 1.0F;
      } else {
         float t = Mth.clamp((value - edge0) / (edge1 - edge0), 0.0F, 1.0F);
         return t * t * (3.0F - 2.0F * t);
      }
   }

   private static float bell(float value, float center, float radius) {
      float normalized = Mth.clamp(1.0F - Math.abs(value - center) / radius, 0.0F, 1.0F);
      return normalized * normalized * (3.0F - 2.0F * normalized);
   }

   private static float hash01(int lane, int salt) {
      int value = lane * 521288629 ^ salt * 1821285621 ^ -1640531527;
      value ^= value >>> 16;
      value *= 2146121005;
      value ^= value >>> 15;
      value *= -2073254261;
      value ^= value >>> 16;
      return (float)(value & 16777215) / 1.6777215E7F;
   }

   private static record PartTransform(float x, float y, float z, float xRot, float yRot, float zRot, boolean visible) {
      private static RoadRollerMudaRushPlayerArmLayer.PartTransform capture(ModelPart part) {
         return new RoadRollerMudaRushPlayerArmLayer.PartTransform(
            part.x, part.y, part.z, part.xRot, part.yRot, part.zRot, part.visible
         );
      }

      private void restore(ModelPart part) {
         part.x = this.x;
         part.y = this.y;
         part.z = this.z;
         part.xRot = this.xRot;
         part.yRot = this.yRot;
         part.zRot = this.zRot;
         part.visible = this.visible;
      }
   }

   private static record Vec3f(float x, float y, float z) {
      private RoadRollerMudaRushPlayerArmLayer.Vec3f normalized() {
         float length = Mth.sqrt(this.x * this.x + this.y * this.y + this.z * this.z);
         return length < 1.0E-5F
            ? new RoadRollerMudaRushPlayerArmLayer.Vec3f(0.0F, 1.0F, 0.0F)
            : new RoadRollerMudaRushPlayerArmLayer.Vec3f(this.x / length, this.y / length, this.z / length);
      }
   }
}
