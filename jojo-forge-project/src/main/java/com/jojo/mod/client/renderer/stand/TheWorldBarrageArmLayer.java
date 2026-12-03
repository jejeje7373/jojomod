package com.jojo.mod.client.renderer.stand;

import com.jojo.mod.client.effect.TuskAct4VHitClientState;
import com.jojo.mod.stand.StandActionState;
import com.jojo.mod.stand.entity.AbstractStandEntity;
import com.jojo.mod.stand.entity.TuskStandEntity;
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

public final class TheWorldBarrageArmLayer<T extends AbstractStandEntity> extends GeoRenderLayer<T> {
   private static final String RIGHT_ARM = "right_arm";
   private static final String LEFT_ARM = "left_arm";
   private static final String TUSK_RIGHT_FOREARM = "downright_arm";
   private static final String TUSK_LEFT_FOREARM = "downleft_arm";
   private static final int THE_WORLD_PUNCH_LANE_COUNT = 8;
   private static final int TUSK_ACT4_PUNCH_LANE_COUNT = 7;
   private static final float DEG_TO_RAD = 0.017453292F;
   private static final float TUSK_ACT4_MAX_DIAGONAL_ANGLE = 1.2217305F;
   private static final float THE_WORLD_MIN_ALPHA = 0.34F;
   private static final float THE_WORLD_MAX_ALPHA = 0.58F;
   private static final float TUSK_ACT4_MIN_ALPHA = 0.52F;
   private static final float TUSK_ACT4_MAX_ALPHA = 0.76F;
   private static final float FADE_OUT_START_EXTENSION = 0.8F;
   private static final float PUNCH_END_PHASE = 0.94F;
   private static final float TUSK_ACT4_PUNCH_END_PHASE = 0.985F;
   private static final float EXTRA_FORWARD_UNITS = 8.0F;

   public TheWorldBarrageArmLayer(GeoRenderer<T> renderer) {
      super(renderer);
   }

   public void render(
      PoseStack poseStack,
      T stand,
      BakedGeoModel bakedModel,
      RenderType renderType,
      MultiBufferSource bufferSource,
      VertexConsumer buffer,
      float partialTick,
      int packedLight,
      int packedOverlay
   ) {
      if (!(stand instanceof TuskStandEntity) || stand.getActionState() != StandActionState.TUSK_ACT4_V_BARRAGE) {
         boolean act4VCinematicAfterimages = stand.getActionState() == StandActionState.TUSK_ACT4_V_BARRAGE
            && TuskAct4VHitClientState.isArmAfterimageActive(stand);
         if (!stand.isVisuallyHidden()
            && (stand.getActionState() == StandActionState.PUNCH_RUSH || stand.getActionState() == StandActionState.BARRAGE || act4VCinematicAfterimages)) {
            boolean var10000;
            label192: {
               if (stand instanceof TuskStandEntity tusk && tusk.getAct() == 4) {
                  var10000 = true;
                  break label192;
               }

               var10000 = false;
            }

            boolean tuskAct4 = var10000;
            if (!(stand instanceof TuskStandEntity) || tuskAct4) {
               GeoBone rightArm = (GeoBone)bakedModel.getBone("right_arm").orElse(null);
               GeoBone leftArm = (GeoBone)bakedModel.getBone("left_arm").orElse(null);
               GeoBone rightForearm = tuskAct4 ? (GeoBone)bakedModel.getBone("downright_arm").orElse(null) : null;
               GeoBone leftForearm = tuskAct4 ? (GeoBone)bakedModel.getBone("downleft_arm").orElse(null) : null;
               if (rightArm != null && leftArm != null) {
                  if (!tuskAct4 || rightForearm != null && leftForearm != null) {
                     ResourceLocation texture = this.getTextureResource(stand);
                     RenderType barrageType = RenderType.entityTranslucent(texture);
                     VertexConsumer barrageBuffer = bufferSource.getBuffer(barrageType);
                     List<GeoBone> allBones = collectAllBones(bakedModel);
                     List<TheWorldBarrageArmLayer.BoneVisibility> visibility = snapshotVisibility(allBones);
                     TheWorldBarrageArmLayer.BoneTransform rightSnapshot = TheWorldBarrageArmLayer.BoneTransform.capture(rightArm);
                     TheWorldBarrageArmLayer.BoneTransform leftSnapshot = TheWorldBarrageArmLayer.BoneTransform.capture(leftArm);
                     TheWorldBarrageArmLayer.BoneTransform rightForearmSnapshot = rightForearm == null
                        ? null
                        : TheWorldBarrageArmLayer.BoneTransform.capture(rightForearm);
                     TheWorldBarrageArmLayer.BoneTransform leftForearmSnapshot = leftForearm == null
                        ? null
                        : TheWorldBarrageArmLayer.BoneTransform.capture(leftForearm);
                     float age = tuskAct4 ? (float)stand.tickCount + partialTick : (float)stand.getActionTick() + partialTick;

                     try {
                        isolateBoneGeometry(allBones);
                        int laneCount = tuskAct4 ? 7 : 8;

                        for (int lane = 0; lane < laneCount; lane++) {
                           this.renderLane(
                              poseStack,
                              stand,
                              bakedModel,
                              barrageType,
                              bufferSource,
                              barrageBuffer,
                              partialTick,
                              packedLight,
                              packedOverlay,
                              rightArm,
                              leftArm,
                              rightSnapshot,
                              leftSnapshot,
                              rightForearm,
                              leftForearm,
                              rightForearmSnapshot,
                              leftForearmSnapshot,
                              age,
                              lane,
                              laneCount,
                              tuskAct4,
                              0.0F
                           );
                           if (tuskAct4) {
                              this.renderLane(
                                 poseStack,
                                 stand,
                                 bakedModel,
                                 barrageType,
                                 bufferSource,
                                 barrageBuffer,
                                 partialTick,
                                 packedLight,
                                 packedOverlay,
                                 rightArm,
                                 leftArm,
                                 rightSnapshot,
                                 leftSnapshot,
                                 rightForearm,
                                 leftForearm,
                                 rightForearmSnapshot,
                                 leftForearmSnapshot,
                                 age,
                                 lane,
                                 laneCount,
                                 true,
                                 0.5F
                              );
                           }
                        }
                     } finally {
                        rightSnapshot.restore(rightArm);
                        leftSnapshot.restore(leftArm);
                        if (rightForearmSnapshot != null) {
                           rightForearmSnapshot.restore(rightForearm);
                        }

                        if (leftForearmSnapshot != null) {
                           leftForearmSnapshot.restore(leftForearm);
                        }

                        restoreTopLevelVisibility(visibility);
                     }
                  }
               }
            }
         }
      }
   }

