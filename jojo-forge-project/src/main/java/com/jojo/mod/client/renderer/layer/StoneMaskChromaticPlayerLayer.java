package com.jojo.mod.client.renderer.layer;

import com.jojo.mod.client.sequence.StoneMaskUseSequence;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;

public class StoneMaskChromaticPlayerLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
   public StoneMaskChromaticPlayerLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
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
         if (StoneMaskUseSequence.shouldBodyEffect() || StoneMaskUseSequence.shouldFlash()) {
            if (!player.isInvisible()) {
               float body = StoneMaskUseSequence.shouldBodyEffect() ? StoneMaskUseSequence.getBodyEffectProgress(partialTick) : 0.0F;
               float flash = StoneMaskUseSequence.shouldFlash() ? 1.0F - Math.abs(StoneMaskUseSequence.getFlashProgress(partialTick) - 0.5F) * 2.0F : 0.0F;
               float intensity = Mth.clamp(0.28F + body * 0.72F + flash * 0.85F, 0.0F, 1.0F);
               float wave = Mth.sin(((float)StoneMaskUseSequence.getTick() + partialTick) * 0.58F);
               float offset = 0.018F + intensity * 0.026F + wave * 0.004F;
               float alpha = Mth.clamp(0.2F + intensity * 0.34F, 0.0F, 0.58F);
               this.renderTintedCopy(poseStack, bufferSource, packedLight, player, -offset, 0.006F, 1.0F, 0.08F, 0.12F, alpha);
               this.renderTintedCopy(poseStack, bufferSource, packedLight, player, offset, -0.006F, 0.1F, 0.92F, 1.0F, alpha);
            }
         }
      }
   }

   private void renderTintedCopy(
      PoseStack poseStack,
      MultiBufferSource bufferSource,
      int packedLight,
      AbstractClientPlayer player,
      float xOffset,
      float zOffset,
      float red,
      float green,
      float blue,
      float alpha
   ) {
      poseStack.pushPose();
      poseStack.translate(xOffset, 0.0F, zOffset);
      poseStack.scale(1.012F, 1.012F, 1.012F);
      VertexConsumer consumer = bufferSource.getBuffer(RenderType.entityTranslucent(this.getTextureLocation(player)));
      ((PlayerModel)this.getParentModel()).renderToBuffer(poseStack, consumer, packedLight, OverlayTexture.NO_OVERLAY, red, green, blue, alpha);
      poseStack.popPose();
   }
}
