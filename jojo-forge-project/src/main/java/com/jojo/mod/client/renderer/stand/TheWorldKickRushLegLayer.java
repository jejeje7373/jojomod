package com.jojo.mod.client.renderer.stand;

import com.jojo.mod.stand.StandActionState;
import com.jojo.mod.stand.entity.TheWorldStandEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

public final class TheWorldKickRushLegLayer extends GeoRenderLayer<TheWorldStandEntity> {
   private static final String RIGHT_LEG = "right_leg";
   private static final String LEFT_LEG = "left_leg";
   private static final int KICK_LANE_COUNT = 7;
   private static final float DEG_TO_RAD = 0.017453292F;
   private static final float MIN_ALPHA = 0.8F;
   private static final float MAX_ALPHA = 0.97F;
   private static final float KICK_END_PHASE = 0.95F;
   private static final float FADE_OUT_START_EXTENSION = 0.76F;

   public TheWorldKickRushLegLayer(GeoRenderer<TheWorldStandEntity> renderer) {
      super(renderer);
   }

   public void render(
      PoseStack poseStack,
      TheWorldStandEntity stand,
      BakedGeoModel bakedModel,
      RenderType renderType,
      MultiBufferSource bufferSource,
      VertexConsumer buffer,
      float partialTick,
      int packedLight,
      int packedOverlay
   ) {
      if (!stand.isVisuallyHidden() && stand.getActionState() == StandActionState.KICK_RUSH) {
         GeoBone rightLeg = (GeoBone)bakedModel.getBone("right_leg").orElse(null);
         GeoBone leftLeg = (GeoBone)bakedModel.getBone("left_leg").orElse(null);
         if (rightLeg != null && leftLeg != null) {
            ResourceLocation texture = this.getTextureResource(stand);
            RenderType translucentType = RenderType.entityTranslucent(texture);
            VertexConsumer translucentBuffer = bufferSource.getBuffer(translucentType);
            List<TheWorldKickRushLegLayer.BoneVisibility> visibility = snapshotTopLevelVisibility(bakedModel);
            TheWorldKickRushLegLayer.BoneTransform rightSnapshot = TheWorldKickRushLegLayer.BoneTransform.capture(rightLeg);
            TheWorldKickRushLegLayer.BoneTransform leftSnapshot = TheWorldKickRushLegLayer.BoneTransform.capture(leftLeg);
            float age = (float)stand.getActionTick() + partialTick;

            try {
               hideAllTopLevelBones(bakedModel);

               for (int lane = 0; lane < 7; lane++) {
                  this.renderLane(
                     poseStack,
                     stand,
                     bakedModel,
                     translucentType,
                     bufferSource,
                     translucentBuffer,
                     partialTick,
                     packedLight,
                     packedOverlay,
                     rightLeg,
                     leftLeg,
                     rightSnapshot,
                     leftSnapshot,
                     age,
                     lane
                  );
               }
            } finally {
               rightSnapshot.restore(rightLeg);
               leftSnapshot.restore(leftLeg);
               restoreTopLevelVisibility(visibility);
            }
         }
      }
   }