   private void renderLane(
      PoseStack poseStack,
      T stand,
      BakedGeoModel bakedModel,
      RenderType renderType,
      MultiBufferSource bufferSource,
      VertexConsumer buffer,
      float partialTick,
      int packedLight,
      int packedOverlay,
      GeoBone rightArm,
      GeoBone leftArm,
      TheWorldBarrageArmLayer.BoneTransform rightSnapshot,
      TheWorldBarrageArmLayer.BoneTransform leftSnapshot,
      GeoBone rightForearm,
      GeoBone leftForearm,
      TheWorldBarrageArmLayer.BoneTransform rightForearmSnapshot,
      TheWorldBarrageArmLayer.BoneTransform leftForearmSnapshot,
      float age,
      int lane,
      int laneCount,
      boolean tuskAct4,
      float phaseOffset
   ) {
      float speed = tuskAct4 ? 3.5F + hash01(lane, 0) * 0.45F : 2.82F + hash01(lane, 0) * 0.72F;
      float rawCycle = age / 20.0F * speed + (float)lane / (float)laneCount + phaseOffset;
      int cycle = Mth.floor(rawCycle);
      float phase = rawCycle - (float)cycle;
      if (tuskAct4 || !(phase < 0.035F) && !(phase > 0.94F)) {
         boolean useRight = hash01(lane, cycle * 17 + 3) > 0.5F;
         GeoBone arm = useRight ? rightArm : leftArm;
         GeoBone otherArm = useRight ? leftArm : rightArm;
         TheWorldBarrageArmLayer.BoneTransform armBase = useRight ? rightSnapshot : leftSnapshot;
         TheWorldBarrageArmLayer.BoneTransform otherBase = useRight ? leftSnapshot : rightSnapshot;
         GeoBone forearm = useRight ? rightForearm : leftForearm;
         GeoBone otherForearm = useRight ? leftForearm : rightForearm;
         TheWorldBarrageArmLayer.BoneTransform forearmBase = useRight ? rightForearmSnapshot : leftForearmSnapshot;
         TheWorldBarrageArmLayer.BoneTransform otherForearmBase = useRight ? leftForearmSnapshot : rightForearmSnapshot;
         otherBase.restore(otherArm);
         if (otherForearmBase != null) {
            otherForearmBase.restore(otherForearm);
         }

         setBranchVisible(otherArm, false);
         armBase.restore(arm);
         if (forearmBase != null) {
            forearmBase.restore(forearm);
         }

         setBranchVisible(arm, true);
         float extension = punchExtension(phase, tuskAct4);
         float endX;
         float endY;
         if (tuskAct4) {
            endX = Mth.lerp(hash01(lane, cycle * 31 + 5), -13.5F, 13.5F);
            endY = Mth.lerp(hash01(lane, cycle * 47 + 7), -7.5F, 7.5F);
         } else {
            float horizontalSpread = 6.2F;
            endX = Mth.lerp(hash01(lane, cycle * 31 + 5), -horizontalSpread, horizontalSpread);
            int verticalBandIndex = Math.floorMod(lane * 3 + cycle, laneCount);
            float verticalBand = (float)verticalBandIndex / (float)(laneCount - 1);
            float verticalJitter = Mth.lerp(hash01(lane, cycle * 47 + 7), -0.85F, 0.85F);
            endY = Mth.lerp(verticalBand, -8.2F, 6.8F) + verticalJitter;
         }

         float side = Math.abs(endX) < 0.35F ? (hash01(lane, cycle * 53 + 9) > 0.5F ? 1.0F : -1.0F) : (float)Mth.sign((double)endX);
         float diagonalX = tuskAct4 ? Mth.lerp(hash01(lane, cycle * 157 + 43), 2.2F, 4.8F) * (hash01(lane, cycle * 163 + 47) < 0.5F ? -1.0F : 1.0F) : 0.0F;
         float diagonalY = tuskAct4 ? Mth.lerp(hash01(lane, cycle * 167 + 53), 1.6F, 3.6F) * (hash01(lane, cycle * 173 + 59) < 0.5F ? -1.0F : 1.0F) : 0.0F;
         float startX = tuskAct4 ? Mth.clamp(endX - diagonalX, -15.0F, 15.0F) : endX * 0.18F + (useRight ? -0.65F : 0.65F);
         float startY = tuskAct4 ? endY - diagonalY : endY * 0.08F + 0.35F;
         float startZ = -1.0F;
         float reach = Mth.lerp(hash01(lane, cycle * 83 + 17), 8.5F, tuskAct4 ? 13.0F : 14.0F) + 8.0F;
         float endZ = startZ - reach;
         float curveDirection = hash01(lane, cycle * 59 + 11) < 0.72F ? side : -side;
         float curveStrength = Mth.lerp(hash01(lane, cycle * 61 + 13), tuskAct4 ? 0.45F : 2.2F, tuskAct4 ? 1.35F : 5.2F);
         float verticalCurve = Mth.lerp(hash01(lane, cycle * 71 + 15), tuskAct4 ? -0.65F : -3.0F, tuskAct4 ? 0.65F : 3.0F);
         TheWorldBarrageArmLayer.Vec3f p0 = new TheWorldBarrageArmLayer.Vec3f(startX, startY, startZ);
         TheWorldBarrageArmLayer.Vec3f p1 = new TheWorldBarrageArmLayer.Vec3f(
            startX + curveDirection * curveStrength, startY + verticalCurve * 0.55F, startZ - reach * 0.24F
         );
         TheWorldBarrageArmLayer.Vec3f p2 = new TheWorldBarrageArmLayer.Vec3f(
            endX + curveDirection * curveStrength * 0.58F, endY + verticalCurve, startZ - reach * 0.72F
         );
         TheWorldBarrageArmLayer.Vec3f p3 = new TheWorldBarrageArmLayer.Vec3f(endX, endY, endZ);
         TheWorldBarrageArmLayer.Vec3f position = cubicBezier(p0, p1, p2, p3, extension);
         TheWorldBarrageArmLayer.Vec3f tangent = cubicBezierTangent(p0, p1, p2, p3, extension).normalized();
         arm.setPosX(position.x);
         arm.setPosY(position.y);
         arm.setPosZ(position.z);
         float horizontalLength = Mth.sqrt(tangent.x * tangent.x + tangent.z * tangent.z);
         float rollJitter = Mth.lerp(hash01(lane, cycle * 109 + 23), -13.0F, 13.0F);
         float impactRoll = Mth.lerp(hash01(lane, cycle * 127 + 29), -5.0F, 5.0F) * bell(phase, 0.58F, 0.22F);
         if (tuskAct4) {
            float axisSign = useRight ? 1.0F : -1.0F;
            float localX = axisSign * -tangent.x;
            float localY = axisSign * tangent.y;
            float localZ = axisSign * tangent.z;
            float localPlaneLength = Mth.sqrt(localX * localX + localY * localY);
            float primaryYaw = (float)Math.atan2((double)(-localZ), (double)localPlaneLength);
            float primaryDiagonal = localPlaneLength < 1.0E-5F ? 0.0F : (float)Math.atan2((double)localY, (double)localX);
            float alternateYaw = primaryYaw >= 0.0F ? 3.1415927F - primaryYaw : -3.1415927F - primaryYaw;
            float alternateDiagonal = wrapRadians(primaryDiagonal + 3.1415927F);
            boolean useAlternate = Math.abs(alternateDiagonal) < Math.abs(primaryDiagonal);
            float forwardYaw = useAlternate ? alternateYaw : primaryYaw;
            float diagonalAngle = Mth.clamp(useAlternate ? alternateDiagonal : primaryDiagonal, -1.2217305F, 1.2217305F);
            arm.setRotX((rollJitter + impactRoll) * 0.16F * 0.017453292F);
            arm.setRotY(forwardYaw);
            arm.setRotZ(diagonalAngle);
            forearm.setPivotX(useRight ? 12.0F : -12.0F);
            forearm.setPivotY(26.875F);
            forearm.setPivotZ(-0.625F);
            float elbowBend = Mth.lerp(
               smootherStep(extension), Mth.lerp(hash01(lane, cycle * 137 + 37), 26.0F, 34.0F), Mth.lerp(hash01(lane, cycle * 139 + 41), 2.0F, 6.0F)
            );
            forearm.setRotX(0.0F);
            forearm.setRotY((useRight ? elbowBend : -elbowBend) * 0.017453292F);
            forearm.setRotZ(0.0F);
         } else {
            float curvePitch = (float)Math.atan2((double)horizontalLength, (double)(-tangent.y));
            float curveYaw = (float)Math.atan2((double)(-tangent.x), (double)(-tangent.z));
            arm.setRotX(curvePitch);
            arm.setRotY(curveYaw);
            arm.setRotZ((rollJitter + impactRoll) * 0.017453292F);
         }

         float impactPulse = 1.0F + 0.055F * bell(phase, 0.58F, 0.18F);
         arm.setScaleX(impactPulse);
         arm.setScaleY(impactPulse);
         arm.setScaleZ(impactPulse);
         float entryAlpha = tuskAct4 ? smoothStep(0.0F, 0.065F, phase) : smoothStep(0.035F, 0.11F, phase);
         float fadeOutAlpha = 1.0F - smoothStep(0.8F, 1.0F, extension);
         float minAlpha = tuskAct4 ? 0.52F : 0.34F;
         float maxAlpha = tuskAct4 ? 0.76F : 0.58F;
         float alpha = Mth.lerp(hash01(lane, cycle * 149 + 31), minAlpha, maxAlpha) * entryAlpha * fadeOutAlpha;
         this.getRenderer()
            .reRender(bakedModel, poseStack, bufferSource, stand, renderType, buffer, partialTick, packedLight, packedOverlay, 1.0F, 1.0F, 1.0F, alpha);
      }
   }

