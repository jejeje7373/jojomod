package com.jojo.mod.client.renderer.stand;

import com.jojo.mod.client.model.stand.TheWorldStandModel;
import com.jojo.mod.stand.StandActionState;
import com.jojo.mod.stand.entity.TheWorldStandEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.core.object.Color;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

public final class TheWorldStandRenderer extends GeoEntityRenderer<TheWorldStandEntity> {
   public TheWorldStandRenderer(Context context) {
      super(context, new TheWorldStandModel());
      this.shadowRadius = 0.0F;
      this.addRenderLayer(new TheWorldBarrageArmLayer(this));
      this.addRenderLayer(new TheWorldKickRushLegLayer(this));
   }

   public boolean shouldRender(TheWorldStandEntity stand, Frustum frustum, double cameraX, double cameraY, double cameraZ) {
      if (stand.isVisuallyHidden()) {
         return false;
      } else {
         Player owner = stand.getOwnerPlayer();
         return super.shouldRender(stand, frustum, cameraX, cameraY, cameraZ) || owner != null && frustum.isVisible(owner.getBoundingBox().inflate(4.0));
      }
   }

   public void render(TheWorldStandEntity stand, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
      if (!stand.isVisuallyHidden()) {
         super.render(stand, entityYaw, partialTick, poseStack, bufferSource, packedLight);
      }
   }

   public Vec3 getRenderOffset(TheWorldStandEntity stand, float partialTick) {
      Player owner = stand.getOwnerPlayer();
      if (owner == null) {
         return super.getRenderOffset(stand, partialTick);
      } else {
         float clampedPartial = Mth.clamp(partialTick, 0.0F, 1.0F);
         Vec3 interpolatedStandPosition = new Vec3(
            Mth.lerp((double)clampedPartial, stand.xOld, stand.getX()),
            Mth.lerp((double)clampedPartial, stand.yOld, stand.getY()),
            Mth.lerp((double)clampedPartial, stand.zOld, stand.getZ())
         );
         return stand.getRenderAnchor(owner, clampedPartial).subtract(interpolatedStandPosition);
      }
   }

   protected void applyRotations(TheWorldStandEntity stand, PoseStack poseStack, float ageInTicks, float rotationYaw, float partialTick) {
      Player owner = stand.getOwnerPlayer();
      float ownerYaw = owner == null ? rotationYaw : Mth.rotLerp(Mth.clamp(partialTick, 0.0F, 1.0F), owner.yRotO, owner.getYRot());
      float standYaw = ownerYaw + stand.getCounterBodyYawOffset(partialTick);
      super.applyRotations(stand, poseStack, ageInTicks, standYaw, partialTick);
   }

   protected int getSkyLightLevel(TheWorldStandEntity stand, BlockPos ignoredStandPosition) {
      Player owner = stand.getOwnerPlayer();
      BlockPos samplePosition = owner == null
         ? ignoredStandPosition
         : BlockPos.containing(owner.getX(), owner.getY() + (double)owner.getBbHeight() * 0.55, owner.getZ());
      return super.getSkyLightLevel(stand, samplePosition);
   }

   protected int getBlockLightLevel(TheWorldStandEntity stand, BlockPos ignoredStandPosition) {
      Player owner = stand.getOwnerPlayer();
      BlockPos samplePosition = owner == null
         ? ignoredStandPosition
         : BlockPos.containing(owner.getX(), owner.getY() + (double)owner.getBbHeight() * 0.55, owner.getZ());
      return super.getBlockLightLevel(stand, samplePosition);
   }

   public Color getRenderColor(TheWorldStandEntity animatable, float partialTick, int packedLight) {
      return Color.ofRGBA(1.0F, 1.0F, 1.0F, animatable.getPresentationAlpha(partialTick));
   }

   public RenderType getRenderType(TheWorldStandEntity animatable, ResourceLocation texture, MultiBufferSource bufferSource, float partialTick) {
      return RenderType.entityTranslucent(texture);
   }

   public void preRender(
      PoseStack poseStack,
      TheWorldStandEntity animatable,
      BakedGeoModel model,
      MultiBufferSource bufferSource,
      VertexConsumer buffer,
      boolean isReRender,
      float partialTick,
      int packedLight,
      int packedOverlay,
      float red,
      float green,
      float blue,
      float alpha
   ) {
      poseStack.scale(1.0F, 1.0F, 1.0F);
      if (!isReRender) {
         boolean hideOriginalLegs = animatable.getActionState() == StandActionState.KICK_RUSH;
         setBoneHidden(model, "right_leg", hideOriginalLegs);
         setBoneHidden(model, "left_leg", hideOriginalLegs);
      }

      super.preRender(poseStack, animatable, model, bufferSource, buffer, isReRender, partialTick, packedLight, packedOverlay, red, green, blue, alpha);
   }

   private static void setBoneHidden(BakedGeoModel model, String boneName, boolean hidden) {
      GeoBone bone = (GeoBone)model.getBone(boneName).orElse(null);
      if (bone != null) {
         bone.setHidden(hidden);
         bone.setChildrenHidden(hidden);
      }
   }
}
