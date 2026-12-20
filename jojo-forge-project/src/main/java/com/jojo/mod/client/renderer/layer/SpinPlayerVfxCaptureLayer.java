package com.jojo.mod.client.renderer.layer;

import com.jojo.mod.client.animation.TuskAct1AimingArmPose;
import com.jojo.mod.client.effect.SpinRightArmVfxRenderer;
import com.jojo.mod.client.spin.SpinPlayerLegRingsRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;

public final class SpinPlayerVfxCaptureLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
   private final boolean slim;

   public SpinPlayerVfxCaptureLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent, boolean slim) {
      super(parent);
      this.slim = slim;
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
      TuskAct1AimingArmPose.Snapshot aimingPose = TuskAct1AimingArmPose.apply(player, this.getParentModel());

      try {
         SpinRightArmVfxRenderer.render(
            poseStack, buffer, (PlayerModel<AbstractClientPlayer>)this.getParentModel(), player, this.slim, partialTick, ageInTicks, packedLight
         );
         SpinPlayerLegRingsRenderer.render(poseStack, buffer, (PlayerModel<AbstractClientPlayer>)this.getParentModel(), player, ageInTicks);
      } finally {
         aimingPose.restore();
      }
   }
}