   private static TheWorldBarrageArmLayer.Vec3f cubicBezier(
      TheWorldBarrageArmLayer.Vec3f p0, TheWorldBarrageArmLayer.Vec3f p1, TheWorldBarrageArmLayer.Vec3f p2, TheWorldBarrageArmLayer.Vec3f p3, float t
   ) {
      float oneMinusT = 1.0F - t;
      float oneMinusTSquared = oneMinusT * oneMinusT;
      float tSquared = t * t;
      float a = oneMinusTSquared * oneMinusT;
      float b = 3.0F * oneMinusTSquared * t;
      float c = 3.0F * oneMinusT * tSquared;
      float d = tSquared * t;
      return new TheWorldBarrageArmLayer.Vec3f(
         p0.x * a + p1.x * b + p2.x * c + p3.x * d, p0.y * a + p1.y * b + p2.y * c + p3.y * d, p0.z * a + p1.z * b + p2.z * c + p3.z * d
      );
   }

   private static TheWorldBarrageArmLayer.Vec3f cubicBezierTangent(
      TheWorldBarrageArmLayer.Vec3f p0, TheWorldBarrageArmLayer.Vec3f p1, TheWorldBarrageArmLayer.Vec3f p2, TheWorldBarrageArmLayer.Vec3f p3, float t
   ) {
      float oneMinusT = 1.0F - t;
      float a = 3.0F * oneMinusT * oneMinusT;
      float b = 6.0F * oneMinusT * t;
      float c = 3.0F * t * t;
      return new TheWorldBarrageArmLayer.Vec3f(
         (p1.x - p0.x) * a + (p2.x - p1.x) * b + (p3.x - p2.x) * c,
         (p1.y - p0.y) * a + (p2.y - p1.y) * b + (p3.y - p2.y) * c,
         (p1.z - p0.z) * a + (p2.z - p1.z) * b + (p3.z - p2.z) * c
      );
   }