   private void renderLane(
      PoseStack poseStack,
      TheWorldStandEntity stand,
      BakedGeoModel bakedModel,
      RenderType renderType,
      MultiBufferSource bufferSource,
      VertexConsumer buffer,
      float partialTick,
      int packedLight,
      int packedOverlay,
      GeoBone rightLeg,
      GeoBone leftLeg,
      TheWorldKickRushLegLayer.BoneTransform rightSnapshot,
      TheWorldKickRushLegLayer.BoneTransform leftSnapshot,
      float age,
      int lane
   ) {
      float speed = 2.65F + hash01(lane, 3) * 0.75F;
      float rawCycle = age / 20.0F * speed + (float)lane / 7.0F;
      int cycle = Mth.floor(rawCycle);
      float phase = rawCycle - (float)cycle;
      if (!(phase < 0.025F) && !(phase > 0.95F)) {
         boolean useRight = hash01(lane, cycle * 19 + 7) >= 0.5F;
         GeoBone leg = useRight ? rightLeg : leftLeg;
         GeoBone otherLeg = useRight ? leftLeg : rightLeg;
         TheWorldKickRushLegLayer.BoneTransform legBase = useRight ? rightSnapshot : leftSnapshot;
         TheWorldKickRushLegLayer.BoneTransform otherBase = useRight ? leftSnapshot : rightSnapshot;
         otherBase.restore(otherLeg);
         otherLeg.setHidden(true);
         otherLeg.setChildrenHidden(true);
         legBase.restore(leg);
         leg.setHidden(false);
         leg.setChildrenHidden(false);
         float extension = kickExtension(phase);
         float laneRatio = (float)lane / 6.0F;
         float endX = Mth.lerp(laneRatio, -6.5F, 6.5F) + Mth.lerp(hash01(lane, cycle * 31 + 11), -1.25F, 1.25F);
         float endY = Mth.lerp(hash01(lane, cycle * 37 + 13), -9.8F, -5.8F);
         float startX = endX * 0.2F + (useRight ? -0.85F : 0.85F);
         float startY = Mth.lerp(hash01(lane, cycle * 41 + 17), 6.8F, 10.5F);
         float startZ = -1.2F;
         float reach = Mth.lerp(hash01(lane, cycle * 43 + 19), 19.0F, 27.0F);
         float endZ = startZ - reach;
         float side = Math.abs(endX) < 0.15F ? (useRight ? -1.0F : 1.0F) : (float)Mth.sign((double)endX);
         float curve = Mth.lerp(hash01(lane, cycle * 47 + 23), 1.6F, 4.4F) * side;
         float verticalBow = Mth.lerp(hash01(lane, cycle * 53 + 29), -1.0F, 2.3F);
         TheWorldKickRushLegLayer.Vec3f p0 = new TheWorldKickRushLegLayer.Vec3f(startX, startY, startZ);
         TheWorldKickRushLegLayer.Vec3f p1 = new TheWorldKickRushLegLayer.Vec3f(startX + curve, startY - 3.2F - verticalBow, startZ - reach * 0.24F);
         TheWorldKickRushLegLayer.Vec3f p2 = new TheWorldKickRushLegLayer.Vec3f(endX + curve * 0.45F, endY + 4.5F - verticalBow, startZ - reach * 0.72F);
         TheWorldKickRushLegLayer.Vec3f p3 = new TheWorldKickRushLegLayer.Vec3f(endX, endY, endZ);
         TheWorldKickRushLegLayer.Vec3f position = cubicBezier(p0, p1, p2, p3, extension);
         TheWorldKickRushLegLayer.Vec3f tangent = cubicBezierTangent(p0, p1, p2, p3, extension).normalized();
         leg.setPosX(position.x);
         leg.setPosY(position.y);
         leg.setPosZ(position.z);
         float horizontalLength = Mth.sqrt(tangent.x * tangent.x + tangent.z * tangent.z);
         float pathPitch = (float)Math.atan2((double)horizontalLength, (double)(-tangent.y));
         float pathYaw = (float)Math.atan2((double)(-tangent.x), (double)(-tangent.z));
         float roll = Mth.lerp(hash01(lane, cycle * 59 + 31), -9.0F, 9.0F) + side * 7.0F * bell(phase, 0.57F, 0.24F);
         leg.setRotX(pathPitch);
         leg.setRotY(pathYaw);
         leg.setRotZ(roll * 0.017453292F);
         float impactScale = 1.0F + 0.07F * bell(phase, 0.62F, 0.18F);
         leg.setScaleX(impactScale);
         leg.setScaleY(impactScale);
         leg.setScaleZ(impactScale);
         float entryAlpha = smoothStep(0.025F, 0.1F, phase);
         float fadeAlpha = 1.0F - smoothStep(0.76F, 1.0F, extension);
         float alpha = Mth.lerp(hash01(lane, cycle * 61 + 37), 0.8F, 0.97F) * entryAlpha * fadeAlpha;
         this.getRenderer()
            .reRender(bakedModel, poseStack, bufferSource, stand, renderType, buffer, partialTick, packedLight, packedOverlay, 1.0F, 1.0F, 1.0F, alpha);
      }
   }

   private static float kickExtension(float phase) {
      float travel = smoothStep(0.025F, 0.95F, phase);
      return 1.0F - (1.0F - travel) * (1.0F - travel);
   }

   private static TheWorldKickRushLegLayer.Vec3f cubicBezier(
      TheWorldKickRushLegLayer.Vec3f p0, TheWorldKickRushLegLayer.Vec3f p1, TheWorldKickRushLegLayer.Vec3f p2, TheWorldKickRushLegLayer.Vec3f p3, float t
   ) {
      float oneMinusT = 1.0F - t;
      float oneMinusTSquared = oneMinusT * oneMinusT;
      float tSquared = t * t;
      float a = oneMinusTSquared * oneMinusT;
      float b = 3.0F * oneMinusTSquared * t;
      float c = 3.0F * oneMinusT * tSquared;
      float d = tSquared * t;
      return new TheWorldKickRushLegLayer.Vec3f(
         p0.x * a + p1.x * b + p2.x * c + p3.x * d, p0.y * a + p1.y * b + p2.y * c + p3.y * d, p0.z * a + p1.z * b + p2.z * c + p3.z * d
      );
   }

