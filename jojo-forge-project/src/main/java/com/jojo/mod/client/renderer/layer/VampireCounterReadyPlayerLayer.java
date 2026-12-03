package com.jojo.mod.client.renderer.layer;

import com.jojo.mod.client.effect.VampireCounterReadyClientEffects;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;

public final class VampireCounterReadyPlayerLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
   private static final int FULL_BRIGHT = 15728880;
   private static final float EDGE_R = 0.0F;
   private static final float EDGE_G = 0.98F;
   private static final float EDGE_B = 1.0F;
   private static final float EDGE_A = 0.95F;
   private static final float COAT_R = 0.2F;
   private static final float COAT_G = 0.9F;
   private static final float COAT_B = 1.0F;
   private static final float COAT_ALPHA_BASE = 0.18F;
   private static final float COAT_ALPHA_PULSE = 0.04F;
   private static final float EDGE_OFFSET_INNER = 0.018F;
   private static final float EDGE_OFFSET_OUTER = 0.034F;

   public VampireCounterReadyPlayerLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
      super(parent);
   }

   public void render(
      PoseStack poseStack,
      MultiBufferSource buffer,
      int packedLight,
      AbstractClientPlayer player,
      float limbSwing,
      float limbSwingAmount,
      float partialTick,
      float ageInTicks,
      float netHeadYaw,
      float headPitch
   ) {
      if (player != null && !player.isInvisible() && VampireCounterReadyClientEffects.isCounterReady(player.getId())) {
         PlayerModel<AbstractClientPlayer> model = (PlayerModel<AbstractClientPlayer>)this.getParentModel();
         float pulse = VampireCounterReadyClientEffects.pulse(player.getId(), partialTick);
         float inner = 0.018F + pulse * 0.002F;
         float outer = 0.034F + pulse * 0.003F;
         renderOffsetOutlineCopies(poseStack, buffer, model, player, inner);
         renderOffsetOutlineCopies(poseStack, buffer, model, player, outer);
         renderOriginalSkinRestore(poseStack, buffer, model, player, packedLight);
         renderSkyCoating(poseStack, buffer, model, player, 0.18F + pulse * 0.04F);
      }
   }

   private static void renderOffsetOutlineCopies(
      PoseStack poseStack, MultiBufferSource buffer, PlayerModel<AbstractClientPlayer> model, AbstractClientPlayer player, float amount
   ) {
      renderOffsetCopy(poseStack, buffer, model, player, amount, 0.0F, 0.0F);
      renderOffsetCopy(poseStack, buffer, model, player, -amount, 0.0F, 0.0F);
      renderOffsetCopy(poseStack, buffer, model, player, 0.0F, amount, 0.0F);
      renderOffsetCopy(poseStack, buffer, model, player, 0.0F, -amount, 0.0F);
      renderOffsetCopy(poseStack, buffer, model, player, 0.0F, 0.0F, amount);
      renderOffsetCopy(poseStack, buffer, model, player, 0.0F, 0.0F, -amount);
      float diag = amount * 0.7071F;
      renderOffsetCopy(poseStack, buffer, model, player, diag, diag, 0.0F);
      renderOffsetCopy(poseStack, buffer, model, player, -diag, diag, 0.0F);
      renderOffsetCopy(poseStack, buffer, model, player, diag, -diag, 0.0F);
      renderOffsetCopy(poseStack, buffer, model, player, -diag, -diag, 0.0F);
   }

   private static void renderOffsetCopy(
      PoseStack poseStack, MultiBufferSource buffer, PlayerModel<AbstractClientPlayer> model, AbstractClientPlayer player, float x, float y, float z
   ) {
      poseStack.pushPose();
      poseStack.translate(x, y, z);
      VertexConsumer edge = buffer.getBuffer(RenderType.entityTranslucent(player.getSkinTextureLocation()));
      model.renderToBuffer(poseStack, edge, 15728880, OverlayTexture.NO_OVERLAY, 0.0F, 0.98F, 1.0F, 0.95F);
      poseStack.popPose();
   }

   private static void renderOriginalSkinRestore(
      PoseStack poseStack, MultiBufferSource buffer, PlayerModel<AbstractClientPlayer> model, AbstractClientPlayer player, int packedLight
   ) {
      VertexConsumer skin = buffer.getBuffer(model.renderType(player.getSkinTextureLocation()));
      model.renderToBuffer(poseStack, skin, packedLight, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
   }

   private static void renderSkyCoating(
      PoseStack poseStack, MultiBufferSource buffer, PlayerModel<AbstractClientPlayer> model, AbstractClientPlayer player, float alpha
   ) {
      VertexConsumer coat = buffer.getBuffer(RenderType.entityTranslucent(player.getSkinTextureLocation()));
      model.renderToBuffer(poseStack, coat, 15728880, OverlayTexture.NO_OVERLAY, 0.2F, 0.9F, 1.0F, alpha);
   }
}