   private static float punchExtension(float phase, boolean tuskAct4) {
      float travel = tuskAct4 ? smoothStep(0.0F, 0.985F, phase) : smoothStep(0.035F, 0.94F, phase);
      return 1.0F - (1.0F - travel) * (1.0F - travel);
   }

   private static float smoothStep(float edge0, float edge1, float value) {
      if (edge0 == edge1) {
         return value < edge0 ? 0.0F : 1.0F;
      } else {
         float t = Mth.clamp((value - edge0) / (edge1 - edge0), 0.0F, 1.0F);
         return t * t * (3.0F - 2.0F * t);
      }
   }

   private static float smootherStep(float value) {
      float t = Mth.clamp(value, 0.0F, 1.0F);
      return t * t * t * (t * (t * 6.0F - 15.0F) + 10.0F);
   }

   private static float wrapRadians(float angle) {
      float twoPi = 6.2831855F;
      float wrapped = angle % twoPi;
      if ((double)wrapped >= 3.141592653589793) {
         wrapped -= twoPi;
      }

      if ((double)wrapped < -3.141592653589793) {
         wrapped += twoPi;
      }

      return wrapped;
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

   private static List<GeoBone> collectAllBones(BakedGeoModel model) {
      List<GeoBone> bones = new ArrayList<>();

      for (GeoBone bone : model.topLevelBones()) {
         collectBoneBranch(bone, bones);
      }

      return bones;
   }

   private static void collectBoneBranch(GeoBone bone, List<GeoBone> bones) {
      bones.add(bone);

      for (GeoBone child : bone.getChildBones()) {
         collectBoneBranch(child, bones);
      }
   }

   private static List<TheWorldBarrageArmLayer.BoneVisibility> snapshotVisibility(List<GeoBone> bones) {
      List<TheWorldBarrageArmLayer.BoneVisibility> states = new ArrayList<>(bones.size());

      for (GeoBone bone : bones) {
         states.add(new TheWorldBarrageArmLayer.BoneVisibility(bone, bone.isHidden(), bone.isHidingChildren()));
      }

      return states;
   }

   private static void isolateBoneGeometry(List<GeoBone> bones) {
      for (GeoBone bone : bones) {
         bone.setHidden(true);
         bone.setChildrenHidden(false);
      }
   }

   private static void setBranchVisible(GeoBone bone, boolean visible) {
      bone.setHidden(!visible);
      bone.setChildrenHidden(!visible);

      for (GeoBone child : bone.getChildBones()) {
         setBranchVisible(child, visible);
      }
   }

   private static void restoreTopLevelVisibility(List<TheWorldBarrageArmLayer.BoneVisibility> states) {
      for (TheWorldBarrageArmLayer.BoneVisibility state : states) {
         state.bone.setHidden(state.hidden);
         state.bone.setChildrenHidden(state.childrenHidden);
      }
   }

   private static record BoneTransform(
      float posX,
      float posY,
      float posZ,
      float pivotX,
      float pivotY,
      float pivotZ,
      float rotX,
      float rotY,
      float rotZ,
      float scaleX,
      float scaleY,
      float scaleZ,
      boolean hidden,
      boolean childrenHidden
   ) {
      private static TheWorldBarrageArmLayer.BoneTransform capture(GeoBone bone) {
         return new TheWorldBarrageArmLayer.BoneTransform(
            bone.getPosX(),
            bone.getPosY(),
            bone.getPosZ(),
            bone.getPivotX(),
            bone.getPivotY(),
            bone.getPivotZ(),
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
         bone.setPivotX(this.pivotX);
         bone.setPivotY(this.pivotY);
         bone.setPivotZ(this.pivotZ);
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
      private TheWorldBarrageArmLayer.Vec3f normalized() {
         float length = Mth.sqrt(this.x * this.x + this.y * this.y + this.z * this.z);
         return length < 1.0E-5F
            ? new TheWorldBarrageArmLayer.Vec3f(0.0F, 0.0F, -1.0F)
            : new TheWorldBarrageArmLayer.Vec3f(this.x / length, this.y / length, this.z / length);
      }
   }
}