   private static TheWorldKickRushLegLayer.Vec3f cubicBezierTangent(
      TheWorldKickRushLegLayer.Vec3f p0, TheWorldKickRushLegLayer.Vec3f p1, TheWorldKickRushLegLayer.Vec3f p2, TheWorldKickRushLegLayer.Vec3f p3, float t
   ) {
      float oneMinusT = 1.0F - t;
      float a = 3.0F * oneMinusT * oneMinusT;
      float b = 6.0F * oneMinusT * t;
      float c = 3.0F * t * t;
      return new TheWorldKickRushLegLayer.Vec3f(
         (p1.x - p0.x) * a + (p2.x - p1.x) * b + (p3.x - p2.x) * c,
         (p1.y - p0.y) * a + (p2.y - p1.y) * b + (p3.y - p2.y) * c,
         (p1.z - p0.z) * a + (p2.z - p1.z) * b + (p3.z - p2.z) * c
      );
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
      int value = lane * 521288629 ^ salt * 1821285621 ^ 1284865837;
      value ^= value >>> 16;
      value *= 2146121005;
      value ^= value >>> 15;
      value *= -2073254261;
      value ^= value >>> 16;
      return (float)(value & 16777215) / 1.6777215E7F;
   }

   private static List<TheWorldKickRushLegLayer.BoneVisibility> snapshotTopLevelVisibility(BakedGeoModel model) {
      List<TheWorldKickRushLegLayer.BoneVisibility> states = new ArrayList<>(model.topLevelBones().size());

      for (GeoBone bone : model.topLevelBones()) {
         states.add(new TheWorldKickRushLegLayer.BoneVisibility(bone, bone.isHidden(), bone.isHidingChildren()));
      }

      return states;
   }

   private static void hideAllTopLevelBones(BakedGeoModel model) {
      for (GeoBone bone : model.topLevelBones()) {
         bone.setHidden(true);
         bone.setChildrenHidden(true);
      }
   }

   private static void restoreTopLevelVisibility(List<TheWorldKickRushLegLayer.BoneVisibility> states) {
      for (TheWorldKickRushLegLayer.BoneVisibility state : states) {
         state.bone.setHidden(state.hidden);
         state.bone.setChildrenHidden(state.childrenHidden);
      }
   }

   private static record BoneTransform(
      float posX, float posY, float posZ, float rotX, float rotY, float rotZ, float scaleX, float scaleY, float scaleZ, boolean hidden, boolean childrenHidden
   ) {
      private static TheWorldKickRushLegLayer.BoneTransform capture(GeoBone bone) {
         return new TheWorldKickRushLegLayer.BoneTransform(
            bone.getPosX(),
            bone.getPosY(),
            bone.getPosZ(),
            bone.getRotX(),
            bone.getRotY(),
            bone.getRotZ(),
            bone.getScaleX(),
            bone.getScaleY(),
            bone.getScaleZ(),
            bone.isHidden(),
            bone.isHidingChildren()
         );
      }

      private void restore(GeoBone bone) {
         bone.setPosX(this.posX);
         bone.setPosY(this.posY);
         bone.setPosZ(this.posZ);
         bone.setRotX(this.rotX);
         bone.setRotY(this.rotY);
         bone.setRotZ(this.rotZ);
         bone.setScaleX(this.scaleX);
         bone.setScaleY(this.scaleY);
         bone.setScaleZ(this.scaleZ);
         bone.setHidden(this.hidden);
         bone.setChildrenHidden(this.childrenHidden);
      }
   }

   private static record BoneVisibility(GeoBone bone, boolean hidden, boolean childrenHidden) {
   }

   private static record Vec3f(float x, float y, float z) {
      private TheWorldKickRushLegLayer.Vec3f normalized() {
         float length = Mth.sqrt(this.x * this.x + this.y * this.y + this.z * this.z);
         return length < 1.0E-5F
            ? new TheWorldKickRushLegLayer.Vec3f(0.0F, 1.0F, -1.0F).normalizedUnsafe()
            : new TheWorldKickRushLegLayer.Vec3f(this.x / length, this.y / length, this.z / length);
      }

      private TheWorldKickRushLegLayer.Vec3f normalizedUnsafe() {
         float length = Mth.sqrt(this.x * this.x + this.y * this.y + this.z * this.z);
         return new TheWorldKickRushLegLayer.Vec3f(this.x / length, this.y / length, this.z / length);
      }
   }
}
