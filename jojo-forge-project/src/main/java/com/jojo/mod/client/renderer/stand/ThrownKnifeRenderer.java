package com.jojo.mod.client.renderer.stand;

import com.jojo.mod.entity.projectile.ThrownKnifeEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

public final class ThrownKnifeRenderer extends EntityRenderer<ThrownKnifeEntity> {
   private static final double MIN_VELOCITY_SQUARED = 1.0E-7;
   private static final float MODEL_SCALE = 1.15F;
   private final ItemRenderer itemRenderer;

   public ThrownKnifeRenderer(Context context) {
      super(context);
      this.itemRenderer = context.getItemRenderer();
      this.shadowRadius = 0.12F;
   }

   public void render(ThrownKnifeEntity knife, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int packedLight) {
      poseStack.pushPose();
      Vec3 direction = knife.getDeltaMovement();
      if (direction.lengthSqr() <= 1.0E-7 && knife.isEmbedded()) {
         direction = knife.getEmbeddedDirection();
      } else if (direction.lengthSqr() <= 1.0E-7 && knife.isHoldingForCheckmate()) {
         direction = knife.getCheckmateReleaseDirection();
      }

      if (direction.lengthSqr() > 1.0E-7) {
         direction = direction.normalize();
         double horizontalSpeed = Math.sqrt(direction.x * direction.x + direction.z * direction.z);
         float velocityYaw = (float)(Mth.atan2(direction.x, direction.z) * 57.2957763671875);
         float velocityPitch = (float)(Mth.atan2(direction.y, horizontalSpeed) * 57.2957763671875);
         poseStack.mulPose(Axis.YP.rotationDegrees(velocityYaw));
         poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F - velocityPitch));
      } else {
         float yaw = Mth.lerp(partialTick, knife.yRotO, knife.getYRot());
         float pitch = Mth.lerp(partialTick, knife.xRotO, knife.getXRot());
         poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
         poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F - pitch));
      }

      poseStack.mulPose(Axis.YP.rotationDegrees(-90.0F));
      poseStack.scale(1.15F, 1.15F, 1.15F);
      ItemStack stack = knife.getItem();
      this.itemRenderer
         .renderStatic(stack, ItemDisplayContext.FIXED, packedLight, OverlayTexture.NO_OVERLAY, poseStack, buffers, knife.level(), knife.getId());
      poseStack.popPose();
      super.render(knife, entityYaw, partialTick, poseStack, buffers, packedLight);
   }

   public ResourceLocation getTextureLocation(ThrownKnifeEntity knife) {
      return InventoryMenu.BLOCK_ATLAS;
   }
}
