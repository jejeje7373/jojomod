package com.jojo.mod.client.renderer.layer;

import com.jojo.mod.client.sequence.StoneMaskUseSequence;
import com.jojo.mod.item.StoneMaskItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public class StoneMaskHeadLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
   private static final double MASK_X = 0.0;
   private static final double MASK_Y = -0.18;
   private static final double MASK_Z = -0.3;
   private static final float MASK_SCALE = 0.92F;
   private static final float ROT_X = 90.0F;
   private static final float ROT_Y = 180.0F;
   private static final float ROT_Z = 180.0F;

   public StoneMaskHeadLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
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
      if (StoneMaskUseSequence.isActiveFor(player)) {
         if (StoneMaskUseSequence.hasMaskAttachedToFace()) {
            ItemStack stack = player.getMainHandItem();
            if (stack.getItem() instanceof StoneMaskItem) {
               poseStack.pushPose();
               ((PlayerModel)this.getParentModel()).head.translateAndRotate(poseStack);
               poseStack.translate(0.0, -0.18, -0.3);
               poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
               poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
               poseStack.mulPose(Axis.ZP.rotationDegrees(180.0F));
               poseStack.scale(0.92F, 0.92F, 0.92F);
               Minecraft.getInstance()
                  .getItemRenderer()
                  .renderStatic(stack, ItemDisplayContext.FIXED, packedLight, 0, poseStack, bufferSource, player.level(), player.getId());
               poseStack.popPose();
            }
         }
      }
   }
}
